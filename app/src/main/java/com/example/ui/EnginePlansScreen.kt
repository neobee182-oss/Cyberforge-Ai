package com.example.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.PlanTier
import com.example.data.ScanRecord
import com.example.data.UiState
import com.example.ui.theme.CyberCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberEmerald
import com.example.ui.theme.CyberNavyElevated
import com.example.ui.theme.CyberNavySurface
import com.example.ui.theme.CyberObsidian
import com.example.ui.theme.CyberOutline
import com.example.ui.theme.CyberTextMuted
import com.example.ui.theme.CyberTextSecondary

@Composable
fun EnginePlansScreen(
    activePlan: PlanTier,
    dailyUsed: Int,
    historyState: UiState<List<ScanRecord>>,
    onSelectPlan: (PlanTier) -> Unit,
    onClearHistory: () -> Unit
) {
    val scans = (historyState as? UiState.Success)?.data.orEmpty()
    val avgScore = if (scans.isNotEmpty()) scans.map { it.riskScore }.average().toInt() else 0
    val totalCritical = scans.sumOf { it.criticalCount }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Plans & Security Engine",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )
            Text(
                text = "No sign-in required • $0 Android-only architecture & engine diagnostics",
                style = MaterialTheme.typography.bodyMedium,
                color = CyberTextSecondary
            )
        }

        // Local Operations Telemetry
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberNavyElevated),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CyberOutline, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Analytics, contentDescription = null, tint = CyberCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Operations Telemetry", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatMiniBox("Today", "$dailyUsed / ${activePlan.dailyScanLimit}", Modifier.weight(1f))
                        StatMiniBox("Saved Scans", "${scans.size}", Modifier.weight(1f))
                        StatMiniBox("Avg Score", if (scans.isEmpty()) "-" else "$avgScore", Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Critical/High issues flagged across local audits: $totalCritical",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberTextSecondary
                    )
                    if (scans.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onClearHistory,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("clear_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = null,
                                tint = CyberCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Clear Local Scan History", color = CyberCrimson)
                        }
                    }
                }
            }
        }

        // Free & Pro Plan Architecture
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberNavySurface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CyberOutline, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = CyberEmerald)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Free & Pro Plan Architecture", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Zero payment required. Core scanning, Gemini AI remediation, PDF reports, and local history are 100% free.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CyberTextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    PlanTierCard(
                        title = "Free Tier — $0 / forever",
                        active = activePlan == PlanTier.FREE,
                        features = listOf(
                            "25 live website security scans per day (5 req/min)",
                            "Full TLS/SSL, HTTP security headers & DoH DNS analysis",
                            "Gemini AI Assistant & vulnerability remediation",
                            "PDF audit report export & local Room history"
                        ),
                        buttonLabel = if (activePlan == PlanTier.FREE) "Current Tier" else "Switch to Free",
                        enabled = activePlan != PlanTier.FREE,
                        onClick = { onSelectPlan(PlanTier.FREE) }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    PlanTierCard(
                        title = "Pro Tier (Beta) — $0 Preview",
                        active = activePlan == PlanTier.PRO,
                        features = listOf(
                            "500 live security scans per day",
                            "Extended local audit history & priority AI playbooks",
                            "Instant one-tap activation with zero billing"
                        ),
                        buttonLabel = if (activePlan == PlanTier.PRO) "Active" else "Activate Pro Preview ($0)",
                        enabled = activePlan != PlanTier.PRO,
                        onClick = { onSelectPlan(PlanTier.PRO) }
                    )
                }
            }
        }

        // Security Guardrails
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberNavySurface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CyberOutline, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = CyberCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Active Engine Guardrails", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    GuardrailItem("SSRF Guard", "Blocks localhost, RFC1918, CGNAT, 169.254.169.254 & DNS rebinding at socket level")
                    GuardrailItem("Strict Timeouts", "8s connect / 10s read / 15s call cap + max 3 verified redirect hops")
                    GuardrailItem("Rate Limiter", "Sliding window 5 scans/min + daily quota protection")
                    GuardrailItem("Zero Exposed Keys", "Gemini routed via Firebase AI Logic + App Check; no client API keys")
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun StatMiniBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = CyberObsidian,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, CyberOutline, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = CyberTextMuted)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = value, style = MaterialTheme.typography.titleMedium, color = Color.White)
        }
    }
}

@Composable
private fun PlanTierCard(
    title: String,
    active: Boolean,
    features: List<String>,
    buttonLabel: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = CyberObsidian,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (active) CyberEmerald else CyberOutline, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                if (active) {
                    Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = CyberEmerald)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            features.forEach { feat ->
                Row(
                    modifier = Modifier.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = CyberEmerald, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(feat, style = MaterialTheme.typography.bodyMedium, color = CyberTextSecondary)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onClick,
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberCyan,
                    contentColor = CyberObsidian
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(buttonLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun GuardrailItem(title: String, detail: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(text = title, style = MaterialTheme.typography.labelMedium, color = CyberEmerald)
        Text(text = detail, style = MaterialTheme.typography.bodyMedium, color = CyberTextSecondary)
        HorizontalDivider(color = CyberOutline.copy(alpha = 0.4f), modifier = Modifier.padding(top = 4.dp))
    }
}
