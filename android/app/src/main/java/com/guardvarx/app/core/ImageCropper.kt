package com.guardvarx.app.core

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File

/**
 * Safely copies content URI bytes to a temporary file in cacheDir immediately upon selection.
 * This guarantees that content resolver stream permissions are preserved and available for multiple reads.
 */
fun copyUriToTempFile(context: Context, uri: Uri): String? {
    return try {
        val tempFile = File(context.cacheDir, "crop_source_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            tempFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        if (tempFile.exists() && tempFile.length() > 0) tempFile.absolutePath else null
    } catch (e: Exception) {
        android.util.Log.e("ImageCropper", "Failed to copy URI to temp file", e)
        null
    }
}

/**
 * Decodes a bitmap from an absolute file path or content URI safely,
 * applying appropriate downsampling to avoid OOM and respecting EXIF orientation.
 */
@SuppressLint("ExifInterface")
fun decodeSampledBitmap(context: Context, source: String, maxDim: Int = 1080): Bitmap? {
    return try {
        val filePath = if (source.startsWith("content://") || source.startsWith("file://")) {
            copyUriToTempFile(context, Uri.parse(source)) ?: return null
        } else {
            source
        }

        val file = File(filePath)
        if (!file.exists() || file.length() == 0L) return null

        // 1. Measure dimensions
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOptions)
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return null

        var sampleSize = 1
        while (boundsOptions.outWidth / sampleSize > maxDim || boundsOptions.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }

        // 2. Decode sampled bitmap
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOptions) ?: return null

        // 3. Check EXIF orientation using the file path
        val exifAngle = try {
            val exif = ExifInterface(file.absolutePath)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } catch (_: Exception) {
            0f
        }

        if (exifAngle != 0f) {
            val matrix = Matrix().apply { postRotate(exifAngle) }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated != decoded) decoded.recycle()
            rotated
        } else {
            decoded
        }
    } catch (e: Exception) {
        android.util.Log.e("ImageCropper", "Failed to decode sampled bitmap", e)
        null
    }
}

/**
 * Crops the transformed bitmap into a square avatar file and saves it in app storage.
 */
fun cropAndSaveAvatar(
    context: Context,
    sourceBitmap: Bitmap,
    panX: Float,
    panY: Float,
    zoom: Float,
    rotationDeg: Float,
    viewportPx: Float,
    outputSize: Int = 512
): String? {
    return try {
        val outBitmap = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val vW = viewportPx
        val vH = viewportPx
        val bW = sourceBitmap.width.toFloat()
        val bH = sourceBitmap.height.toFloat()
        val baseScale = maxOf(vW / bW, vH / bH)

        val scaleFactor = outputSize.toFloat() / vW
        canvas.save()
        canvas.translate(outputSize / 2f + (panX * scaleFactor), outputSize / 2f + (panY * scaleFactor))
        canvas.rotate(rotationDeg)
        val finalScale = baseScale * zoom * scaleFactor
        canvas.scale(finalScale, finalScale)
        canvas.drawBitmap(sourceBitmap, -bW / 2f, -bH / 2f, paint)
        canvas.restore()

        val destFile = File(context.filesDir, "custom_avatar_${System.currentTimeMillis()}.jpg")
        destFile.outputStream().use { out ->
            outBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        outBitmap.recycle()
        destFile.absolutePath
    } catch (_: Exception) {
        null
    }
}

/**
 * Interactive Profile Image Crop and Edit Dialog.
 * Allows user to pan, zoom (gesture or slider), rotate in 90° increments, and preview inside a circular frame.
 */
@Composable
fun ImageCropDialog(
    imageSource: String,
    onDismiss: () -> Unit,
    onCropSaved: (String) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    // Transformation States
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var rotationDeg by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(imageSource) {
        isLoading = true
        bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            decodeSampledBitmap(context, imageSource)
        }
        isLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.85f))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = GV.Surface2),
                border = BorderStroke(1.dp, GV.Cyan.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(GV.Cyan.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Crop, null, tint = GV.Cyan, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Crop & Edit Avatar", style = GVType.H2.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold))
                                Text("Pan, zoom and frame your photo", style = GVType.Small.copy(color = GV.Mute, fontSize = 11.sp))
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, "Close", tint = GV.Mute, modifier = Modifier.size(18.dp))
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    val viewportDp = 260.dp
                    val viewportPx = with(density) { viewportDp.toPx() }

                    // Viewport / Preview Box
                    Box(
                        modifier = Modifier
                            .size(viewportDp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF090B0E))
                            .border(1.dp, GV.Line, RoundedCornerShape(16.dp))
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    zoom = (zoom * gestureZoom).coerceIn(0.6f, 4.0f)
                                    panX += pan.x
                                    panY += pan.y
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val currentBmp = bitmap
                        if (isLoading) {
                            CircularProgressIndicator(color = GV.Cyan, modifier = Modifier.size(36.dp))
                        } else if (currentBmp != null) {
                            Canvas(Modifier.fillMaxSize()) {
                                val vW = size.width
                                val vH = size.height
                                val bW = currentBmp.width.toFloat()
                                val bH = currentBmp.height.toFloat()
                                val baseScale = maxOf(vW / bW, vH / bH)

                                drawIntoCanvas { composeCanvas ->
                                    val nativeCanvas = composeCanvas.nativeCanvas
                                    nativeCanvas.save()
                                    nativeCanvas.translate(vW / 2f + panX, vH / 2f + panY)
                                    nativeCanvas.rotate(rotationDeg)
                                    val totalScale = baseScale * zoom
                                    nativeCanvas.scale(totalScale, totalScale)
                                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                                    nativeCanvas.drawBitmap(currentBmp, -bW / 2f, -bH / 2f, paint)
                                    nativeCanvas.restore()
                                }

                                // Circular mask overlay (EvenOdd cutout)
                                val radius = (minOf(vW, vH) / 2f) - 6.dp.toPx()
                                val centerOffset = Offset(vW / 2f, vH / 2f)
                                val maskPath = Path().apply {
                                    addRect(Rect(0f, 0f, vW, vH))
                                    addOval(Rect(centerOffset.x - radius, centerOffset.y - radius, centerOffset.x + radius, centerOffset.y + radius))
                                    fillType = PathFillType.EvenOdd
                                }
                                drawPath(maskPath, color = Color.Black.copy(alpha = 0.65f))

                                // Glowing Cyan Aperture Border
                                drawCircle(
                                    color = Color(0xFF00E5FF),
                                    radius = radius,
                                    center = centerOffset,
                                    style = Stroke(width = 2.dp.toPx())
                                )

                                // Subtle alignment crosshairs
                                drawLine(
                                    color = Color(0x5500E5FF),
                                    start = Offset(centerOffset.x - 14.dp.toPx(), centerOffset.y),
                                    end = Offset(centerOffset.x + 14.dp.toPx(), centerOffset.y),
                                    strokeWidth = 1.dp.toPx()
                                )
                                drawLine(
                                    color = Color(0x5500E5FF),
                                    start = Offset(centerOffset.x, centerOffset.y - 14.dp.toPx()),
                                    end = Offset(centerOffset.x, centerOffset.y + 14.dp.toPx()),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                        } else {
                            Text("Unable to load image", color = GV.Red, fontSize = 12.sp)
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Zoom Controls
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.ZoomOut, "Zoom Out", tint = GV.Mute, modifier = Modifier.size(18.dp))
                        Slider(
                            value = zoom,
                            onValueChange = { zoom = it },
                            valueRange = 0.6f..3.5f,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = GV.Cyan,
                                activeTrackColor = GV.Cyan,
                                inactiveTrackColor = GV.Line
                            )
                        )
                        Icon(Icons.Default.ZoomIn, "Zoom In", tint = GV.Mute, modifier = Modifier.size(18.dp))
                    }

                    // Adjustment tools (Rotate, Reset)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { rotationDeg = (rotationDeg + 90f) % 360f },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, GV.Line),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.RotateRight, null, tint = GV.Cyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Rotate 90°", style = GVType.Small.copy(color = GV.Text, fontSize = 12.sp))
                        }

                        OutlinedButton(
                            onClick = {
                                panX = 0f
                                panY = 0f
                                zoom = 1f
                                rotationDeg = 0f
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, GV.Line),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Refresh, null, tint = GV.Mute, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reset", style = GVType.Small.copy(color = GV.Mute, fontSize = 12.sp))
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Dialog Actions (Cancel & Save)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GvButton(
                            "Cancel",
                            onClick = onDismiss,
                            variant = BtnVariant.Ghost,
                            modifier = Modifier.weight(1f)
                        )
                        GvButton(
                            "Apply & Save",
                            onClick = {
                                val bmp = bitmap
                                if (bmp != null) {
                                    val saved = cropAndSaveAvatar(
                                        context = context,
                                        sourceBitmap = bmp,
                                        panX = panX,
                                        panY = panY,
                                        zoom = zoom,
                                        rotationDeg = rotationDeg,
                                        viewportPx = viewportPx,
                                        outputSize = 512
                                    )
                                    if (saved != null) {
                                        onCropSaved(saved)
                                        onDismiss()
                                    }
                                }
                            },
                            variant = BtnVariant.Success,
                            icon = Icons.Default.Check,
                            enabled = bitmap != null,
                            modifier = Modifier.weight(1.3f)
                        )
                    }
                }
            }
        }
    }
}
