package com.example.spindletrack_android.ui.orders

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.api.OrderInvoice
import com.example.spindletrack_android.data.orders.InvoiceActionException
import com.example.spindletrack_android.data.orders.InvoicePdfContent
import com.example.spindletrack_android.data.orders.InvoicePdfRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

object InvoicePdfActions {
    suspend fun savePdf(
        contentResolver: ContentResolver,
        uri: Uri,
        invoice: OrderInvoice
    ) {
        withContext(Dispatchers.IO) {
            val content = InvoicePdfRules.buildContent(invoice)
            val pdf = InvoicePdfRenderer.render(content)
            val stream = contentResolver.openOutputStream(uri)
                ?: throw IOException("Unable to open the selected document.")
            stream.use {
                it.write(pdf)
                it.flush()
            }
        }
    }

    suspend fun sharePdf(
        context: Context,
        invoice: OrderInvoice,
        subject: String,
        unavailableMessage: String
    ) {
        val content = InvoicePdfRules.buildContent(invoice)
        val file = withContext(Dispatchers.IO) {
            val pdf = InvoicePdfRenderer.render(content)
            val directory = File(context.cacheDir, "invoices").apply { mkdirs() }
            File(directory, content.fileName).apply { writeBytes(pdf) }
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(
            sendIntent,
            context.getString(R.string.share_invoice)
        ).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(chooser)
        } catch (error: ActivityNotFoundException) {
            throw InvoiceActionException(unavailableMessage)
        }
    }

    fun printPdf(
        context: Context,
        invoice: OrderInvoice,
        unavailableMessage: String,
        failedMessage: String
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: throw InvoiceActionException(unavailableMessage)
        val content = InvoicePdfRules.buildContent(invoice)
        val adapter = InvoicePrintAdapter(
            content = content,
            documentName = content.fileName,
            failedMessage = failedMessage
        )
        try {
            printManager.print(
                content.fileName,
                adapter,
                PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                    .build()
            )
        } catch (error: Exception) {
            throw InvoiceActionException(failedMessage)
        }
    }
}

private class InvoicePrintAdapter(
    private val content: InvoicePdfContent,
    private val documentName: String,
    private val failedMessage: String
) : PrintDocumentAdapter() {
    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder(documentName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor?,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback
    ) {
        if (destination == null || cancellationSignal?.isCanceled == true) {
            callback.onWriteCancelled()
            return
        }
        try {
            val pdf = InvoicePdfRenderer.render(content)
            FileOutputStream(destination.fileDescriptor).use { it.write(pdf) }
            if (cancellationSignal?.isCanceled == true) {
                callback.onWriteCancelled()
            } else {
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            }
        } catch (error: Exception) {
            callback.onWriteFailed(failedMessage)
        }
    }
}

object InvoicePdfRenderer {
    const val PAGE_WIDTH = 595
    const val PAGE_HEIGHT = 842
    private const val LEFT = 40f
    private const val RIGHT = 555f
    private const val TOP = PAGE_HEIGHT - 50f
    private const val BOTTOM = 50f

    private val regularTypeface: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    private val boldTypeface: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

    fun render(content: InvoicePdfContent): ByteArray {
        val document = PdfDocument()
        val output = ByteArrayOutputStream()
        try {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                typeface = regularTypeface
            }
            val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                strokeWidth = 0.6f
            }
            var pageNumber = 0
            var page: PdfDocument.Page? = null
            var canvas: Canvas? = null

            fun startPage() {
                pageNumber += 1
                val newPage = document.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                )
                page = newPage
                canvas = newPage.canvas
            }

            fun finishPage() {
                page?.let { document.finishPage(it) }
                page = null
                canvas = null
            }

            var y = TOP

            fun ensure(needed: Float) {
                if (y - needed < BOTTOM) {
                    finishPage()
                    startPage()
                    y = TOP
                }
            }

            fun drawText(
                x: Float,
                baseline: Float,
                size: Float,
                bold: Boolean,
                value: String,
                alignRight: Boolean = false
            ) {
                val target = canvas ?: return
                if (value.isEmpty()) return
                textPaint.textSize = size
                textPaint.typeface = if (bold) boldTypeface else regularTypeface
                textPaint.textAlign = if (alignRight) Paint.Align.RIGHT else Paint.Align.LEFT
                target.drawText(value, x, PAGE_HEIGHT - baseline, textPaint)
            }

            fun drawRule(ruleY: Float) {
                val target = canvas ?: return
                target.drawLine(LEFT, PAGE_HEIGHT - ruleY, RIGHT, PAGE_HEIGHT - ruleY, rulePaint)
            }

            startPage()

            drawText(LEFT, y, 16f, true, content.shopName)
            drawText(RIGHT, y, 12f, true, "INVOICE", alignRight = true)
            y -= 22f
            drawText(LEFT, y, 11f, true, content.orderCode)
            y -= 15f
            content.shopContactNumber?.let { contact ->
                drawText(LEFT, y, 9.5f, false, contact)
                y -= 13f
            }
            drawText(LEFT, y, 9.5f, false, "Created ${content.created}")
            y -= 10f
            drawRule(y)
            y -= 18f
            drawText(LEFT, y, 8f, true, "BILLED TO")
            y -= 13f
            drawText(LEFT, y, 10.5f, true, content.customerName)
            y -= 22f

            drawText(LEFT, y, 8f, true, "DESCRIPTION")
            drawText(330f, y, 8f, true, "QTY", alignRight = true)
            drawText(430f, y, 8f, true, "UNIT PRICE", alignRight = true)
            drawText(RIGHT, y, 8f, true, "AMOUNT", alignRight = true)
            y -= 8f
            drawRule(y)
            y -= 14f

            fun drawRow(
                description: List<String>,
                qty: String,
                unitPrice: String,
                amount: String
            ) {
                val wrapped = description.flatMap { InvoicePdfRules.wrap(it, InvoicePdfRules.WRAP_WIDTH) }
                ensure(wrapped.size * 12f + 12f)
                wrapped.forEachIndexed { index, line ->
                    drawText(
                        LEFT,
                        y - index * 12f,
                        if (index == 0) 9.5f else 8.5f,
                        index == 0,
                        line
                    )
                }
                drawText(330f, y - 2f, 9f, false, qty, alignRight = true)
                drawText(430f, y - 2f, 9f, false, unitPrice, alignRight = true)
                drawText(RIGHT, y - 2f, 9f, true, amount, alignRight = true)
                y -= wrapped.size * 12f + 7f
                drawRule(y)
                y -= 11f
            }

            content.lines.forEach { line ->
                drawRow(line.description, line.qty, line.unitPrice, line.amount)
            }

            ensure(90f)
            y -= 4f

            fun totalRow(label: String, value: String, bold: Boolean = false) {
                val size = if (bold) 11f else 9.5f
                drawText(455f, y, size, bold, label)
                drawText(RIGHT, y, size, bold, value, alignRight = true)
                y -= if (bold) 17f else 14f
            }

            totalRow("Service", content.serviceSubtotal)
            totalRow("Add-ons", content.addOnsSubtotal)
            drawRule(y + 7f)
            totalRow("Total", content.total, bold = true)

            ensure(96f)
            y -= 6f
            drawRule(y)
            y -= 16f
            drawText(LEFT, y, 9f, false, "Payment method: ${content.paymentMethod}")
            y -= 13f
            drawText(LEFT, y, 9f, false, "Payment status: ${content.paymentStatus}")
            y -= 13f
            drawText(LEFT, y, 9f, false, "Time paid: ${content.timePaid}")

            finishPage()
            document.writeTo(output)
        } finally {
            document.close()
        }
        return output.toByteArray()
    }
}
