package com.guardvarx.app.transport

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.*
import java.io.*
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

data class FileTransferProgress(
    val fileId: String,
    val fileName: String,
    val totalBytes: Long,
    val transferredBytes: Long,
    val progress: Float, // 0.0 to 1.0
    val isSending: Boolean,
    val status: String // "transferring", "completed", "failed"
)

/**
 * Offline P2P AirDrop File Transfer Engine:
 * Transfers files, images, voice notes, and documents at maximum Wi-Fi bandwidth (up to 30 MB/s).
 * - TCP Server on port 8992
 * - Chunked binary streaming with live progress reporting
 * - Automatic persistence to local storage
 */
class FileTransferManager(
    private val context: Context,
    private val onFileReceived: (fileName: String, filePath: String, senderDevId: String) -> Unit,
) {
    companion object {
        const val FILE_PORT = 8992
        const val CHUNK_SIZE = 32768 // 32 KB chunk
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var isRunning = false

    val activeTransfers = mutableStateMapOf<String, FileTransferProgress>()

    fun startServer() {
        if (isRunning) return
        isRunning = true

        scope.launch {
            try {
                serverSocket = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(FILE_PORT))
                }

                while (isRunning && isActive) {
                    val clientSocket = serverSocket?.accept() ?: break
                    launch { handleIncomingFile(clientSocket) }
                }
            } catch (_: Exception) {
            } finally {
                stopServer()
            }
        }
    }

    private suspend fun handleIncomingFile(socket: Socket) = withContext(Dispatchers.IO) {
        val fileId = "recv-" + System.currentTimeMillis()
        var targetFile: File? = null
        try {
            val rawInput = socket.getInputStream()
            val headerBytes = ByteArrayOutputStream()
            var b: Int
            while (rawInput.read().also { b = it } != -1) {
                if (b == '\n'.code) break
                headerBytes.write(b)
            }
            val headerLine = headerBytes.toString(Charsets.UTF_8.name()).trim()
            val parts = headerLine.split("|")
            if (parts.size < 4 || parts[0] != "FILE_META") return@withContext

            val fileName = parts[1]
            val fileSize = parts[2].toLongOrNull() ?: 0L
            val senderDevId = parts[3]

            val storageDir = File(context.filesDir, "guardvarx_files").apply { if (!exists()) mkdirs() }
            targetFile = File(storageDir, fileName)

            activeTransfers[fileId] = FileTransferProgress(
                fileId = fileId,
                fileName = fileName,
                totalBytes = fileSize,
                transferredBytes = 0,
                progress = 0f,
                isSending = false,
                status = "transferring"
            )

            // 2. Stream binary payload to disk
            val output = FileOutputStream(targetFile)
            val buffer = ByteArray(CHUNK_SIZE)
            var bytesRead: Int
            var totalRead = 0L

            output.use { fileOut ->
                while (rawInput.read(buffer).also { bytesRead = it } != -1) {
                    fileOut.write(buffer, 0, bytesRead)
                    totalRead += bytesRead
                    val progress = if (fileSize > 0) (totalRead.toFloat() / fileSize).coerceIn(0f, 1f) else 0.5f

                    activeTransfers[fileId] = activeTransfers[fileId]?.copy(
                        transferredBytes = totalRead,
                        progress = progress
                    ) ?: continue
                    if (fileSize > 0 && totalRead >= fileSize) break
                }
                fileOut.flush()
            }

            activeTransfers[fileId] = activeTransfers[fileId]?.copy(
                transferredBytes = totalRead,
                progress = 1.0f,
                status = "completed"
            ) ?: return@withContext

            withContext(Dispatchers.Main) {
                onFileReceived(fileName, targetFile.absolutePath, senderDevId)
            }
        } catch (_: Exception) {
            activeTransfers[fileId] = activeTransfers[fileId]?.copy(status = "failed") ?: return@withContext
            try { targetFile?.delete() } catch (_: Exception) {}
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    fun sendFile(
        targetIp: String,
        fileUri: Uri,
        senderDevId: String,
        onComplete: (Boolean) -> Unit
    ) {
        val fileId = "send-" + System.currentTimeMillis()
        scope.launch {
            var success = false
            try {
                val contentResolver = context.contentResolver
                val fileName = queryFileName(fileUri) ?: "file_${System.currentTimeMillis()}"
                val fileSize = queryFileSize(fileUri)

                activeTransfers[fileId] = FileTransferProgress(
                    fileId = fileId,
                    fileName = fileName,
                    totalBytes = fileSize,
                    transferredBytes = 0,
                    progress = 0f,
                    isSending = true,
                    status = "transferring"
                )

                Socket().use { socket ->
                    socket.connect(InetSocketAddress(targetIp, FILE_PORT), 5000)
                    val output = socket.getOutputStream()

                    // Write Header
                    val header = "FILE_META|$fileName|$fileSize|$senderDevId\n"
                    output.write(header.toByteArray(Charsets.UTF_8))
                    output.flush()

                    // Stream Binary Bytes
                    val input = contentResolver.openInputStream(fileUri) ?: throw IOException("Cannot read file")
                    val buffer = ByteArray(CHUNK_SIZE)
                    var bytesRead: Int
                    var totalSent = 0L

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        totalSent += bytesRead
                        val progress = if (fileSize > 0) (totalSent.toFloat() / fileSize).coerceIn(0f, 1f) else 0.5f

                        activeTransfers[fileId] = activeTransfers[fileId]?.copy(
                            transferredBytes = totalSent,
                            progress = progress
                        ) ?: continue
                    }
                    output.flush()
                    input.close()
                    success = true

                    activeTransfers[fileId] = activeTransfers[fileId]?.copy(
                        transferredBytes = totalSent,
                        progress = 1f,
                        status = "completed"
                    ) ?: return@use
                }
            } catch (_: Exception) {
                activeTransfers[fileId] = activeTransfers[fileId]?.copy(status = "failed") ?: return@launch
            } finally {
                withContext(Dispatchers.Main) {
                    onComplete(success)
                }
            }
        }
    }

    fun queryFileName(uri: Uri): String? {
        var name: String? = null
        try {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val idx = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx != -1) name = it.getString(idx)
                }
            }
        } catch (_: Exception) {}
        return name ?: uri.lastPathSegment
    }

    fun queryFileSize(uri: Uri): Long {
        var size = 0L
        try {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val idx = it.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    if (idx != -1) size = it.getLong(idx)
                }
            }
        } catch (_: Exception) {}
        return size
    }

    fun stopServer() {
        isRunning = false
        try {
            serverSocket?.close()
            serverSocket = null
        } catch (_: Exception) {}
    }
}
