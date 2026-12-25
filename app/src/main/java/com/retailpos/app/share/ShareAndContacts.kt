package com.retailpos.app.share

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.retailpos.app.domain.RetailMoney
import com.retailpos.app.ui.DemoBill
import com.retailpos.app.ui.DemoCustomer
import com.retailpos.app.ui.DemoProduct
import com.retailpos.app.ui.moneyPaise
import com.retailpos.app.ui.quantityLabel
import kotlin.math.ceil
import kotlin.math.round

object BillShareFormatter {
    fun normalizeIndianPhone(raw: String): String? {
        val digits = raw.filter(Char::isDigit)
        val tenDigits = when {
            digits.length == 10 -> digits
            digits.length == 11 && digits.startsWith("0") -> digits.drop(1)
            digits.length == 12 && digits.startsWith("91") -> digits.drop(2)
            else -> return null
        }
        return if (tenDigits.firstOrNull() in '6'..'9') tenDigits else null
    }

    fun formatDigitalBill(
        shopName: String,
        shopPhone: String,
        receiptHeader: String,
        receiptFooter: String,
        bill: DemoBill,
        customer: DemoCustomer?,
    ): String {
        return buildString {
            appendLine("*$shopName*")
            if (shopPhone.isNotBlank()) appendLine("Phone: $shopPhone")
            if (receiptHeader.isNotBlank()) appendLine(receiptHeader)
            appendLine("Receipt: ${bill.number} · ${bill.dateLabel} ${bill.timeLabel}")
            appendLine("--------------------")
            bill.lines.forEach { line ->
                val lineTotal = RetailMoney.lineTotalPaise(line.unitPricePaise, line.quantity)
                appendLine("${line.name} (${quantityLabel(line.quantity)} ${line.unit} × ${moneyPaise(line.unitPricePaise)}) = ${moneyPaise(lineTotal)}")
            }
            appendLine("--------------------")
            if (bill.discountPaise > 0L) {
                appendLine("Discount: -${moneyPaise(bill.discountPaise)}")
            }
            appendLine("*Total: ${moneyPaise(bill.totalPaise)}*")
            appendLine("Payment: ${bill.method}")
            if (customer != null) {
                appendLine("Customer: ${customer.name} (${customer.phone})")
            }
            if (receiptFooter.isNotBlank()) {
                appendLine()
                append(receiptFooter)
            }
        }.trim()
    }

    fun formatUdhaarReminder(
        shopName: String,
        customer: DemoCustomer,
        shopUpiVpa: String = "",
        overdueDays: Int = 0,
        amountPaise: Long = customer.balancePaise,
    ): String {
        val overdueText = if (overdueDays >= 7) " (overdue $overdueDays days)" else ""
        return buildString {
            append("Hi ${customer.name}, gentle reminder from $shopName: your pending Udhaar balance is ${moneyPaise(amountPaise)}$overdueText. Please let us know when you can settle it. Thank you!")
            if (UpiPaymentHelper.isValidVpa(shopUpiVpa) && amountPaise > 0L) {
                val cleanVpa = shopUpiVpa.trim()
                val upiUri = UpiPaymentHelper.buildUpiPayUri(
                    vpa = cleanVpa,
                    payeeName = shopName,
                    amountPaise = amountPaise,
                    transactionNote = "Udhaar Settlement",
                )
                appendLine()
                appendLine("Pay via UPI ID: $cleanVpa")
                append("UPI Pay Link: $upiUri")
            }
        }
    }

    fun formatUdhaarCollectionReceipt(
        shopName: String,
        customerName: String,
        paidPaise: Long,
        paymentMethod: String,
        remainingBalancePaise: Long,
    ): String {
        return "Thank you $customerName! Received ${moneyPaise(paidPaise)} via $paymentMethod at $shopName. Remaining Udhaar balance: ${moneyPaise(remainingBalancePaise)}."
    }

    fun formatDistributorReorderList(
        shopName: String,
        shopPhone: String,
        lowStockProducts: List<DemoProduct>,
    ): String {
        val sorted = lowStockProducts.sortedWith(
            compareBy<DemoProduct>(
                { if (it.stock <= 0.0) 0 else 1 },
                { it.stock },
                { it.name.lowercase() },
            )
        )
        return buildString {
            appendLine("*Order Request — $shopName*")
            if (shopPhone.isNotBlank()) {
                appendLine("Phone: ${shopPhone.trim()}")
            }
            appendLine()
            sorted.forEachIndexed { index, product ->
                val target = (product.lowStockAt * 2.0).coerceAtLeast(if (product.unit == "pc") 5.0 else 1.0)
                val rawNeed = (target - product.stock).coerceAtLeast(if (product.unit == "pc") 1.0 else 0.5)
                val suggestedQty = if (product.unit == "pc") {
                    ceil(rawNeed)
                } else {
                    (round(rawNeed * 2.0) / 2.0).coerceAtLeast(0.5)
                }
                val variantSuffix = if (product.variant.isNotBlank()) " (${product.variant.trim()})" else ""
                val stockText = quantityLabel(product.stock.coerceAtLeast(0.0))
                appendLine("${index + 1}. ${product.name}$variantSuffix — Order ${quantityLabel(suggestedQty)} ${product.unit} (Stock: $stockText ${product.unit})")
            }
            appendLine()
            append("Please confirm availability and rates. Thank you!")
        }.trim()
    }
}

object WhatsAppShareHelper {
    /**
     * Launches WhatsApp directly when installed (targeting [phoneTenDigits] if valid),
     * or falls back to the Android system share sheet so sharing never fails on devices
     * without WhatsApp installed.
     */
    fun shareText(
        context: Context,
        text: String,
        phoneTenDigits: String? = null,
    ): Boolean {
        val validPhone = phoneTenDigits?.let(BillShareFormatter::normalizeIndianPhone)
        val pm = context.packageManager
        val whatsAppPkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }

        if (whatsAppPkg != null && validPhone != null) {
            val waUri = Uri.parse("https://wa.me/91$validPhone?text=${Uri.encode(text)}")
            val waIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
                setPackage(whatsAppPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, waIntent)) return true
        }

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            if (whatsAppPkg != null) setPackage(whatsAppPkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (whatsAppPkg != null && tryStartActivity(context, sendIntent)) return true

        val chooserIntent = Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            },
            "Share via",
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return tryStartActivity(context, chooserIntent)
    }

    private fun tryStartActivity(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}

@Composable
fun PickContactButton(
    label: String,
    modifier: Modifier = Modifier,
    onPicked: (name: String, phoneTenDigits: String) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != android.app.Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val dataUri = result.data?.data ?: return@rememberLauncherForActivityResult
        try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            )
            context.contentResolver.query(dataUri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    val rawNumber = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                    val normalized = BillShareFormatter.normalizeIndianPhone(rawNumber)
                    if (normalized == null) {
                        onError("Selected contact does not have a valid 10-digit Indian mobile number.")
                    } else {
                        onPicked(name.ifBlank { "Customer" }, normalized)
                    }
                } else {
                    onError("Could not read the selected contact.")
                }
            } ?: onError("Could not open the selected contact.")
        } catch (_: SecurityException) {
            onError("Contacts permission was not granted for the selected item. Enter the mobile number manually.")
        }
    }

    OutlinedButton(
        onClick = {
            val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            try {
                launcher.launch(intent)
            } catch (_: ActivityNotFoundException) {
                onError("No contacts app is available on this device. Enter the mobile number manually.")
            }
        },
        modifier = modifier,
    ) {
        Icon(Icons.Rounded.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}
