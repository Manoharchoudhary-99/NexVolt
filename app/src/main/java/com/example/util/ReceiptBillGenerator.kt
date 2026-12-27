package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.domain.model.BookingRecord
import com.example.domain.model.ChargingSessionRecord
import com.example.domain.model.EvVehicle
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class NexVoltBillData(
    val invoiceNumber: String,
    val issuedAtText: String,
    val status: String,
    val customerName: String,
    val vehicleLabel: String,
    val stationName: String,
    val operatorName: String,
    val locality: String,
    val connectorType: String,
    val slotOrDurationLabel: String,
    val energyKwh: Double,
    val ratePerKwhInr: Double,
    val totalAmountInr: Double,
    val paymentRef: String,
    val billKind: String = "SLOT BOOKING",
) {
    val baseAmountInr: Double get() = totalAmountInr / 1.18
    val cgstInr: Double get() = (totalAmountInr - baseAmountInr) / 2.0
    val sgstInr: Double get() = (totalAmountInr - baseAmountInr) / 2.0
    val totalGstInr: Double get() = totalAmountInr - baseAmountInr
}

fun BookingRecord.toBillData(customerName: String, vehicle: EvVehicle?): NexVoltBillData {
    val dateFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
    val dateStr = createdAt?.toDate()?.let { dateFmt.format(it) } ?: dateFmt.format(Date())
    val cleanInv = invoiceNumber.replace("-DEMO-", "-INV-").ifBlank { "NV-INV-${id.takeLast(6).uppercase(Locale.US)}" }
    val cleanRef = upiRef.replace("DEMO-", "UPI-").ifBlank { "NEXVOLT-UPI" }
    val vLabel = vehicle?.let { "${it.name.substringBefore("(").trim()} (${it.vehicleTypeEnum().shortLabel})" } ?: "Registered EV"
    return NexVoltBillData(
        invoiceNumber = cleanInv,
        issuedAtText = dateStr,
        status = if (status == "CONFIRMED") "PAID & CONFIRMED" else status,
        customerName = customerName.ifBlank { "EV Driver" },
        vehicleLabel = vLabel,
        stationName = stationName,
        operatorName = operator.replace(" (Demo)", "").ifBlank { "NexVolt Network" },
        locality = locality.ifBlank { "Pune" },
        connectorType = connectorType,
        slotOrDurationLabel = slotLabel,
        energyKwh = estimatedKwh,
        ratePerKwhInr = pricePerKwh,
        totalAmountInr = totalCostInr,
        paymentRef = cleanRef,
        billKind = "SLOT BOOKING",
    )
}

fun ChargingSessionRecord.toBillData(customerName: String, vehicle: EvVehicle?): NexVoltBillData {
    val dateFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
    val dateStr = createdAt?.toDate()?.let { dateFmt.format(it) } ?: dateFmt.format(Date())
    val invCode = "NV-CHG-${id.takeLast(6).uppercase(Locale.US).ifBlank { (1000..9999).random().toString() }}"
    val mins = durationSeconds / 60
    val secs = durationSeconds % 60
    val rate = if (energyKwh > 0.05) estimatedCostInr / energyKwh else 18.0
    val vLabel = vehicleName.ifBlank { vehicle?.name ?: "EV" }
    return NexVoltBillData(
        invoiceNumber = invCode,
        issuedAtText = dateStr,
        status = "COMPLETED",
        customerName = customerName.ifBlank { "EV Driver" },
        vehicleLabel = vLabel,
        stationName = stationName,
        operatorName = "NexVolt Charging Network",
        locality = locality.ifBlank { "Pune" },
        connectorType = connectorType,
        slotOrDurationLabel = "${mins}m ${secs}s · $startSocPercent% → $endSocPercent%",
        energyKwh = energyKwh.coerceAtLeast(0.1),
        ratePerKwhInr = rate,
        totalAmountInr = estimatedCostInr,
        paymentRef = "NV-SES-${id.takeLast(8).uppercase(Locale.US)}",
        billKind = "CHARGING SESSION",
    )
}

/**
 * Generates clean, documented A4 PDF tax invoices using Android's native PdfDocument API
 * and handles WhatsApp receipt sharing, system sharing, PDF viewing, and Downloads saving.
 */
object ReceiptBillGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842

    fun generatePdfFile(context: Context, bill: NexVoltBillData): File {
        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        val safeName = bill.invoiceNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "$safeName.pdf")

        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = pdf.startPage(pageInfo)
        drawInvoice(page.canvas, bill)
        pdf.finishPage(page)

        FileOutputStream(file).use { out ->
            pdf.writeTo(out)
        }
        pdf.close()
        return file
    }

    private fun drawInvoice(canvas: Canvas, bill: NexVoltBillData) {
        val forestDeep = Color.parseColor("#0B2218")
        val electricGreen = Color.parseColor("#1FE074")
        val deepEmerald = Color.parseColor("#0E6E3E")
        val softGreen = Color.parseColor("#E8F8EF")
        val textPrimary = Color.parseColor("#132019")
        val textMuted = Color.parseColor("#5C6F65")
        val dividerColor = Color.parseColor("#D9E3DD")
        val surfaceTint = Color.parseColor("#F5F8F6")

        val bgPaint = Paint().apply { color = Color.WHITE }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), bgPaint)

        // Header banner
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = forestDeep }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 132f, headerPaint)

        // Green accent strip
        val accentPaint = Paint().apply { color = electricGreen }
        canvas.drawRect(0f, 132f, PAGE_WIDTH.toFloat(), 138f, accentPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = electricGreen
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("NEXVOLT", 40f, 62f, brandPaint)

        val brandSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B6CBBF")
            textSize = 11.5f
        }
        canvas.drawText("EV Charging & Route Network · Pune & PCMC", 40f, 84f, brandSubPaint)
        canvas.drawText("Tax Invoice / Official Charging Receipt", 40f, 104f, brandSubPaint)

        // Right side invoice meta inside header
        val rightTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(bill.invoiceNumber, PAGE_WIDTH - 40f, 58f, rightTitlePaint)

        val rightSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C7DBD0")
            textSize = 10.5f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(bill.issuedAtText, PAGE_WIDTH - 40f, 78f, rightSubPaint)

        // Status pill
        val pillRect = RectF(PAGE_WIDTH - 178f, 92f, PAGE_WIDTH - 40f, 114f)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = electricGreen }
        canvas.drawRoundRect(pillRect, 11f, 11f, pillPaint)
        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = forestDeep
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(bill.status, pillRect.centerX(), pillRect.centerY() + 3.5f, pillTextPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = deepEmerald
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 10.5f
        }
        val linePaint = Paint().apply {
            color = dividerColor
            strokeWidth = 1f
        }

        // Info cards row: Customer & Vehicle | Charging Station
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceTint }
        val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dividerColor
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val leftBox = RectF(40f, 164f, 288f, 266f)
        val rightBox = RectF(307f, 164f, PAGE_WIDTH - 40f, 266f)
        canvas.drawRoundRect(leftBox, 10f, 10f, cardFill)
        canvas.drawRoundRect(leftBox, 10f, 10f, cardStroke)
        canvas.drawRoundRect(rightBox, 10f, 10f, cardFill)
        canvas.drawRoundRect(rightBox, 10f, 10f, cardStroke)

        canvas.drawText("BILLED TO", 56f, 188f, labelPaint)
        canvas.drawText(bill.customerName.take(28), 56f, 210f, valuePaint)
        canvas.drawText("Vehicle: ${bill.vehicleLabel.take(30)}", 56f, 230f, bodyPaint)
        canvas.drawText("Type: ${bill.billKind}", 56f, 248f, bodyPaint)

        canvas.drawText("CHARGING LOCATION", 323f, 188f, labelPaint)
        canvas.drawText(bill.stationName.take(28), 323f, 210f, valuePaint)
        canvas.drawText(bill.operatorName.take(32), 323f, 230f, bodyPaint)
        canvas.drawText("${bill.locality} · ${bill.connectorType}", 323f, 248f, bodyPaint)

        // Session / Slot Details Bar
        val detailBar = RectF(40f, 282f, PAGE_WIDTH - 40f, 322f)
        canvas.drawRoundRect(detailBar, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = softGreen })
        canvas.drawText("SLOT / SESSION", 56f, 306f, labelPaint)
        canvas.drawText(
            bill.slotOrDurationLabel,
            160f,
            306f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = forestDeep
                textSize = 11.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            },
        )
        canvas.drawText(
            "Plug: ${bill.connectorType}",
            PAGE_WIDTH - 56f,
            306f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = deepEmerald
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            },
        )

        // Itemized Billing Table
        var y = 362f
        val tableHeader = RectF(40f, y - 20f, PAGE_WIDTH - 40f, y + 12f)
        canvas.drawRoundRect(tableHeader, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = forestDeep })
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val thRight = Paint(thPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("DESCRIPTION", 56f, y, thPaint)
        canvas.drawText("QTY / RATE", 340f, y, thPaint)
        canvas.drawText("AMOUNT (INR)", PAGE_WIDTH - 56f, y, thRight)

        y += 38f
        val itemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val itemRight = Paint(itemPaint).apply { textAlign = Paint.Align.RIGHT }

        // Row 1: EV Energy
        canvas.drawText("EV Charging Energy (HSN/SAC: 998719)", 56f, y, itemPaint)
        canvas.drawText("%.2f kWh @ ₹%.2f".format(Locale.US, bill.energyKwh, bill.ratePerKwhInr / 1.18), 340f, y, bodyPaint)
        canvas.drawText("₹%.2f".format(Locale.US, bill.baseAmountInr), PAGE_WIDTH - 56f, y, itemRight)
        y += 14f
        canvas.drawText("Delivered via ${bill.connectorType} connector", 56f, y, bodyPaint)
        y += 16f
        canvas.drawLine(40f, y, PAGE_WIDTH - 40f, y, linePaint)

        // Row 2: Convenience fee
        y += 26f
        canvas.drawText("Platform & Booking Fee", 56f, y, itemPaint)
        canvas.drawText("1 unit", 340f, y, bodyPaint)
        canvas.drawText("₹0.00", PAGE_WIDTH - 56f, y, itemRight)
        y += 16f
        canvas.drawLine(40f, y, PAGE_WIDTH - 40f, y, linePaint)

        // Tax breakdown section aligned right
        y += 34f
        val sumLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textMuted; textSize = 11f }
        val sumValue = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        fun summaryRow(label: String, amount: String) {
            canvas.drawText(label, 315f, y, sumLabel)
            canvas.drawText(amount, PAGE_WIDTH - 56f, y, sumValue)
            y += 22f
        }

        summaryRow("Taxable Subtotal", "₹%.2f".format(Locale.US, bill.baseAmountInr))
        summaryRow("CGST (9%)", "₹%.2f".format(Locale.US, bill.cgstInr))
        summaryRow("SGST (9%)", "₹%.2f".format(Locale.US, bill.sgstInr))

        // Grand Total highlight box
        y += 4f
        val totalBox = RectF(300f, y - 6f, PAGE_WIDTH - 40f, y + 36f)
        canvas.drawRoundRect(totalBox, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = forestDeep })
        canvas.drawText(
            "GRAND TOTAL",
            318f,
            y + 20f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            },
        )
        canvas.drawText(
            "₹%.2f".format(Locale.US, bill.totalAmountInr),
            PAGE_WIDTH - 56f,
            y + 21f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = electricGreen
                textSize = 16f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            },
        )

        // Payment reference box
        y += 76f
        val payBox = RectF(40f, y, PAGE_WIDTH - 40f, y + 66f)
        canvas.drawRoundRect(payBox, 10f, 10f, cardFill)
        canvas.drawRoundRect(payBox, 10f, 10f, cardStroke)
        canvas.drawText("PAYMENT DETAILS", 56f, y + 22f, labelPaint)
        canvas.drawText("Reference ID: ${bill.paymentRef}", 56f, y + 42f, valuePaint)
        canvas.drawText(
            "Method: UPI · Inclusive of 18% GST",
            PAGE_WIDTH - 56f,
            y + 42f,
            Paint(bodyPaint).apply { textAlign = Paint.Align.RIGHT },
        )

        // Footer
        val footerY = PAGE_HEIGHT - 74f
        canvas.drawLine(40f, footerY, PAGE_WIDTH - 40f, footerY, linePaint)
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 9.5f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "Thank you for driving electric with NexVolt · Pune & PCMC Smart EV Network",
            PAGE_WIDTH / 2f,
            footerY + 22f,
            footerPaint,
        )
        canvas.drawText(
            "This is a computer-generated billing statement and requires no physical signature.",
            PAGE_WIDTH / 2f,
            footerY + 38f,
            footerPaint,
        )
    }

    fun formatShareText(bill: NexVoltBillData): String = buildString {
        appendLine("*NexVolt EV Charging Bill*")
        appendLine("Invoice: ${bill.invoiceNumber}")
        appendLine("Date: ${bill.issuedAtText}")
        appendLine("Status: ${bill.status}")
        appendLine()
        appendLine("Customer: ${bill.customerName}")
        appendLine("Vehicle: ${bill.vehicleLabel}")
        appendLine("Station: ${bill.stationName}")
        appendLine("Area: ${bill.locality} (${bill.connectorType})")
        appendLine("Slot/Session: ${bill.slotOrDurationLabel}")
        appendLine()
        appendLine("Energy: ${"%.2f".format(Locale.US, bill.energyKwh)} kWh")
        appendLine("Subtotal: ₹${"%.2f".format(Locale.US, bill.baseAmountInr)}")
        appendLine("GST (18%): ₹${"%.2f".format(Locale.US, bill.totalGstInr)}")
        appendLine("*Total: ₹${"%.2f".format(Locale.US, bill.totalAmountInr)}*")
        appendLine("Ref: ${bill.paymentRef}")
    }

    private fun getPdfUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun shareOnWhatsApp(context: Context, bill: NexVoltBillData) {
        try {
            val file = generatePdfFile(context, bill)
            val uri = getPdfUri(context, file)
            val message = formatShareText(bill)

            val pm = context.packageManager
            val baseIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, message)
                putExtra(Intent.EXTRA_SUBJECT, "NexVolt Bill ${bill.invoiceNumber}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val whatsappPkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pkg ->
                runCatching {
                    pm.getPackageInfo(pkg, 0)
                    true
                }.getOrDefault(false)
            }

            if (whatsappPkg != null) {
                baseIntent.setPackage(whatsappPkg)
                context.startActivity(baseIntent)
            } else {
                val chooser = Intent.createChooser(baseIntent, "Share receipt & PDF bill")
                context.startActivity(chooser)
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Could not share receipt: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun viewOrDownloadPdf(context: Context, bill: NexVoltBillData) {
        try {
            val file = generatePdfFile(context, bill)
            // Always save a copy to Downloads on Android 10+ so the user has a permanent documented bill
            val savedToDownloads = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveToMediaStoreDownloads(context, file, "${file.nameWithoutExtension}.pdf")
            } else {
                false
            }

            val uri = getPdfUri(context, file)
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NO_HISTORY)
            }
            if (viewIntent.resolveActivity(context.packageManager) != null) {
                if (savedToDownloads) {
                    Toast.makeText(context, "Bill saved to Downloads", Toast.LENGTH_SHORT).show()
                }
                context.startActivity(viewIntent)
            } else if (savedToDownloads) {
                Toast.makeText(context, "PDF bill saved to Downloads/NexVolt", Toast.LENGTH_LONG).show()
            } else {
                shareOnWhatsApp(context, bill)
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Could not open PDF bill: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveToMediaStoreDownloads(context: Context, sourceFile: File, displayName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/NexVolt")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val targetUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(targetUri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(targetUri, values, null, null)
            true
        } catch (_: Exception) {
            false
        }
    }
}
