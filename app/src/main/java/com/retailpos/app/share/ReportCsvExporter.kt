package com.retailpos.app.share

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.retailpos.app.domain.RetailMoney
import com.retailpos.app.ui.DemoBill
import com.retailpos.app.ui.DemoCustomer
import com.retailpos.app.ui.DemoProduct
import java.io.File
import java.util.Locale

enum class ReportCsvKind(val label: String, val defaultFileName: String) {
    SALES("Sales Register", "kiranatap_sales_register.csv"),
    STOCK("Stock Valuation", "kiranatap_stock_valuation.csv"),
    UDHAAR("Udhaar Ledger", "kiranatap_udhaar_ledger.csv"),
}

object ReportCsvExporter {
    fun escapeCsv(raw: String): String {
        val firstNonWs = raw.trimStart().firstOrNull()
        val safe = if (firstNonWs != null && firstNonWs in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$raw"
        } else {
            raw
        }
        val needsQuotes = safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (!needsQuotes) safe else "\"" + safe.replace("\"", "\"\"") + "\""
    }

    private fun paiseToRupeesDecimal(paise: Long): String =
        String.format(Locale.US, "%.2f", paise / 100.0)

    fun salesRegisterCsv(
        bills: List<DemoBill>,
        customerLookup: (String) -> DemoCustomer?,
    ): String = buildString {
        appendLine("Bill Number,Date,Time,Payment Method,Customer,Item Count,Discount (INR),Total (INR),Known Profit (INR)")
        bills.forEach { bill ->
            val customerName = bill.customerId?.let(customerLookup)?.name.orEmpty()
            appendLine(
                listOf(
                    escapeCsv(bill.number),
                    escapeCsv(bill.dateLabel),
                    escapeCsv(bill.timeLabel),
                    escapeCsv(bill.method),
                    escapeCsv(customerName),
                    String.format(Locale.US, "%.2f", bill.itemCount),
                    paiseToRupeesDecimal(bill.discountPaise),
                    paiseToRupeesDecimal(bill.totalPaise),
                    paiseToRupeesDecimal(bill.profitPaise),
                ).joinToString(",")
            )
        }
    }.trimEnd()

    fun stockValuationCsv(products: List<DemoProduct>): String = buildString {
        appendLine("Product Name,Brand,Barcode,Category,Unit,Stock,Unit Cost (INR),Selling Price (INR),Stock Cost Value (INR),Low Stock At")
        products.filter { !it.archived }.forEach { p ->
            val stockValuePaise = RetailMoney.lineTotalPaise(p.unitCostPaise, p.stock.coerceAtLeast(0.0))
            appendLine(
                listOf(
                    escapeCsv(p.name),
                    escapeCsv(p.brand),
                    escapeCsv(p.barcode),
                    escapeCsv(p.category),
                    escapeCsv(p.unit),
                    String.format(Locale.US, "%.2f", p.stock),
                    paiseToRupeesDecimal(p.unitCostPaise),
                    paiseToRupeesDecimal(p.sellingPricePaise),
                    paiseToRupeesDecimal(stockValuePaise),
                    String.format(Locale.US, "%.2f", p.lowStockAt),
                ).joinToString(",")
            )
        }
    }.trimEnd()

    fun udhaarLedgerCsv(customers: List<DemoCustomer>): String = buildString {
        appendLine("Customer Name,Phone,Outstanding Balance (INR),Last Activity")
        customers.forEach { c ->
            appendLine(
                listOf(
                    escapeCsv(c.name),
                    escapeCsv(c.phone),
                    paiseToRupeesDecimal(c.balancePaise),
                    escapeCsv(c.lastActivity),
                ).joinToString(",")
            )
        }
    }.trimEnd()

    fun shareCsvText(
        context: Context,
        title: String,
        csv: String,
        fileName: String = "kiranatap_export.csv",
    ): Boolean {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val csvFile = File(exportDir, fileName)
        return runCatching {
            csvFile.writeText(csv, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", csvFile)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, title).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
