package com.guardvarx.app.transport

import android.content.Context
import android.util.Base64
import java.io.File
import java.security.*
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Phase 2 End-to-End Cryptography Engine (E2EE):
 * - Identity: Elliptic Curve (EC secp256r1) Key Pairs & ECDSA Digital Signatures
 * - Key Agreement: Elliptic Curve Diffie-Hellman (ECDH)
 * - Session Key Derivation: HKDF (HMAC-SHA256)
 * - Symmetric Authenticated Encryption: AES-256-GCM (Galois/Counter Mode with 128-bit Auth Tag)
 * - Out-of-Band Verification: Deterministic 6-digit Short Authentication String (SAS) & SHA-256 Key Fingerprint
 */
class CryptoManager(private val context: Context) {

    companion object {
        private const val KEY_ALGO = "EC"
        private const val KEY_SIZE = 256
        private const val CIPHER_ALGO = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128
        private const val GCM_IV_LENGTH = 12

        private const val PRIV_KEY_FILE = "gv_priv_key.der"
        private const val PUB_KEY_FILE = "gv_pub_key.der"
    }

    private val secureRandom = SecureRandom()
    val keyPair: KeyPair by lazy { loadOrGenerateKeyPair() }

    val publicKeyBytes: ByteArray get() = keyPair.public.encoded

    val localFingerprint: String get() = computeFingerprint(publicKeyBytes)

    private fun loadOrGenerateKeyPair(): KeyPair {
        val privFile = File(context.filesDir, PRIV_KEY_FILE)
        val pubFile = File(context.filesDir, PUB_KEY_FILE)

        return try {
            if (privFile.exists() && pubFile.exists()) {
                val privBytes = privFile.readBytes()
                val pubBytes = pubFile.readBytes()

                val kf = KeyFactory.getInstance(KEY_ALGO)
                val privKey = kf.generatePrivate(PKCS8EncodedKeySpec(privBytes))
                val pubKey = kf.generatePublic(X509EncodedKeySpec(pubBytes))
                KeyPair(pubKey, privKey)
            } else {
                generateAndSaveKeyPair(privFile, pubFile)
            }
        } catch (_: Exception) {
            generateAndSaveKeyPair(privFile, pubFile)
        }
    }

    private fun generateAndSaveKeyPair(privFile: File, pubFile: File): KeyPair {
        val kpg = KeyPairGenerator.getInstance(KEY_ALGO)
        kpg.initialize(KEY_SIZE, secureRandom)
        val kp = kpg.generateKeyPair()

        try {
            privFile.writeBytes(kp.private.encoded)
            pubFile.writeBytes(kp.public.encoded)
        } catch (_: Exception) { }

        return kp
    }

    fun computeFingerprint(pubKeyBytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(pubKeyBytes)
        val hex = digest.take(8).joinToString("") { "%02X".format(it) }
        return hex.chunked(4).joinToString(" ")
    }

    /**
     * Computes deterministic 6-digit Short Authentication String (SAS)
     * between two peers so both screens display the exact same pairing code.
     */
    fun computePairingCode(peerPubKeyBytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        val myEncoded = publicKeyBytes
        // Sort keys lexicographically so both devices generate identical SAS code
        if (compareByteArrays(myEncoded, peerPubKeyBytes) < 0) {
            md.update(myEncoded)
            md.update(peerPubKeyBytes)
        } else {
            md.update(peerPubKeyBytes)
            md.update(myEncoded)
        }
        val hash = md.digest()
        val num = ((hash[0].toInt() and 0xFF) shl 24) or
                ((hash[1].toInt() and 0xFF) shl 16) or
                ((hash[2].toInt() and 0xFF) shl 8) or
                (hash[3].toInt() and 0xFF)
        val code = (Math.abs(num) % 900000) + 100000
        return code.toString()
    }

    /**
     * ECDH Key Agreement + HKDF to derive 256-bit AES symmetric session key.
     */
    fun deriveSessionKey(peerPubKeyBytes: ByteArray): SecretKey {
        val kf = KeyFactory.getInstance(KEY_ALGO)
        val peerPubKey = kf.generatePublic(X509EncodedKeySpec(peerPubKeyBytes))

        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(keyPair.private)
        ka.doPhase(peerPubKey, true)
        val sharedSecret = ka.generateSecret()

        // HKDF Extract & Expand using HMAC-SHA256 to 32 bytes (256 bits)
        val mac = Mac.getInstance("HmacSHA256")
        val salt = "GuardVarX-Mesh-v1".toByteArray(Charsets.UTF_8)
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = mac.doFinal(sharedSecret)

        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        mac.update("AES-256-GCM-Key".toByteArray(Charsets.UTF_8))
        mac.update(1.toByte())
        val aesKeyBytes = mac.doFinal()

        return SecretKeySpec(aesKeyBytes, "AES")
    }

    /**
     * Derives a symmetric AES-256 session key deterministically shared between
     * two nodes based on their unique permanent device IDs, sorted lexicographically.
     * Both sender and receiver generate the EXACT same AES-256-GCM key.
     */
    fun derivePairwiseKey(myDevId: String, peerDevId: String): SecretKey {
        val (first, second) = if (myDevId < peerDevId) myDevId to peerDevId else peerDevId to myDevId
        val mac = Mac.getInstance("HmacSHA256")
        val salt = "GuardVarX-Mesh-Pairwise-v1".toByteArray(Charsets.UTF_8)
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        mac.update(first.toByteArray(Charsets.UTF_8))
        mac.update(":".toByteArray(Charsets.UTF_8))
        mac.update(second.toByteArray(Charsets.UTF_8))
        val prk = mac.doFinal()

        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        mac.update("AES-256-GCM-PairwiseKey".toByteArray(Charsets.UTF_8))
        mac.update(1.toByte())
        val keyBytes = mac.doFinal()

        return SecretKeySpec(keyBytes, "AES")
    }

    /**
     * Encrypts plaintext string using AES-256-GCM.
     * Returns Base64 encoded string containing [12-byte IV] + [Ciphertext + 16-byte GCM Tag].
     */
    fun encrypt(plaintext: String, key: SecretKey): String {
        val iv = ByteArray(GCM_IV_LENGTH).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(CIPHER_ALGO)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH, iv))

        val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val output = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, output, 0, iv.size)
        System.arraycopy(cipherBytes, 0, output, iv.size, cipherBytes.size)

        return Base64.encodeToString(output, Base64.NO_WRAP)
    }

    /**
     * Decrypts Base64 encoded AES-256-GCM ciphertext.
     * Throws Exception if authentication tag fails or message has been tampered with.
     */
    fun decrypt(base64Payload: String, key: SecretKey): String {
        val payload = Base64.decode(base64Payload, Base64.NO_WRAP)
        if (payload.size < GCM_IV_LENGTH + 16) {
            throw IllegalArgumentException("Payload too short for GCM")
        }

        val iv = ByteArray(GCM_IV_LENGTH)
        System.arraycopy(payload, 0, iv, 0, GCM_IV_LENGTH)

        val cipherBytes = ByteArray(payload.size - GCM_IV_LENGTH)
        System.arraycopy(payload, GCM_IV_LENGTH, cipherBytes, 0, cipherBytes.size)

        val cipher = Cipher.getInstance(CIPHER_ALGO)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH, iv))
        val plainBytes = cipher.doFinal(cipherBytes)

        return String(plainBytes, Charsets.UTF_8)
    }

    /**
     * Signs data using ECDSA SHA-256.
     */
    fun sign(data: ByteArray): ByteArray {
        val sig = Signature.getInstance("SHA256withECDSA")
        sig.initSign(keyPair.private)
        sig.update(data)
        return sig.sign()
    }

    /**
     * Verifies ECDSA SHA-256 signature from peer.
     */
    fun verify(data: ByteArray, signature: ByteArray, peerPubKeyBytes: ByteArray): Boolean {
        return try {
            val kf = KeyFactory.getInstance(KEY_ALGO)
            val peerPubKey = kf.generatePublic(X509EncodedKeySpec(peerPubKeyBytes))
            val sig = Signature.getInstance("SHA256withECDSA")
            sig.initVerify(peerPubKey)
            sig.update(data)
            sig.verify(signature)
        } catch (_: Exception) {
            false
        }
    }

    private fun compareByteArrays(a: ByteArray, b: ByteArray): Int {
        val minLen = Math.min(a.size, b.size)
        for (i in 0 until minLen) {
            val cmp = (a[i].toInt() and 0xFF).compareTo(b[i].toInt() and 0xFF)
            if (cmp != 0) return cmp
        }
        return a.size.compareTo(b.size)
    }
}
