package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DnsAnalysis
import com.example.data.FindingSeverity
import com.example.data.HeaderCheck
import com.example.data.LiveScanResult
import com.example.data.PlanTier
import com.example.data.SecurityFinding
import com.example.data.TlsAnalysis
import com.example.security.PdfReportGenerator
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.CyberCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberEmerald
import com.example.ui.theme.CyberNavyContainer
import com.example.ui.theme.CyberNavyElevated
import com.example.ui.theme.CyberNavySurface
import com.example.ui.theme.CyberObsidian
import com.example.ui.theme.CyberOutline
import com.example.ui.theme.CyberTextMuted
import com.example.ui.theme.CyberTextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    scannerState: ScannerUiState,
    remediationState: RemediationUiState,
    activePlan: PlanTier,
    dailyUsed: Int,
    remainingInMinute: Int,
    onRunScan: (String) -> Unit,
    onRequestRemediation: (String, SecurityFinding) -> Unit,
    onDismissRemediation: () -> Unit,
    onOpenAiWithContext: (String) -> Unit
) {
    var urlInput by rememberSaveable { mutableStateOf("https://cloudflare.com") }
    var isExportingPdf by remember { mutableStateOf(false) }
    var pdfError by remember { mutableStateOf<String?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 680.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, CyberOutline, RoundedCornerShape(22.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_cyber_hero_1796900748927),
                        contentDescription = "CyberForge AI live scanner hero backdrop",
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xF0070B14),
                                        Color(0xBA0E1628)
                                    )
                                )
                            )
                    )
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = CyberCyan,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "CYBERFORGE AI",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyberCyan
                                )
                            }
                            Surface(
                                color = CyberNavyContainer.copy(alpha = 0.9f),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.border(1.dp, CyberOutline, RoundedCornerShape(50))
                            ) {
                                Text(
                                    text = "${activePlan.displayName} • $dailyUsed/${activePlan.dailyScanLimit}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberEmerald,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Live Website Security Scanner",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Real TLS certificate validation, HTTP security header grading, DNS-over-HTTPS analysis & SSRF protection.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CyberTextSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            label = { Text("Target Domain or HTTPS URL") },
                            placeholder = { Text("https://example.com") },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Public,
                                    contentDescription = "Target URL",
                                    tint = CyberCyan
                                )
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    keyboard?.hide()
                                    onRunScan(urlInput)
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyberCyan,
                                unfocusedBorderColor = CyberOutline,
                                focusedContainerColor = CyberObsidian.copy(alpha = 0.85f),
                                unfocusedContainerColor = CyberObsidian.copy(alpha = 0.85f),
                                focusedLabelColor = CyberCyan
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scanner_url_input")
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("cloudflare.com", "github.com", "google.com", "wikipedia.org").forEach { preset ->
                                AssistChip(
                                    onClick = { urlInput = "https://$preset" },
                                    label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = CyberNavySurface.copy(alpha = 0.9f),
                                        labelColor = Color(0xFFEAF2FF)
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "SSRF Guard ON • $remainingInMinute/5 rpm left",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyberTextMuted
                            )
                            Button(
                                onClick = {
                                    keyboard?.hide()
                                    onRunScan(urlInput)
                                },
                                enabled = scannerState !is ScannerUiState.Scanning,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyberCyan,
                                    contentColor = CyberObsidian
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("run_scan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Run Live Audit", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            if (scannerState is ScannerUiState.Scanning) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CyberNavyElevated),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CyberCyan.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = CyberCyan,
                                    strokeWidth = 2.5.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Executing Live Security Checks",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = CyberCyan
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                color = CyberCyan,
                                trackColor = CyberNavyContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = scannerState.stage,
                                style = MaterialTheme.typography.labelMedium,
                                color = CyberTextSecondary
                            )
                        }
                    }
                }
            }

            if (scannerState is ScannerUiState.Error) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (scannerState.isSecurityBlock) Color(0xFF2B121E) else MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CyberCrimson, RoundedCornerShape(18.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = if (scannerState.isSecurityBlock) Icons.Default.GppBad else Icons.Default.Error,
                                contentDescription = "Scan blocked or failed",
                                tint = CyberCrimson,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (scannerState.isSecurityBlock) "Security Policy / Rate Limit Enforced" else "Live Scan Failed",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = scannerState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFFFD6DF)
                                )
                            }
                        }
                    }
                }
            }

            if (scannerState is ScannerUiState.Idle) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CyberNavySurface),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CyberOutline, RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "Ready for Live Reconnaissance",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No sign-in required. Every audit runs real-time checks from your Android device with 15s timeouts, private-IP SSRF blocking, live X.509 TLS inspection, HTTP header verification, and Google DoH DNS queries.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CyberTextSecondary
                            )
                        }
                    }
                }
            }

            if (scannerState is ScannerUiState.Result) {
                val scan = scannerState.scan

                item {
                    RiskOverviewCard(
                        scan = scan,
                        savedLocally = scannerState.savedLocally,
                        storageNote = scannerState.storageNote,
                        isExportingPdf = isExportingPdf,
                        onExportPdf = {
                            scope.launch {
                                isExportingPdf = true
                                pdfError = null
                                try {
                                    val uri = PdfReportGenerator.generateForLiveScan(context, scan)
                                    PdfReportGenerator.sharePdf(context, uri, scan.hostname)
                                } catch (e: Exception) {
                                    pdfError = e.localizedMessage ?: "PDF generation failed."
                                } finally {
                                    isExportingPdf = false
                                }
                            }
                        },
                        onAskAiSummary = {
                            onOpenAiWithContext("Review the live security scan results for ${scan.hostname} (score ${scan.riskScore}/100) and give me a prioritized hardening checklist.")
                        }
                    )
                }

                if (pdfError != null) {
                    item {
                        Text(
                            text = "PDF Error: $pdfError",
                            color = CyberCrimson,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                item {
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TlsDetailsCard(scan.tls, Modifier.weight(1f))
                            DnsDetailsCard(scan.dns, Modifier.weight(1f))
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TlsDetailsCard(scan.tls, Modifier.fillMaxWidth())
                            DnsDetailsCard(scan.dns, Modifier.fillMaxWidth())
                        }
                    }
                }

                item {
                    HeadersAssessmentCard(scan.headers, scan.headerScore)
                }

                item {
                    Text(
                        text = "Prioritized Findings & Remediation (${scan.findings.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(scan.findings, key = { it.id }) { finding ->
                    FindingCard(
                        finding = finding,
                        onAskAiFix = { onRequestRemediation(scan.hostname, finding) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (remediationState !is RemediationUiState.Idle) {
        ModalBottomSheet(
            onDismissRequest = onDismissRemediation,
            containerColor = CyberNavySurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = CyberCyan
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Gemini AI Remediation Playbook",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                val title = when (remediationState) {
                    is RemediationUiState.Loading -> remediationState.findingTitle
                    is RemediationUiState.Streaming -> remediationState.findingTitle
                    is RemediationUiState.Success -> remediationState.findingTitle
                    is RemediationUiState.Error -> remediationState.findingTitle
                    RemediationUiState.Idle -> ""
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan
                )
                Spacer(modifier = Modifier.height(14.dp))
                when (remediationState) {
                    is RemediationUiState.Loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = CyberCyan,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Generating defensive fix configuration...", color = CyberTextSecondary)
                        }
                    }
                    is RemediationUiState.Streaming -> {
                        Text(
                            text = remediationState.markdownText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White
                        )
                    }
                    is RemediationUiState.Success -> {
                        Text(
                            text = remediationState.markdownText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White
                        )
                    }
                    is RemediationUiState.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = remediationState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                    RemediationUiState.Idle -> Unit
                }
                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun RiskOverviewCard(
    scan: LiveScanResult,
    savedLocally: Boolean,
    storageNote: String?,
    isExportingPdf: Boolean,
    onExportPdf: () -> Unit,
    onAskAiSummary: () -> Unit
) {
    val scoreColor = severityColorForScore(scan.riskScore)
    val animatedSweep by animateFloatAsState(
        targetValue = (scan.riskScore / 100f) * 270f,
        animationSpec = tween(durationMillis = 700),
        label = "riskSweep"
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = CyberNavyElevated),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, scoreColor.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(110.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 10.dp.toPx()
                        drawArc(
                            color = Color(0xFF1E2D4D),
                            startAngle = 135f,
                            sweepAngle = 270f,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = scoreColor,
                            startAngle = 135f,
                            sweepAngle = animatedSweep,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${scan.riskScore}",
                            style = MaterialTheme.typography.headlineLarge,
                            color = scoreColor
                        )
                        Text(
                            text = "/100",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberTextMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        color = scoreColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = scan.riskLevel.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = scoreColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = scan.hostname,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "HTTP ${scan.httpStatusCode} • ${scan.responseTimeMs}ms • IP ${scan.resolvedIps.firstOrNull() ?: "-"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberTextSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (savedLocally) "Saved to device scan history" else "History save error: ${storageNote ?: "unavailable"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (savedLocally) CyberEmerald else CyberAmber
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = scan.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = CyberTextSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onExportPdf,
                    enabled = !isExportingPdf,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        tint = CyberCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isExportingPdf) "Creating..." else "Export PDF",
                        color = CyberCyan
                    )
                }

                Button(
                    onClick = onAskAiSummary,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberCyan,
                        contentColor = CyberObsidian
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ask_ai_scan_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("AI Analyst")
                }
            }
        }
    }
}

@Composable
private fun TlsDetailsCard(tls: TlsAnalysis, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CyberNavySurface),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.border(1.dp, CyberOutline, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("TLS & Certificate", style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
                val gradeColor = if (tls.grade in listOf("A+", "A")) CyberEmerald else if (tls.grade == "B") CyberAmber else CyberCrimson
                Surface(color = gradeColor.copy(alpha = 0.18f), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = "Grade ${tls.grade}",
                        style = MaterialTheme.typography.labelMedium,
                        color = gradeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            MetricRow("Protocol", tls.tlsVersion)
            MetricRow("Cipher", tls.cipherSuite.take(32))
            MetricRow("Issuer", tls.issuer)
            MetricRow("Expires", "${tls.validUntil} (${tls.daysUntilExpiry}d)")
            MetricRow("HTTP->HTTPS", if (tls.redirectsHttpToHttps) "Enforced" else "No Redirect")
            MetricRow("Chain / SANs", "${tls.chainLength} certs / ${tls.sanCount} SANs")
        }
    }
}

@Composable
private fun DnsDetailsCard(dns: DnsAnalysis, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CyberNavySurface),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.border(1.dp, CyberOutline, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Dns, contentDescription = null, tint = CyberEmerald, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("DNS Records Audit", style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
                Text(
                    text = "${dns.score}/100",
                    style = MaterialTheme.typography.labelMedium,
                    color = severityColorForScore(dns.score)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            MetricRow("A (IPv4)", dns.aRecords.firstOrNull() ?: "None")
            MetricRow("AAAA (IPv6)", if (dns.hasIpv6) dns.aaaaRecords.first() else "Not configured")
            MetricRow("MX Mail", dns.mxRecords.firstOrNull() ?: "None")
            MetricRow("SPF", if (dns.hasSpf) "Configured" else "Missing")
            MetricRow("DMARC", if (dns.hasDmarc) "Configured" else "Missing")
            MetricRow("CAA", if (dns.hasCaa) dns.caaRecords.first() else "Not restricted")
        }
    }
}

@Composable
private fun HeadersAssessmentCard(headers: List<HeaderCheck>, headerScore: Int) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CyberNavySurface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CyberOutline, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Http, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("HTTP Security Headers", style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
                Text(
                    text = "$headerScore/100",
                    style = MaterialTheme.typography.labelMedium,
                    color = severityColorForScore(headerScore)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            headers.forEachIndexed { idx, hc ->
                val color = severityColor(hc.severity)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = when (hc.severity) {
                            FindingSeverity.PASS -> Icons.Default.CheckCircle
                            FindingSeverity.CRITICAL, FindingSeverity.HIGH -> Icons.Default.Error
                            else -> Icons.Default.Warning
                        },
                        contentDescription = hc.severity.label,
                        tint = color,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = hc.headerName,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Text(
                            text = hc.rawValue ?: hc.assessment,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CyberTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (idx < headers.lastIndex) {
                    HorizontalDivider(color = CyberOutline.copy(alpha = 0.45f))
                }
            }
        }
    }
}

@Composable
private fun FindingCard(
    finding: SecurityFinding,
    onAskAiFix: () -> Unit
) {
    val color = severityColor(finding.severity)
    Card(
        colors = CardDefaults.cardColors(containerColor = CyberNavyElevated),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = "${finding.severity.label.uppercase()} • ${finding.category.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = color,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = finding.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = finding.explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = CyberTextSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = CyberObsidian,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Evidence: ${finding.evidence}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Fix: ${finding.remediation}",
                style = MaterialTheme.typography.bodyMedium,
                color = CyberEmerald
            )
            if (finding.severity != FindingSeverity.PASS) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onAskAiFix,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = CyberCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ask Gemini for Exact Fix Config", color = CyberCyan)
                }
            }
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = CyberTextMuted)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

fun severityColor(severity: FindingSeverity): Color = when (severity) {
    FindingSeverity.CRITICAL, FindingSeverity.HIGH -> CyberCrimson
    FindingSeverity.MEDIUM, FindingSeverity.LOW -> CyberAmber
    FindingSeverity.PASS -> CyberEmerald
}

fun severityColorForScore(score: Int): Color = when {
    score >= 80 -> CyberEmerald
    score >= 60 -> CyberAmber
    else -> CyberCrimson
}
