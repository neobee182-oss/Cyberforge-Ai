package com.example.security

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.FindingSeverity
import com.example.data.LiveScanResult
import com.example.data.ScanRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595 // A4 width in points (72 dpi)
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2)

    suspend fun generateForLiveScan(context: Context, scan: LiveScanResult): Uri = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas
        var y = drawHeaderBanner(canvas, "CYBERFORGE AI — SECURITY AUDIT REPORT", scan.hostname, scan.scannedAtUtc)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(12, 22, 42)
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(40, 52, 72)
            textSize = 10.5f
        }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 45, 70)
            textSize = 9.5f
            typeface = Typeface.MONOSPACE
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 9.5f
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > PAGE_HEIGHT - 48f) {
                drawFooter(canvas, pageNum)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = 44f
            }
        }

        // Executive Metrics Box
        y += 12f
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(241, 245, 249)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 76f, 8f, 8f, boxPaint)
        val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when {
                scan.riskScore >= 80 -> Color.rgb(0, 150, 80)
                scan.riskScore >= 60 -> Color.rgb(217, 119, 6)
                else -> Color.rgb(220, 38, 38)
            }
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("${scan.riskScore}/100", MARGIN + 16f, y + 38f, scorePaint)
        canvas.drawText(scan.riskLevel.label.uppercase(), MARGIN + 16f, y + 58f, mutedPaint)

        canvas.drawText("Target: ${scan.targetUrl.take(58)}", MARGIN + 145f, y + 24f, bodyPaint)
        canvas.drawText("TLS: ${scan.tls.grade} (${scan.tls.tlsVersion})  |  HTTP ${scan.httpStatusCode} (${scan.responseTimeMs}ms)", MARGIN + 145f, y + 42f, bodyPaint)
        canvas.drawText("Headers: ${scan.headerScore}/100  |  DNS Posture: ${scan.dns.score}/100", MARGIN + 145f, y + 60f, bodyPaint)
        y += 96f

        // Summary
        canvas.drawText("Executive Summary", MARGIN, y, titlePaint)
        y += 16f
        y = drawWrappedText(canvas, scan.summary, MARGIN, y, CONTENT_WIDTH, bodyPaint, 14f)
        y += 14f

        // TLS Section
        ensureSpace(95f)
        canvas.drawText("1. HTTPS & TLS Certificate Analysis", MARGIN, y, titlePaint)
        y += 16f
        val tlsLines = listOf(
            "Protocol: ${scan.tls.tlsVersion}   Cipher: ${scan.tls.cipherSuite}",
            "Subject: ${scan.tls.subject}   Issuer: ${scan.tls.issuer}",
            "Validity: ${scan.tls.validFrom} to ${scan.tls.validUntil} (${scan.tls.daysUntilExpiry} days remaining)",
            "HTTP->HTTPS Redirect: ${if (scan.tls.redirectsHttpToHttps) "Enforced" else "Not Enforced"}   Chain Length: ${scan.tls.chainLength}"
        )
        for (line in tlsLines) {
            y = drawWrappedText(canvas, line, MARGIN + 6f, y, CONTENT_WIDTH - 6f, monoPaint, 13f)
        }
        y += 12f

        // Headers Section
        ensureSpace(70f)
        canvas.drawText("2. HTTP Security Headers Assessment", MARGIN, y, titlePaint)
        y += 16f
        for (hc in scan.headers) {
            ensureSpace(34f)
            val status = if (hc.present && hc.severity == FindingSeverity.PASS) "[PASS]" else if (hc.present) "[WARN]" else "[FAIL]"
            val statusColor = when (hc.severity) {
                FindingSeverity.PASS -> Color.rgb(0, 145, 75)
                FindingSeverity.CRITICAL, FindingSeverity.HIGH -> Color.rgb(210, 35, 50)
                else -> Color.rgb(195, 115, 0)
            }
            val labelPaint = Paint(monoPaint).apply {
                color = statusColor
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            canvas.drawText("$status ${hc.headerName}", MARGIN + 6f, y, labelPaint)
            y += 13f
            y = drawWrappedText(canvas, hc.assessment, MARGIN + 16f, y, CONTENT_WIDTH - 16f, bodyPaint, 13f)
            y += 4f
        }
        y += 10f

        // DNS Section
        ensureSpace(80f)
        canvas.drawText("3. DNS Records & Email Security Posture", MARGIN, y, titlePaint)
        y += 16f
        val dnsLines = listOf(
            "A Records: ${scan.dns.aRecords.ifEmpty { listOf("None") }.joinToString(", ")}",
            "AAAA (IPv6): ${scan.dns.aaaaRecords.ifEmpty { listOf("None") }.joinToString(", ")}",
            "MX Records: ${scan.dns.mxRecords.ifEmpty { listOf("None") }.take(3).joinToString(", ")}",
            "SPF: ${scan.dns.spfRecord ?: "Missing"}",
            "DMARC: ${scan.dns.dmarcRecord ?: "Missing"}",
            "CAA: ${scan.dns.caaRecords.ifEmpty { listOf("None") }.joinToString(", ")}"
        )
        for (line in dnsLines) {
            ensureSpace(24f)
            y = drawWrappedText(canvas, line, MARGIN + 6f, y, CONTENT_WIDTH - 6f, monoPaint, 13f)
        }
        y += 12f

        // Findings & Remediation Section
        ensureSpace(60f)
        canvas.drawText("4. Detailed Findings & Remediation", MARGIN, y, titlePaint)
        y += 16f
        for (finding in scan.findings) {
            ensureSpace(58f)
            val sevPaint = Paint(bodyPaint).apply {
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                color = when (finding.severity) {
                    FindingSeverity.CRITICAL, FindingSeverity.HIGH -> Color.rgb(210, 35, 50)
                    FindingSeverity.MEDIUM, FindingSeverity.LOW -> Color.rgb(190, 110, 0)
                    FindingSeverity.PASS -> Color.rgb(0, 145, 75)
                }
            }
            canvas.drawText("[${finding.severity.label.uppercase()}] ${finding.title}", MARGIN + 6f, y, sevPaint)
            y += 13f
            y = drawWrappedText(canvas, "Detail: ${finding.explanation}", MARGIN + 14f, y, CONTENT_WIDTH - 14f, bodyPaint, 12.5f)
            y = drawWrappedText(canvas, "Fix: ${finding.remediation}", MARGIN + 14f, y, CONTENT_WIDTH - 14f, mutedPaint, 12.5f)
            y += 6f
        }

        drawFooter(canvas, pageNum)
        doc.finishPage(page)

        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeHost = scan.hostname.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(reportsDir, "cyberforge_${safeHost}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { fos -> doc.writeTo(fos) }
        doc.close()

        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun generateForSavedRecord(context: Context, record: ScanRecord): Uri = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val canvas = page.canvas
        val formattedDate = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }.format(java.util.Date(record.createdAtMillis))
        var y = drawHeaderBanner(
            canvas,
            "CYBERFORGE AI — ARCHIVED AUDIT REPORT",
            record.hostname,
            formattedDate
        )

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(12, 22, 42)
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(40, 52, 72)
            textSize = 11f
        }

        y += 14f
        canvas.drawText("Target URL: ${record.targetUrl}", MARGIN, y, bodyPaint)
        y += 18f
        canvas.drawText("Overall Risk Score: ${record.riskScore}/100 (${record.parsedRiskLevel.label})", MARGIN, y, titlePaint)
        y += 20f
        canvas.drawText("TLS Grade: ${record.tlsGrade} (${record.tlsProtocol})   |   Headers: ${record.headerScore}/100   |   DNS: ${record.dnsScore}/100", MARGIN, y, bodyPaint)
        y += 24f
        canvas.drawText("Executive Summary", MARGIN, y, titlePaint)
        y += 16f
        y = drawWrappedText(canvas, record.summary, MARGIN, y, CONTENT_WIDTH, bodyPaint, 15f)
        y += 18f
        canvas.drawText("Key Highlights", MARGIN, y, titlePaint)
        y += 16f
        for (item in record.highlights) {
            y = drawWrappedText(canvas, "• $item", MARGIN + 8f, y, CONTENT_WIDTH - 8f, bodyPaint, 15f)
        }

        drawFooter(canvas, 1)
        doc.finishPage(page)

        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeHost = record.hostname.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(reportsDir, "cyberforge_archive_${safeHost}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { fos -> doc.writeTo(fos) }
        doc.close()

        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun sharePdf(context: Context, uri: Uri, hostname: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "CyberForge AI Security Report — $hostname")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export Security Report PDF"))
    }

    private fun drawHeaderBanner(canvas: Canvas, title: String, host: String, dateText: String): Float {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(7, 11, 20)
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 96f, bgPaint)

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 229, 255)
            textSize = 10f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(160, 180, 210)
            textSize = 10f
        }

        canvas.drawText(title, MARGIN, 32f, accentPaint)
        canvas.drawText("Target: $host", MARGIN, 58f, titlePaint)
        canvas.drawText("Generated: $dateText", MARGIN, 78f, subPaint)
        return 104f
    }

    private fun drawFooter(canvas: Canvas, pageNumber: Int) {
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(120, 130, 150)
            textSize = 9f
        }
        canvas.drawText("Generated by CyberForge AI • Passive Public Security Audit", MARGIN, PAGE_HEIGHT - 22f, footerPaint)
        canvas.drawText("Page $pageNumber", PAGE_WIDTH - MARGIN - 36f, PAGE_HEIGHT - 22f, footerPaint)
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        paint: Paint,
        lineHeight: Float
    ): Float {
        var y = startY
        val words = text.split(Regex("\\s+"))
        val line = StringBuilder()
        for (word in words) {
            val candidate = if (line.isEmpty()) word else "${line} $word"
            if (paint.measureText(candidate) <= maxWidth) {
                line.clear()
                line.append(candidate)
            } else {
                if (line.isNotEmpty()) {
                    canvas.drawText(line.toString(), x, y, paint)
                    y += lineHeight
                }
                line.clear()
                line.append(word)
            }
        }
        if (line.isNotEmpty()) {
            canvas.drawText(line.toString(), x, y, paint)
            y += lineHeight
        }
        return y
    }
}
