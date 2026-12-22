package com.retailpos.app.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Saves a cropped, compressed 256x256 square product icon from a camera frame.
 */
object ProductThumbnailHelper {
    private const val ICON_SIZE_PX = 256
    private const val JPEG_QUALITY = 80

    fun saveSquareThumbnail(
        context: Context,
        imageProxy: ImageProxy,
        keyHint: String? = null,
    ): String? {
        val rawBitmap = runCatching { imageProxy.toBitmap() }.getOrNull() ?: return null
        val rotation = imageProxy.imageInfo.rotationDegrees
        var rotated: Bitmap? = null
        var square: Bitmap? = null
        var scaled: Bitmap? = null
        return try {
            rotated = if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
            } else {
                rawBitmap
            }
            if (rotated !== rawBitmap && !rawBitmap.isRecycled) rawBitmap.recycle()

            val side = minOf(rotated.width, rotated.height)
            val xOffset = (rotated.width - side) / 2
            val yOffset = (rotated.height - side) / 2
            square = Bitmap.createBitmap(rotated, xOffset, yOffset, side, side)
            if (square !== rotated && !rotated.isRecycled) rotated.recycle()

            scaled = Bitmap.createScaledBitmap(square, ICON_SIZE_PX, ICON_SIZE_PX, true)
            if (scaled !== square && !square.isRecycled) square.recycle()

            val dir = File(context.filesDir, "product_icons").apply { mkdirs() }
            val safeKey = keyHint?.takeIf { it.isNotBlank() }?.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                ?: UUID.randomUUID().toString()
            val outFile = File(dir, "$safeKey.jpg")

            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
            }
            outFile.absolutePath
        } catch (_: Throwable) {
            null
        } finally {
            if (scaled != null && !scaled.isRecycled) scaled.recycle()
            if (square != null && square !== scaled && !square.isRecycled) square.recycle()
            if (rotated != null && rotated !== square && rotated !== scaled && !rotated.isRecycled) rotated.recycle()
            if (rawBitmap !== rotated && rawBitmap !== square && rawBitmap !== scaled && !rawBitmap.isRecycled) rawBitmap.recycle()
        }
    }

    fun deleteIfProductIcon(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.parentFile?.name == "product_icons" && file.exists()) {
                file.delete()
            }
        }
    }
}
