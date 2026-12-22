package com.retailpos.app.share

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object UpiPaymentHelper {
    private val VPA_REGEX = Regex("^[a-zA-Z0-9._-]{2,256}@[a-zA-Z0-9]{2,64}$")

    fun isValidVpa(vpa: String): Boolean = VPA_REGEX.matches(vpa.trim())

    fun buildUpiPayUri(
        vpa: String,
        payeeName: String,
        amountPaise: Long,
        transactionNote: String = "KiranaTap Bill",
        transactionRef: String = "",
    ): String {
        val cleanVpa = vpa.trim()
        require(isValidVpa(cleanVpa)) { "Invalid UPI VPA: $cleanVpa" }
        val params = buildList {
            add("pa" to cleanVpa)
            add("pn" to payeeName.ifBlank { "Shop" })
            add("cu" to "INR")
            if (amountPaise > 0L) {
                add("am" to java.math.BigDecimal.valueOf(amountPaise, 2).toPlainString())
            }
            if (transactionNote.isNotBlank()) {
                add("tn" to transactionNote)
            }
            if (transactionRef.isNotBlank()) {
                add("tr" to transactionRef)
            }
        }
        val query = params.joinToString("&") { (key, value) ->
            val encoded = if (key == "pa") value else java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")
            "$key=$encoded"
        }
        return "upi://pay?$query"
    }

    fun launchUpiApp(context: Context, upiUri: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUri)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Pay with UPI").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code (Byte mode, ECC Level M, Versions 1..12)
 * so dynamic UPI QR codes render offline without external library dependencies.
 */
object QrCodeMatrix {
    private val CAPACITY_M = intArrayOf(0, 14, 26, 42, 62, 84, 106, 122, 152, 180, 213, 251, 287)
    private val TOTAL_CODEWORDS = intArrayOf(0, 26, 44, 70, 100, 134, 172, 196, 242, 292, 346, 404, 466)
    private val ECC_PER_BLOCK_M = intArrayOf(0, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22)
    private val NUM_BLOCKS_M = intArrayOf(0, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8)

    private val ALIGNMENT_POS = arrayOf(
        intArrayOf(),
        intArrayOf(),
        intArrayOf(6, 18),
        intArrayOf(6, 22),
        intArrayOf(6, 26),
        intArrayOf(6, 30),
        intArrayOf(6, 34),
        intArrayOf(6, 22, 38),
        intArrayOf(6, 24, 42),
        intArrayOf(6, 26, 46),
        intArrayOf(6, 28, 50),
        intArrayOf(6, 30, 54),
        intArrayOf(6, 32, 58),
    )

    fun encode(text: String): Array<BooleanArray> {
        val data = text.toByteArray(Charsets.UTF_8)
        val version = (1..12).firstOrNull { data.size <= CAPACITY_M[it] }
            ?: throw IllegalArgumentException("QR payload exceeds maximum capacity (${CAPACITY_M[12]} bytes): ${data.size} bytes")
        val payload = data
        val size = version * 4 + 17

        val totalCw = TOTAL_CODEWORDS[version]
        val blocks = NUM_BLOCKS_M[version]
        val eccPerBlock = ECC_PER_BLOCK_M[version]
        val dataCwTotal = totalCw - blocks * eccPerBlock

        val bits = mutableListOf<Int>()
        fun pushBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add((value ushr i) and 1)
        }
        pushBits(0b0100, 4) // Byte mode
        pushBits(payload.size, if (version >= 10) 16 else 8)
        payload.forEach { b -> pushBits(b.toInt() and 0xFF, 8) }

        val dataBitsCap = dataCwTotal * 8
        pushBits(0, minOf(4, dataBitsCap - bits.size))
        while (bits.size % 8 != 0) bits.add(0)
        var padByte = 0xEC
        while (bits.size < dataBitsCap) {
            pushBits(padByte, 8)
            padByte = if (padByte == 0xEC) 0x11 else 0xEC
        }

        val dataBytes = IntArray(dataCwTotal) { idx ->
            var v = 0
            for (b in 0 until 8) v = (v shl 1) or bits[idx * 8 + b]
            v
        }

        val shortSize = dataCwTotal / blocks
        val remainder = dataCwTotal % blocks
        val shortBlocks = blocks - remainder
        var offset = 0
        val dataBlocks = Array(blocks) { b ->
            val len = if (b < shortBlocks) shortSize else shortSize + 1
            dataBytes.copyOfRange(offset, offset + len).also { offset += len }
        }
        val eccBlocks = Array(blocks) { b ->
            reedSolomonEcc(dataBlocks[b], eccPerBlock)
        }

        val interleaved = mutableListOf<Int>()
        for (i in 0 until shortSize) for (b in 0 until blocks) interleaved.add(dataBlocks[b][i])
        if (remainder > 0) {
            for (b in shortBlocks until blocks) interleaved.add(dataBlocks[b][shortSize])
        }
        for (i in 0 until eccPerBlock) for (b in 0 until blocks) interleaved.add(eccBlocks[b][i])

        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        fun setFunction(r: Int, c: Int, black: Boolean) {
            if (r in 0 until size && c in 0 until size) {
                modules[r][c] = black
                isFunction[r][c] = true
            }
        }

        fun drawFinder(row: Int, col: Int) {
            for (dr in -1..7) for (dc in -1..7) {
                val r = row + dr
                val c = col + dc
                if (r in 0 until size && c in 0 until size) {
                    val dist = maxOf(kotlin.math.abs(dr - 3), kotlin.math.abs(dc - 3))
                    setFunction(r, c, dist != 2 && dist != 4)
                }
            }
        }
        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        for (i in 8 until size - 8) {
            setFunction(6, i, i % 2 == 0)
            setFunction(i, 6, i % 2 == 0)
        }
        setFunction(size - 8, 8, true)

        val align = ALIGNMENT_POS[version]
        for (ar in align) for (ac in align) {
            if ((ar == 6 && ac == 6) || (ar == 6 && ac == size - 7) || (ar == size - 7 && ac == 6)) continue
            for (dr in -2..2) for (dc in -2..2) {
                val dist = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc))
                setFunction(ar + dr, ac + dc, dist != 1)
            }
        }

        for (i in 0..8) {
            if (i != 6) {
                isFunction[8][i] = true
                isFunction[i][8] = true
            }
        }
        for (i in size - 8 until size) {
            isFunction[8][i] = true
            isFunction[i][8] = true
        }
        if (version >= 7) {
            val vBits = versionInfoBits(version)
            for (i in 0 until 18) {
                val black = ((vBits ushr i) and 1) != 0
                val a = size - 11 + (i % 3)
                val b = i / 3
                setFunction(a, b, black)
                setFunction(b, a, black)
            }
        }

        var bitIdx = 0
        val totalBits = interleaved.size * 8
        var up = true
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right--
            for (vert in 0 until size) {
                val r = if (up) size - 1 - vert else vert
                for (j in 0..1) {
                    val c = right - j
                    if (!isFunction[r][c]) {
                        val bit = if (bitIdx < totalBits) {
                            ((interleaved[bitIdx / 8] ushr (7 - (bitIdx % 8))) and 1) == 1
                        } else false
                        bitIdx++
                        // Mask 0: (r + c) % 2 == 0
                        modules[r][c] = bit xor ((r + c) % 2 == 0)
                    }
                }
            }
            up = !up
            right -= 2
        }

        // Format info for ECC M (00) + Mask 0 (000) -> 0x5412 masked with 0x5412 -> 0x5412
        val formatBits = formatInfoBits(eccLevelM = 0, mask = 0)
        for (i in 0..14) setFormatBit(modules, size, i, (formatBits ushr (14 - i)) and 1 == 1)

        return modules
    }

    private fun versionInfoBits(version: Int): Int {
        var rem = version shl 12
        for (i in 17 downTo 12) {
            if (((rem ushr i) and 1) != 0) {
                rem = rem xor (0x1F25 shl (i - 12))
            }
        }
        return (version shl 12) or rem
    }

    private fun setFormatBit(modules: Array<BooleanArray>, size: Int, idx: Int, black: Boolean) {
        if (idx < 6) modules[8][idx] = black
        else if (idx == 6) modules[8][7] = black
        else if (idx == 7) modules[8][8] = black
        else if (idx == 8) modules[7][8] = black
        else modules[14 - idx][8] = black

        if (idx < 8) modules[size - 1 - idx][8] = black
        else modules[8][size - 15 + idx] = black
    }

    private fun formatInfoBits(eccLevelM: Int, mask: Int): Int {
        val data = (eccLevelM shl 3) or mask
        var rem = data
        for (i in 0 until 10) {
            rem = (rem shl 1) xor (((rem ushr 9) and 1) * 0x537)
        }
        return ((data shl 10) or rem) xor 0x5412
    }

    private fun reedSolomonEcc(data: IntArray, eccCount: Int): IntArray {
        val gen = IntArray(eccCount)
        gen[eccCount - 1] = 1
        var root = 1
        for (i in 0 until eccCount) {
            for (j in gen.indices) {
                gen[j] = gfMul(gen[j], root)
                if (j + 1 < gen.size) gen[j] = gen[j] xor gen[j + 1]
            }
            root = gfMul(root, 2)
        }
        val result = IntArray(eccCount)
        for (b in data) {
            val factor = b xor result[0]
            System.arraycopy(result, 1, result, 0, eccCount - 1)
            result[eccCount - 1] = 0
            for (j in 0 until eccCount) {
                result[j] = result[j] xor gfMul(gen[j], factor)
            }
        }
        return result
    }

    private fun gfMul(x: Int, y: Int): Int {
        var a = x
        var b = y
        var r = 0
        while (b > 0) {
            if ((b and 1) != 0) r = r xor a
            a = a shl 1
            if ((a and 0x100) != 0) a = a xor 0x11D
            b = b ushr 1
        }
        return r
    }
}

@Composable
fun UpiQrCodeView(
    upiUri: String,
    modifier: Modifier = Modifier,
    size: Dp = 180.dp,
) {
    val matrix = remember(upiUri) {
        runCatching { QrCodeMatrix.encode(upiUri) }.getOrNull()
    }
    if (matrix == null) {
        Box(
            modifier = modifier
                .size(size)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Tap Pay via UPI app",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    Canvas(
        modifier = modifier
            .size(size)
            .background(Color.White, RoundedCornerShape(12.dp))
            .padding(16.dp),
    ) {
        val n = matrix.size
        val cell = this.size.width / n
        for (r in 0 until n) {
            for (c in 0 until n) {
                if (matrix[r][c]) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(c * cell, r * cell),
                        size = Size(cell + 0.5f, cell + 0.5f),
                    )
                }
            }
        }
    }
}
