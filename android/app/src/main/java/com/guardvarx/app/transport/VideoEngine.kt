package com.guardvarx.app.transport

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors

/**
 * Real-Time Offline P2P Video Streaming Engine:
 * - Captures camera frames using CameraX ImageAnalysis
 * - Uses native imageProxy.toBitmap() for flawless, hardware-accelerated frame processing
 * - Streams over UDP port 8991 (VIDEO_PORT) to peer device IP or broadcast
 * - Receives and decodes peer frames into a Bitmap rendered in Compose UI
 * - Handles auto-punching and dynamic target IP discovery
 */
class VideoEngine(private val context: Context) {
    companion object {
        const val VIDEO_PORT = 8991
        const val FRAME_WIDTH = 320
        const val FRAME_HEIGHT = 240
        const val JPEG_QUALITY = 35
        const val MAX_PACKET_SIZE = 65507
        private val PING_BYTES = "GVX_VID_PING".toByteArray(Charsets.UTF_8)
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var socket: DatagramSocket? = null
    private var cameraExecutor = Executors.newSingleThreadExecutor()
    private var cameraProvider: ProcessCameraProvider? = null

    private val _remoteBitmap = mutableStateOf<Bitmap?>(null)
    val remoteBitmap: State<Bitmap?> = _remoteBitmap

    private val _localBitmap = mutableStateOf<Bitmap?>(null)
    val localBitmap: State<Bitmap?> = _localBitmap

    @Volatile
    private var isStreaming = false
    @Volatile
    private var targetAddress: InetAddress? = null
    var isFrontCamera = true
        private set
    var isCameraPaused = false
        private set

    fun updatePeerAddress(ip: String?) {
        if (!ip.isNullOrBlank()) {
            try {
                targetAddress = InetAddress.getByName(ip)
            } catch (_: Exception) {}
        }
    }

    @SuppressLint("MissingPermission")
    fun start(targetIp: String?, lifecycleOwner: LifecycleOwner) {
        if (isStreaming) return
        isStreaming = true

        updatePeerAddress(targetIp)

        // 1. Initialize UDP Socket
        try {
            socket = DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                bind(InetSocketAddress(VIDEO_PORT))
            }
        } catch (_: Exception) {}

        // 2. Start Receiver Coroutine
        scope.launch {
            val buffer = ByteArray(MAX_PACKET_SIZE)
            val packet = DatagramPacket(buffer, buffer.size)
            while (isStreaming && isActive) {
                try {
                    packet.length = buffer.size // CRITICAL: Reset packet length before receive
                    socket?.receive(packet)
                    if (packet.length > 0) {
                        // Dynamically lock onto peer IP from incoming packet
                        if (targetAddress == null) {
                            targetAddress = packet.address
                        }
                        // Skip ping packets
                        if (packet.length == PING_BYTES.size &&
                            packet.data.copyOfRange(packet.offset, packet.offset + packet.length).contentEquals(PING_BYTES)) {
                            continue
                        }
                        val bmp = BitmapFactory.decodeByteArray(packet.data, packet.offset, packet.length)
                        if (bmp != null) {
                            withContext(Dispatchers.Main) {
                                _remoteBitmap.value = bmp
                            }
                        }
                    }
                } catch (_: Exception) {
                    delay(30)
                }
            }
        }

        // 3. Start Handshake / Hole-Punch Coroutine
        scope.launch {
            val pingPacket = DatagramPacket(PING_BYTES, PING_BYTES.size)
            val broadcastAddr = try { InetAddress.getByName("255.255.255.255") } catch (_: Exception) { null }
            for (i in 0 until 10) {
                if (!isStreaming) break
                try {
                    val target = targetAddress
                    if (target != null) {
                        pingPacket.address = target
                        pingPacket.port = VIDEO_PORT
                        socket?.send(pingPacket)
                    }
                    if (broadcastAddr != null) {
                        pingPacket.address = broadcastAddr
                        pingPacket.port = VIDEO_PORT
                        socket?.send(pingPacket)
                    }
                } catch (_: Exception) {}
                delay(1000)
            }
        }

        // 4. Start CameraX Capture & Streaming
        startCamera(lifecycleOwner)
    }

    fun flipCamera(lifecycleOwner: LifecycleOwner) {
        isFrontCamera = !isFrontCamera
        startCamera(lifecycleOwner)
    }

    fun setCameraPaused(paused: Boolean) {
        isCameraPaused = paused
    }

    private fun startCamera(lifecycleOwner: LifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                cameraProvider = cameraProviderFuture.get()
                val provider = cameraProvider ?: return@addListener

                val cameraSelector = if (isFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    processAndSendFrame(imageProxy)
                }

                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, cameraSelector, imageAnalysis)
            } catch (_: Exception) {}
        }, ContextCompat.getMainExecutor(context))
    }

    private var lastSendTime = 0L

    private fun processAndSendFrame(imageProxy: ImageProxy) {
        val now = System.currentTimeMillis()
        // Rate limit to ~15-20 FPS for smooth offline transmission without packet loss
        if (now - lastSendTime < 50 || isCameraPaused) {
            imageProxy.close()
            return
        }
        lastSendTime = now

        try {
            val originalBitmap = imageProxy.toBitmap()
            val matrix = Matrix().apply {
                postRotate(imageProxy.imageInfo.rotationDegrees.toFloat())
                if (isFrontCamera) postScale(-1f, 1f)
            }
            val scaled = Bitmap.createScaledBitmap(originalBitmap, FRAME_WIDTH, FRAME_HEIGHT, true)
            val rotated = Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, matrix, true)

            val sendStream = ByteArrayOutputStream()
            rotated.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, sendStream)
            val finalPacketBytes = sendStream.toByteArray()

            _localBitmap.value = rotated

            val target = targetAddress
            if (target != null && finalPacketBytes.size <= MAX_PACKET_SIZE) {
                try {
                    val packet = DatagramPacket(finalPacketBytes, finalPacketBytes.size, target, VIDEO_PORT)
                    socket?.send(packet)
                } catch (_: Exception) {}
            } else if (finalPacketBytes.size <= MAX_PACKET_SIZE) {
                // If peer IP not yet confirmed, broadcast frame so peer immediately discovers us
                try {
                    val broadcastAddr = InetAddress.getByName("255.255.255.255")
                    val packet = DatagramPacket(finalPacketBytes, finalPacketBytes.size, broadcastAddr, VIDEO_PORT)
                    socket?.send(packet)
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {
        } finally {
            imageProxy.close()
        }
    }

    fun stop() {
        isStreaming = false
        targetAddress = null
        try {
            cameraProvider?.unbindAll()
            cameraProvider = null
        } catch (_: Exception) {}
        try {
            socket?.close()
            socket = null
        } catch (_: Exception) {}
        _remoteBitmap.value = null
        _localBitmap.value = null
    }
}
