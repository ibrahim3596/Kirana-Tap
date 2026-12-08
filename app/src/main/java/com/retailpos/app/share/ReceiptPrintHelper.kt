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

        private val linesPerPage = 18
        private var totalPages = 1

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?,
        ) {
            pdfDocument?.close()
            pdfDocument = PrintedPdfDocument(context, newAttributes)
            if (cancellationSignal?.isCanceled == true) {
                pdfDocument?.close()
                pdfDocument = null
                callback.onLayoutCancelled()
                return
            }
            totalPages = ((bill.lines.size - 1).coerceAtLeast(0) / linesPerPage) + 1
            val info = PrintDocumentInfo.Builder("receipt_${bill.number}.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(totalPages)
                .build()
            callback.onLayoutFinished(info, true)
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
            for (pageIndex in 0 until totalPages) {
                if (cancellationSignal?.isCanceled == true) {
                    doc.close()
                    pdfDocument = null
                    callback.onWriteCancelled()
                    return
                }
                val page = doc.startPage(pageIndex)
                drawReceipt(page, pageIndex)
                doc.finishPage(page)
            }

            try {
                FileOutputStream(destination.fileDescriptor).use { out ->
                    doc.writeTo(out)
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: IOException) {
                callback.onWriteFailed(e.message ?: "Failed to write PDF receipt")
            } finally {
                doc.close()
                pdfDocument = null
            }
        }

        private fun drawReceipt(page: PdfDocument.Page, pageIndex: Int = 0) {
            val canvas = page.canvas
            val left = 36f
            val right = (page.info.pageWidth - 36).toFloat()
            var y = 48f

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
            val rulePaint = Paint().apply {
                strokeWidth = 1f
            }

            if (pageIndex == 0) {
                canvas.drawText(shopName, left, y, titlePaint)
                y += 18f
                if (shopPhone.isNotBlank()) {
                    canvas.drawText("Phone: $shopPhone", left, y, bodyPaint)
                    y += 16f
                }
                if (receiptHeader.isNotBlank()) {
                    canvas.drawText(receiptHeader, left, y, bodyPaint)
                    y += 16f
                }
                canvas.drawText("Receipt: ${bill.number}  |  ${bill.dateLabel} ${bill.timeLabel}", left, y, bodyPaint)
                y += 14f
            } else {
                canvas.drawText(
                    "$shopName — Receipt: ${bill.number} (Page ${pageIndex + 1}/$totalPages)",
                    left,
                    y,
                    boldPaint,
                )
                y += 16f
            }
            canvas.drawLine(left, y, right, y, rulePaint)
            y += 18f

            val pageLines = bill.lines.drop(pageIndex * linesPerPage).take(linesPerPage)
            pageLines.forEach { line ->
                val lineTotal = RetailMoney.lineTotalPaise(line.unitPricePaise, line.quantity)
                val priceText = moneyPaise(lineTotal)
                val priceWidth = rightBoldPaint.measureText(priceText)
                val maxNameWidth = (right - left - priceWidth - 12f).coerceAtLeast(60f)
                val firstCount = boldPaint.breakText(line.name, true, maxNameWidth, null)
                val firstLine = line.name.substring(0, firstCount)
                canvas.drawText(firstLine, left, y, boldPaint)
                canvas.drawText(priceText, right, y, rightBoldPaint)
                y += 15f
                if (firstCount < line.name.length) {
                    val rest = line.name.substring(firstCount).trimStart()
                    val secondCount = boldPaint.breakText(rest, true, maxNameWidth, null)
                    val secondLine = if (secondCount < rest.length && secondCount > 1) {
                        rest.substring(0, secondCount - 1) + "…"
                    } else {
                        rest.substring(0, secondCount)
                    }
                    canvas.drawText(secondLine, left, y, boldPaint)
                    y += 14f
                }
                canvas.drawText(
                    "${quantityLabel(line.quantity)} ${line.unit} x ${moneyPaise(line.unitPricePaise)}",
                    left,
                    y,
                    bodyPaint,
                )
                y += 18f
            }

            if (pageIndex == totalPages - 1) {
                canvas.drawLine(left, y, right, y, rulePaint)
                y += 18f

                if (bill.discountPaise > 0L) {
                    canvas.drawText("Bill discount", left, y, bodyPaint)
                    canvas.drawText("-${moneyPaise(bill.discountPaise)}", right, y, rightBodyPaint)
                    y += 16f
                }

                canvas.drawText("Total", left, y, boldPaint)
                canvas.drawText(moneyPaise(bill.totalPaise), right, y, rightBoldPaint)
                y += 18f
                canvas.drawText("Payment: ${bill.method}", left, y, bodyPaint)
                y += 16f

                if (customer != null) {
                    canvas.drawText("Customer: ${customer.name} (${customer.phone})", left, y, bodyPaint)
                    y += 16f
                }
                if (receiptFooter.isNotBlank()) {
                    y += 8f
                    canvas.drawText(receiptFooter, left, y, bodyPaint)
                }
            }
        }
    }
}
