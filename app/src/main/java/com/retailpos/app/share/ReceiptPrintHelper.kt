package com.retailpos.app.share

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import com.retailpos.app.domain.RetailMoney
import com.retailpos.app.ui.DemoBill
import com.retailpos.app.ui.DemoCustomer
import com.retailpos.app.ui.moneyPaise
import com.retailpos.app.ui.quantityLabel
import java.io.FileOutputStream
import java.io.IOException

object ReceiptPrintHelper {
    fun printReceipt(
        context: Context,
        shopName: String,
        shopPhone: String,
        receiptHeader: String,
        receiptFooter: String,
        bill: DemoBill,
        customer: DemoCustomer?,
    ): Boolean {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val jobName = "$shopName Receipt ${bill.number}"
        val adapter = ReceiptPrintAdapter(
            context = context,
            shopName = shopName,
            shopPhone = shopPhone,
            receiptHeader = receiptHeader,
            receiptFooter = receiptFooter,
            bill = bill,
            customer = customer,
        )
        return runCatching {
            printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            true
        }.getOrDefault(false)
    }

    private class ReceiptPrintAdapter(
        private val context: Context,
        private val shopName: String,
        private val shopPhone: String,
        private val receiptHeader: String,
        private val receiptFooter: String,
        private val bill: DemoBill,
        private val customer: DemoCustomer?,
    ) : PrintDocumentAdapter() {
        private var pdfDocument: PrintedPdfDocument? = null
        private var paginatedPages: List<List<DrawOp>> = emptyList()

        private val marginX = 36f
        private val topMargin = 48f
        private val bottomMargin = 44f

        private sealed interface DrawOp {
            val height: Float

            data class TextLine(val text: String, val paint: Paint, override val height: Float) : DrawOp
            data class SplitRow(
                val leftText: String,
                val rightText: String,
                val leftPaint: Paint,
                val rightPaint: Paint,
                override val height: Float,
            ) : DrawOp
            data class Rule(override val height: Float = 12f) : DrawOp
            data class Space(override val height: Float) : DrawOp
        }

        private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
            val safeWidth = maxWidth.coerceAtLeast(40f)
            val result = mutableListOf<String>()
            text.split('\n').forEach { paragraph ->
                var remaining = paragraph.trim()
                if (remaining.isEmpty()) {
                    result += ""
                    return@forEach
                }
                while (remaining.isNotEmpty()) {
                    val count = paint.breakText(remaining, true, safeWidth, null).coerceAtLeast(1)
                    if (count >= remaining.length) {
                        result += remaining
                        break
                    }
                    val spaceIdx = remaining.lastIndexOf(' ', count)
                    val breakIdx = if (spaceIdx > count / 2) spaceIdx else count
                    result += remaining.substring(0, breakIdx).trimEnd()
                    remaining = remaining.substring(breakIdx).trimStart()
                }
            }
            return result
        }

        private fun buildPaginatedOps(pageWidth: Float, pageHeight: Float): List<List<DrawOp>> {
            val contentWidth = (pageWidth - marginX * 2f).coerceAtLeast(120f)
            val maxContentHeight = (pageHeight - topMargin - bottomMargin).coerceAtLeast(160f)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 11.5f
            }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val rightBoldPaint = Paint(boldPaint).apply {
                textAlign = Paint.Align.RIGHT
            }
            val rightBodyPaint = Paint(bodyPaint).apply {
                textAlign = Paint.Align.RIGHT
            }

            val allOps = mutableListOf<DrawOp>()
            wrapText(shopName, titlePaint, contentWidth).forEach { line ->
                allOps += DrawOp.TextLine(line, titlePaint, 20f)
            }
            if (shopPhone.isNotBlank()) {
                wrapText("Phone: $shopPhone", bodyPaint, contentWidth).forEach { line ->
                    allOps += DrawOp.TextLine(line, bodyPaint, 16f)
                }
            }
            if (receiptHeader.isNotBlank()) {
                wrapText(receiptHeader, bodyPaint, contentWidth).forEach { line ->
                    allOps += DrawOp.TextLine(line, bodyPaint, 16f)
                }
            }
            wrapText("Receipt: ${bill.number}  |  ${bill.dateLabel} ${bill.timeLabel}", bodyPaint, contentWidth).forEach { line ->
                allOps += DrawOp.TextLine(line, bodyPaint, 15f)
            }
            allOps += DrawOp.Rule(14f)

            bill.lines.forEach { line ->
                val lineTotal = RetailMoney.lineTotalPaise(line.unitPricePaise, line.quantity)
                val priceText = moneyPaise(lineTotal)
                val priceWidth = rightBoldPaint.measureText(priceText)
                val maxNameWidth = (contentWidth - priceWidth - 12f).coerceAtLeast(60f)
                val wrappedName = wrapText(line.name, boldPaint, maxNameWidth)
                wrappedName.forEachIndexed { idx, part ->
                    if (idx == 0) {
                        allOps += DrawOp.SplitRow(part, priceText, boldPaint, rightBoldPaint, 15f)
                    } else {
                        allOps += DrawOp.TextLine(part, boldPaint, 14f)
                    }
                }
                allOps += DrawOp.TextLine(
                    "${quantityLabel(line.quantity)} ${line.unit} x ${moneyPaise(line.unitPricePaise)}",
                    bodyPaint,
                    17f,
                )
            }

            allOps += DrawOp.Rule(14f)
            if (bill.discountPaise > 0L) {
                allOps += DrawOp.SplitRow(
                    "Bill discount",
                    "-${moneyPaise(bill.discountPaise)}",
                    bodyPaint,
                    rightBodyPaint,
                    16f,
                )
            }
            allOps += DrawOp.SplitRow("Total", moneyPaise(bill.totalPaise), boldPaint, rightBoldPaint, 18f)
            allOps += DrawOp.TextLine("Payment: ${bill.method}", bodyPaint, 16f)
            if (customer != null) {
                wrapText("Customer: ${customer.name} (${customer.phone})", bodyPaint, contentWidth).forEach { line ->
                    allOps += DrawOp.TextLine(line, bodyPaint, 16f)
                }
            }
            if (receiptFooter.isNotBlank()) {
                allOps += DrawOp.Space(8f)
                wrapText(receiptFooter, bodyPaint, contentWidth).forEach { line ->
                    allOps += DrawOp.TextLine(line, bodyPaint, 16f)
                }
            }

            val pages = mutableListOf<List<DrawOp>>()
            var currentPage = mutableListOf<DrawOp>()
            var usedHeight = 0f
            for (op in allOps) {
                if (currentPage.isNotEmpty() && usedHeight + op.height > maxContentHeight) {
                    pages += currentPage
                    currentPage = mutableListOf()
                    usedHeight = 0f
                }
                currentPage += op
                usedHeight += op.height
            }
            if (currentPage.isNotEmpty()) pages += currentPage
            return if (pages.isEmpty()) listOf(emptyList()) else pages
        }

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?,
        ) {
            pdfDocument?.close()
            pdfDocument = null
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            pdfDocument = PrintedPdfDocument(context, newAttributes)
            val pageWidthPt = ((newAttributes.mediaSize?.widthMils ?: 8267) * 72f) / 1000f
            val pageHeightPt = ((newAttributes.mediaSize?.heightMils ?: 11692) * 72f) / 1000f
            paginatedPages = buildPaginatedOps(pageWidthPt, pageHeightPt)
            val info = PrintDocumentInfo.Builder("receipt_${bill.number}.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(paginatedPages.size)
                .build()
            callback.onLayoutFinished(info, true)
        }

        private fun isPageInRange(pageIndex: Int, ranges: Array<out PageRange>): Boolean {
            if (ranges.isEmpty()) return true
            return ranges.any { range ->
                range == PageRange.ALL_PAGES || (pageIndex >= range.start && pageIndex <= range.end)
            }
        }

        override fun onWrite(
            pages: Array<out PageRange>,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            val doc = pdfDocument ?: run {
                callback.onWriteFailed("Print document unavailable")
                return
            }
            try {
                val writtenRanges = mutableListOf<PageRange>()
                for (pageIndex in paginatedPages.indices) {
                    if (!isPageInRange(pageIndex, pages)) continue
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        return
                    }
                    val page = doc.startPage(pageIndex)
                    drawReceiptPage(page, pageIndex)
                    doc.finishPage(page)
                    writtenRanges += PageRange(pageIndex, pageIndex)
                }

                FileOutputStream(destination.fileDescriptor).use { out ->
                    doc.writeTo(out)
                }
                callback.onWriteFinished(
                    if (writtenRanges.isEmpty()) arrayOf(PageRange.ALL_PAGES) else writtenRanges.toTypedArray()
                )
            } catch (e: IOException) {
                callback.onWriteFailed(e.message ?: "Failed to write PDF receipt")
            } catch (e: RuntimeException) {
                callback.onWriteFailed(e.message ?: "Failed to render PDF receipt")
            } finally {
                doc.close()
                pdfDocument = null
            }
        }

        override fun onFinish() {
            pdfDocument?.close()
            pdfDocument = null
            super.onFinish()
        }

        private fun drawReceiptPage(page: PdfDocument.Page, pageIndex: Int) {
            val canvas = page.canvas
            val left = marginX
            val right = (page.info.pageWidth - marginX).coerceAtLeast(left + 40f)
            var y = topMargin
            val rulePaint = Paint().apply { strokeWidth = 1f }

            if (pageIndex > 0) {
                val contPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = 10.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val header = "$shopName — Receipt: ${bill.number} (Page ${pageIndex + 1}/${paginatedPages.size})"
                wrapText(header, contPaint, right - left).forEach { line ->
                    canvas.drawText(line, left, y, contPaint)
                    y += 14f
                }
                canvas.drawLine(left, y - 6f, right, y - 6f, rulePaint)
                y += 10f
            }

            paginatedPages[pageIndex].forEach { op ->
                when (op) {
                    is DrawOp.TextLine -> {
                        canvas.drawText(op.text, left, y, op.paint)
                        y += op.height
                    }
                    is DrawOp.SplitRow -> {
                        canvas.drawText(op.leftText, left, y, op.leftPaint)
                        canvas.drawText(op.rightText, right, y, op.rightPaint)
                        y += op.height
                    }
                    is DrawOp.Rule -> {
                        canvas.drawLine(left, y - 6f, right, y - 6f, rulePaint)
                        y += op.height
                    }
                    is DrawOp.Space -> {
                        y += op.height
                    }
                }
            }
        }
    }
}
