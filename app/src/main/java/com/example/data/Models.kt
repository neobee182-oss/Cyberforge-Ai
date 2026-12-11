package com.example.data

enum class PlanTier(val displayName: String, val dailyScanLimit: Int) {
    FREE("Free Tier", 25),
    PRO("Pro Tier (Beta)", 500);

    companion object {
        fun fromRaw(raw: String?): PlanTier =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FREE
    }
}

enum class RiskLevel(val label: String) {
    LOW("Low Risk"),
    MODERATE("Moderate Risk"),
    HIGH("High Risk"),
    CRITICAL("Critical Risk");

    companion object {
        fun fromScore(score: Int): RiskLevel = when {
            score >= 80 -> LOW
            score >= 60 -> MODERATE
            score >= 35 -> HIGH
            else -> CRITICAL
        }

        fun fromRaw(raw: String?): RiskLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MODERATE
    }
}

enum class FindingSeverity(val label: String, val weight: Int) {
    CRITICAL("Critical", 4),
    HIGH("High", 3),
    MEDIUM("Medium", 2),
    LOW("Low", 1),
    PASS("Secure", 0)
}

enum class FindingCategory(val label: String) {
    TLS("HTTPS & TLS"),
    HEADERS("HTTP Headers"),
    DNS("DNS & Email"),
    NETWORK("Network & Redirects")
}

data class ScanRecord(
    val id: Long = 0L,
    val targetUrl: String = "",
    val hostname: String = "",
    val riskScore: Int = 0,
    val riskLevel: String = "MODERATE",
    val tlsGrade: String = "B",
    val tlsProtocol: String = "",
    val headerScore: Int = 0,
    val dnsScore: Int = 0,
    val findingsCount: Int = 0,
    val criticalCount: Int = 0,
    val summary: String = "",
    val highlights: List<String> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val parsedRiskLevel: RiskLevel
        get() = RiskLevel.fromRaw(riskLevel)
}

data class TlsAnalysis(
    val httpsSupported: Boolean,
    val redirectsHttpToHttps: Boolean,
    val tlsVersion: String,
    val cipherSuite: String,
    val subject: String,
    val issuer: String,
    val validFrom: String,
    val validUntil: String,
    val daysUntilExpiry: Long,
    val sanCount: Int,
    val chainLength: Int,
    val grade: String,
    val score: Int
)

data class HeaderCheck(
    val headerName: String,
    val present: Boolean,
    val rawValue: String?,
    val severity: FindingSeverity,
    val assessment: String,
    val recommendation: String
)

data class DnsAnalysis(
    val aRecords: List<String>,
    val aaaaRecords: List<String>,
    val mxRecords: List<String>,
    val nsRecords: List<String>,
    val txtRecords: List<String>,
    val caaRecords: List<String>,
    val spfRecord: String?,
    val dmarcRecord: String?,
    val hasIpv6: Boolean,
    val hasCaa: Boolean,
    val hasSpf: Boolean,
    val hasDmarc: Boolean,
    val score: Int
)

data class SecurityFinding(
    val id: String,
    val title: String,
    val category: FindingCategory,
    val severity: FindingSeverity,
    val evidence: String,
    val explanation: String,
    val remediation: String
)

data class LiveScanResult(
    val targetUrl: String,
    val finalUrl: String,
    val hostname: String,
    val resolvedIps: List<String>,
    val httpStatusCode: Int,
    val responseTimeMs: Long,
    val scannedAtUtc: String,
    val riskScore: Int,
    val riskLevel: RiskLevel,
    val tls: TlsAnalysis,
    val headers: List<HeaderCheck>,
    val headerScore: Int,
    val dns: DnsAnalysis,
    val findings: List<SecurityFinding>,
    val summary: String
)

data class LearningModule(
    val id: String,
    val title: String,
    val category: String,
    val difficulty: String,
    val readTimeMinutes: Int,
    val summary: String,
    val keyTakeaways: List<String>,
    val remediationSnippet: String,
    val quizQuestion: String,
    val quizOptions: List<String>,
    val correctOptionIndex: Int,
    val quizExplanation: String
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampLabel: String,
    val isStreaming: Boolean = false
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
