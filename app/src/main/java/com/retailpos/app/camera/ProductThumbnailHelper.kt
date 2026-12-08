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
        val rotated = if (rotation != 0) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                .also { if (it !== rawBitmap) rawBitmap.recycle() }
        } else {
            rawBitmap
        }

        val side = minOf(rotated.width, rotated.height)
        val xOffset = (rotated.width - side) / 2
        val yOffset = (rotated.height - side) / 2
        val square = Bitmap.createBitmap(rotated, xOffset, yOffset, side, side)
        if (square !== rotated) rotated.recycle()

        val scaled = Bitmap.createScaledBitmap(square, ICON_SIZE_PX, ICON_SIZE_PX, true)
        if (scaled !== square) square.recycle()

        val dir = File(context.filesDir, "product_icons").apply { mkdirs() }
        val safeKey = keyHint?.takeIf { it.isNotBlank() }?.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            ?: UUID.randomUUID().toString()
        val outFile = File(dir, "$safeKey.jpg")

        return runCatching {
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
            }
            outFile.absolutePath
        }.getOrNull().also {
            scaled.recycle()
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

    fun pruneOrphanedThumbnails(context: Context, referencedPaths: Set<String>) {
        val dir = File(context.filesDir, "product_icons")
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.absolutePath !in referencedPaths) {
                runCatching { file.delete() }
            }
        }
    }
}
