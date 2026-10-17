package com.guardvarx.app.transport

import android.annotation.SuppressLint
import android.content.Context
import android.media.*
import kotlinx.coroutines.*
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Phase 2 Duplex Voice Call Engine:
 * - Real-time microphone capture via AudioRecord (VOICE_COMMUNICATION with hardware AEC)
 * - Real-time speaker playback via AudioTrack over UDP socket
 * - Speakerphone / earpiece routing via AudioManager
 * - Dynamic hole punching and auto target resolution
 */
class AudioEngine(private val context: Context? = null) {
    companion object {
        const val SAMPLE_RATE = 16000
        const val CHANNEL_IN = AudioFormat.CHANNEL_IN_MONO
        const val CHANNEL_OUT = AudioFormat.CHANNEL_OUT_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
        const val UDP_PORT = 8989
        private val PING_BYTES = "GVX_AUD_PING".toByteArray(Charsets.UTF_8)
    }

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var socket: DatagramSocket? = null
    @Volatile
    private var isRunning = false
    private var isMuted = false
    private var isSpeakerOn = true
    @Volatile
    private var dynamicTargetAddr: InetAddress? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var audioManager: AudioManager? = null

    init {
        audioManager = context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    fun setMute(muted: Boolean) {
        isMuted = muted
    }

    fun setSpeaker(speaker: Boolean) {
        isSpeakerOn = speaker
        try {
            audioManager?.isSpeakerphoneOn = speaker
        } catch (_: Exception) {}
    }

    fun updatePeerAddress(ip: String?) {
        if (!ip.isNullOrBlank()) {
            try {
                dynamicTargetAddr = InetAddress.getByName(ip)
            } catch (_: Exception) {}
        }
    }

    @SuppressLint("MissingPermission")
    fun startCall(targetIp: String?) {
        if (isRunning) return
        isRunning = true

        updatePeerAddress(targetIp)

        try {
            audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager?.isSpeakerphoneOn = isSpeakerOn
        } catch (_: Exception) {}

        val minBufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_IN, ENCODING).coerceAtLeast(1024)

        try {
            // Use VOICE_COMMUNICATION for hardware Acoustic Echo Cancellation (AEC)
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                CHANNEL_IN,
                ENCODING,
                minBufferSize
            )

            audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(CHANNEL_OUT)
                        .setEncoding(ENCODING)
                        .build()
                )
                .setBufferSizeInBytes(minBufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            socket = DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                bind(java.net.InetSocketAddress(UDP_PORT))
            }

            audioRecord?.startRecording()
            audioTrack?.play()

            // 1. Microphone Sender Coroutine
            scope.launch {
                val buffer = ByteArray(minBufferSize)
                val broadcastAddr = try { InetAddress.getByName("255.255.255.255") } catch (_: Exception) { null }
                while (isRunning) {
                    val target = dynamicTargetAddr
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: -1
                    if (read > 0 && !isMuted) {
                        try {
                            if (target != null) {
                                val packet = DatagramPacket(buffer, read, target, UDP_PORT)
                                socket?.send(packet)
                            } else if (broadcastAddr != null) {
                                val packet = DatagramPacket(buffer, read, broadcastAddr, UDP_PORT)
                                socket?.send(packet)
                            }
                        } catch (_: Exception) { }
                    } else if (target == null && isRunning) {
                        delay(50)
                    }
                }
            }

            // 2. Speaker Receiver Coroutine
            scope.launch {
                val recvBuffer = ByteArray(minBufferSize)
                val recvPacket = DatagramPacket(recvBuffer, recvBuffer.size)
                while (isRunning) {
                    try {
                        recvPacket.length = recvBuffer.size // CRITICAL: Reset packet length before receive
                        socket?.receive(recvPacket)
                        if (recvPacket.length > 0) {
                            if (dynamicTargetAddr == null) {
                                dynamicTargetAddr = recvPacket.address
                            }
                            // Skip ping packets
                            if (recvPacket.length == PING_BYTES.size &&
                                recvPacket.data.copyOfRange(recvPacket.offset, recvPacket.offset + recvPacket.length).contentEquals(PING_BYTES)) {
                                continue
                            }
                            audioTrack?.write(recvPacket.data, recvPacket.offset, recvPacket.length)
                        }
                    } catch (_: Exception) { }
                }
            }

            // 3. Handshake Punch Coroutine
            scope.launch {
                val pingPacket = DatagramPacket(PING_BYTES, PING_BYTES.size)
                val broadcastAddr = try { InetAddress.getByName("255.255.255.255") } catch (_: Exception) { null }
                for (i in 0 until 5) {
                    if (!isRunning) break
                    try {
                        val target = dynamicTargetAddr
                        if (target != null) {
                            pingPacket.address = target
                            pingPacket.port = UDP_PORT
                            socket?.send(pingPacket)
                        }
                        if (broadcastAddr != null) {
                            pingPacket.address = broadcastAddr
                            pingPacket.port = UDP_PORT
                            socket?.send(pingPacket)
                        }
                    } catch (_: Exception) {}
                    delay(1000)
                }
            }
        } catch (_: Exception) {
            stopCall()
        }
    }

    fun stopCall() {
        isRunning = false
        dynamicTargetAddr = null
        try {
            audioManager?.mode = AudioManager.MODE_NORMAL
            audioManager?.isSpeakerphoneOn = false
        } catch (_: Exception) {}

        try {
            audioRecord?.stop()
            audioRecord?.release()
            audioRecord = null
        } catch (_: Exception) { }

        try {
            audioTrack?.stop()
            audioTrack?.release()
            audioTrack = null
        } catch (_: Exception) { }

        try {
            socket?.close()
            socket = null
        } catch (_: Exception) { }
    }
}
