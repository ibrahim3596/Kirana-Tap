package com.retailpos.app.camera

import android.graphics.Bitmap
import java.nio.ByteBuffer

data class SharpnessMetrics(
    val meanLuma: Int,
    val glareRatio: Float,
    val sharpnessScore: Float,
) {
    val isLowLight: Boolean get() = meanLuma < 55
    val hasGlare: Boolean get() = glareRatio > 0.25f
}

data class CropRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

/**
 * 100% pure-Kotlin frame preprocessing utilities (zero OpenCV / zero native `.so` binaries,
 * 16 KB page-size safe) operating directly on CameraX Y-plane luminance buffers.
 */
object CameraFramePreprocessor {
    private const val GLARE_THRESHOLD_Y = 250

    /**
     * Zero-allocation ByteBuffer overload of [computeGlareAwareSharpness] to avoid
     * copying ~921 KB Y-planes every camera frame on mid-range devices.
     */
    fun computeGlareAwareSharpness(
        yBuffer: ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int = width,
        pixelStride: Int = 1,
    ): SharpnessMetrics {
        val length = yBuffer.remaining()
        if (width < 3 || height < 3 || rowStride <= 0 || pixelStride <= 0 || length <= 0) {
            return SharpnessMetrics(meanLuma = 128, glareRatio = 0f, sharpnessScore = 0f)
        }
        val basePos = yBuffer.position()
        val roiLeft = (width / 4).coerceAtLeast(1)
        val roiRight = ((width * 3) / 4).coerceAtMost(width - 2)
        val roiTop = (height / 4).coerceAtLeast(1)
        val roiBottom = ((height * 3) / 4).coerceAtMost(height - 2)
        if (roiLeft > roiRight || roiTop > roiBottom) {
            return SharpnessMetrics(meanLuma = 128, glareRatio = 0f, sharpnessScore = 0f)
        }
        val step = if (width >= 640 || height >= 480) 2 else 1

        var lumaSum = 0L
        var totalSamples = 0
        var glareCount = 0
        var lapSum = 0.0
        var lapSqSum = 0.0
        var lapCount = 0

        var y = roiTop
        while (y <= roiBottom) {
            val rowOff = y * rowStride
            val upOff = (y - 1) * rowStride
            val downOff = (y + 1) * rowStride
            var x = roiLeft
            while (x <= roiRight) {
                val colOff = x * pixelStride
                val cIdx = rowOff + colOff
                val lIdx = rowOff + (x - 1) * pixelStride
                val rIdx = rowOff + (x + 1) * pixelStride
                val uIdx = upOff + colOff
                val dIdx = downOff + colOff

                if (cIdx < length && lIdx < length && rIdx < length && uIdx < length && dIdx < length) {
                    val c = yBuffer.get(basePos + cIdx).toInt() and 0xFF
                    lumaSum += c
                    totalSamples++
                    if (c >= GLARE_THRESHOLD_Y) {
                        glareCount++
                    } else {
                        val l = yBuffer.get(basePos + lIdx).toInt() and 0xFF
                        val r = yBuffer.get(basePos + rIdx).toInt() and 0xFF
                        val u = yBuffer.get(basePos + uIdx).toInt() and 0xFF
                        val d = yBuffer.get(basePos + dIdx).toInt() and 0xFF
                        if (l < GLARE_THRESHOLD_Y && r < GLARE_THRESHOLD_Y && u < GLARE_THRESHOLD_Y && d < GLARE_THRESHOLD_Y) {
                            val lap = (4 * c - l - r - u - d).toDouble()
                            lapSum += lap
                            lapSqSum += lap * lap
                            lapCount++
                        }
                    }
                }
                x += step
            }
            y += step
        }

        if (totalSamples == 0) {
            return SharpnessMetrics(meanLuma = 128, glareRatio = 0f, sharpnessScore = 0f)
        }
        val meanLuma = (lumaSum / totalSamples).toInt()
        val glareRatio = glareCount.toFloat() / totalSamples.toFloat()
        val variance = if (lapCount > 1) {
            val meanLap = lapSum / lapCount
            ((lapSqSum / lapCount) - (meanLap * meanLap)).coerceAtLeast(0.0).toFloat()
        } else {
            0f
        }
        return SharpnessMetrics(
            meanLuma = meanLuma,
            glareRatio = glareRatio,
            sharpnessScore = variance,
        )
    }

    /**
     * Computes 4-neighbor Laplacian variance over the central ROI while discounting
     * saturated glare pixels (`Y >= 250`) so shiny Indian laminate pouches do not
     * inflate sharpness scores.
     */
    fun computeGlareAwareSharpness(
        yPlane: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int = width,
        pixelStride: Int = 1,
    ): SharpnessMetrics {
        if (width < 3 || height < 3 || rowStride <= 0 || pixelStride <= 0 || yPlane.isEmpty()) {
            return SharpnessMetrics(meanLuma = 128, glareRatio = 0f, sharpnessScore = 0f)
        }
        return computeGlareAwareSharpness(
            yBuffer = ByteBuffer.wrap(yPlane),
            width = width,
            height = height,
            rowStride = rowStride,
            pixelStride = pixelStride,
        )
    }

    /**
     * Inverts luminance (`255 - y`) on the given reticle crop ROI into packed grayscale ARGB
     * so ML Kit can decode white-on-dark Indian packs and bottles.
     */
    fun invertLumaRoiToGrayscaleArgb(
        yPlane: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int = width,
        pixelStride: Int = 1,
        cropRect: CropRect? = null,
    ): IntArray {
        if (width <= 0 || height <= 0 || rowStride <= 0 || pixelStride <= 0 || yPlane.isEmpty()) {
            return IntArray(0)
        }
        val left = (cropRect?.left ?: 0).coerceIn(0, width - 1)
        val top = (cropRect?.top ?: 0).coerceIn(0, height - 1)
        val right = (cropRect?.right ?: width).coerceIn(left + 1, width)
        val bottom = (cropRect?.bottom ?: height).coerceIn(top + 1, height)

        val cropW = right - left
        val cropH = bottom - top
        val out = IntArray(cropW * cropH)

        var outIdx = 0
        for (y in top until bottom) {
            val rowOff = y * rowStride
            for (x in left until right) {
                val idx = rowOff + x * pixelStride
                val luma = if (idx < yPlane.size) (yPlane[idx].toInt() and 0xFF) else 0
                val inv = 255 - luma
                out[outIdx++] = (0xFF shl 24) or (inv shl 16) or (inv shl 8) or inv
            }
        }
        return out
    }

    /**
     * Android convenience wrapper converting inverted Y-plane ROI pixels to an ARGB_8888 Bitmap.
     * Caller owns recycling the returned Bitmap.
     */
    fun createInvertedBitmap(
        yPlane: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int = width,
        pixelStride: Int = 1,
        cropRect: CropRect? = null,
    ): Bitmap? {
        if (width <= 0 || height <= 0) return null
        val left = (cropRect?.left ?: 0).coerceIn(0, width - 1)
        val top = (cropRect?.top ?: 0).coerceIn(0, height - 1)
        val right = (cropRect?.right ?: width).coerceIn(left + 1, width)
        val bottom = (cropRect?.bottom ?: height).coerceIn(top + 1, height)
        val argb = invertLumaRoiToGrayscaleArgb(
            yPlane = yPlane,
            width = width,
            height = height,
            rowStride = rowStride,
            pixelStride = pixelStride,
            cropRect = CropRect(left, top, right, bottom),
        )
        if (argb.isEmpty()) return null
        return runCatching {
            Bitmap.createBitmap(argb, right - left, bottom - top, Bitmap.Config.ARGB_8888)
        }.getOrNull()
    }

    /**
     * Fast 3×3 morphological closing (dilation then erosion) followed by integral-image
     * adaptive thresholding to connect broken CIJ dot-matrix expiry dots on strips `<= 200×60`.
     *
     * Expects dark ink dots (low luma) on a brighter background (high luma); returns binarized
     * values `0` (ink) or `255` (background).
     */
    fun preprocessDotMatrixExpiryStrip(
        grayPixels: IntArray,
        width: Int,
        height: Int,
    ): IntArray {
        val size = width * height
        if (width <= 0 || height <= 0 || grayPixels.size < size) return IntArray(0)
        if (width < 3 || height < 3) {
            return IntArray(size) { i -> (grayPixels[i] and 0xFF) }
        }

        // Clamp input to 0..255 and invert internally so ink dots become bright peaks for closing.
        val inv = IntArray(size) { i -> 255 - grayPixels[i].coerceIn(0, 255) }

        // 1a. 3×3 Dilation (max) — bridges gaps between broken dot-matrix dots.
        val dilated = IntArray(size)
        for (y in 0 until height) {
            val yMin = (y - 1).coerceAtLeast(0)
            val yMax = (y + 1).coerceAtMost(height - 1)
            for (x in 0 until width) {
                val xMin = (x - 1).coerceAtLeast(0)
                val xMax = (x + 1).coerceAtMost(width - 1)
                var maxVal = 0
                for (ny in yMin..yMax) {
                    val rowOff = ny * width
                    for (nx in xMin..xMax) {
                        val v = inv[rowOff + nx]
                        if (v > maxVal) maxVal = v
                    }
                }
                dilated[y * width + x] = maxVal
            }
        }

        // 1b. 3×3 Erosion (min) — restores stroke width while preserving connected bridges.
        val closed = IntArray(size)
        for (y in 0 until height) {
            val yMin = (y - 1).coerceAtLeast(0)
            val yMax = (y + 1).coerceAtMost(height - 1)
            for (x in 0 until width) {
                val xMin = (x - 1).coerceAtLeast(0)
                val xMax = (x + 1).coerceAtMost(width - 1)
                var minVal = 255
                for (ny in yMin..yMax) {
                    val rowOff = ny * width
                    for (nx in xMin..xMax) {
                        val v = dilated[rowOff + nx]
                        if (v < minVal) minVal = v
                    }
                }
                // Invert back so ink is dark (low intensity) and background is light.
                closed[y * width + x] = 255 - minVal
            }
        }

        // 2. Integral-image adaptive thresholding (O(W * H)).
        val stride = width + 1
        val integral = LongArray(stride * (height + 1))
        for (y in 1..height) {
            var rowSum = 0L
            val srcOff = (y - 1) * width
            val curOff = y * stride
            val prevOff = (y - 1) * stride
            for (x in 1..width) {
                rowSum += closed[srcOff + (x - 1)]
                integral[curOff + x] = integral[prevOff + x] + rowSum
            }
        }

        val radius = (minOf(width, height) / 4).coerceIn(3, 12)
        val offsetC = 10
        val out = IntArray(size)
        for (y in 0 until height) {
            val y0 = (y - radius).coerceAtLeast(0)
            val y1 = (y + radius).coerceAtMost(height - 1)
            for (x in 0 until width) {
                val x0 = (x - radius).coerceAtLeast(0)
                val x1 = (x + radius).coerceAtMost(width - 1)
                val count = ((x1 - x0 + 1) * (y1 - y0 + 1)).toLong()
                val sum = integral[(y1 + 1) * stride + (x1 + 1)] -
                    integral[y0 * stride + (x1 + 1)] -
                    integral[(y1 + 1) * stride + x0] +
                    integral[y0 * stride + x0]
                val localMean = sum / count
                val idx = y * width + x
                out[idx] = if (closed[idx] < localMean - offsetC) 0 else 255
            }
        }
        return out
    }
}
