package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "AiSecurityRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiSecurityRepository {

    private val systemPrompt = content {
        text(
            "You are CyberForge AI, a senior defensive cybersecurity architect and AppSec engineer. " +
                "Provide clear, accurate, defensive remediation guidance, secure HTTP header configs " +
                "(Nginx, Apache, Cloudflare, Express/Helmet), TLS hardening, and DNS/SPF/DMARC/CAA fixes. " +
                "Never provide offensive exploit payloads or attack instructions against targets. " +
                "Format answers cleanly with short headings and copyable configuration snippets."
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPrompt
        )

    private val primaryModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun streamChatReply(
        history: List<ChatMessage>,
        userMessage: String,
        latestScan: LiveScanResult?
    ): Flow<String> = flow {
        val sdkHistory: List<Content> = history
            .filter { !it.isStreaming && it.text.isNotBlank() }
            .takeLast(12)
            .map { msg ->
                content(if (msg.isUser) "user" else "model") {
                    text(msg.text)
                }
            }

        val contextualPrompt = if (latestScan != null) {
            buildString {
                appendLine("[Latest Live Scan Context]")
                appendLine("Host: ${latestScan.hostname} (${latestScan.targetUrl})")
                appendLine("Risk Score: ${latestScan.riskScore}/100 (${latestScan.riskLevel.label})")
                appendLine("TLS: ${latestScan.tls.grade} (${latestScan.tls.tlsVersion}, expires in ${latestScan.tls.daysUntilExpiry}d)")
                appendLine("Header Score: ${latestScan.headerScore}/100 | DNS Score: ${latestScan.dns.score}/100")
                val issues = latestScan.findings.filter { it.severity != FindingSeverity.PASS }
                if (issues.isNotEmpty()) {
                    appendLine("Active Issues: " + issues.joinToString("; ") { "${it.severity.label}: ${it.title}" })
                }
                appendLine()
                append("User Question: $userMessage")
            }
        } else {
            userMessage
        }

        val fullText = runWithFallback { model ->
            val chat = model.startChat(history = sdkHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(contextualPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
            accumulated.toString()
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("AI Security Assistant returned an empty response.")
        }
    }

    fun streamFindingRemediation(
        hostname: String,
        finding: SecurityFinding
    ): Flow<String> = flow {
        val prompt = """
            Explain the security risk and provide concrete, production-ready remediation steps for this real scan finding:
            Target Domain: $hostname
            Finding: ${finding.title}
            Severity: ${finding.severity.label}
            Category: ${finding.category.label}
            Observed Evidence: ${finding.evidence}
            Summary: ${finding.explanation}

            Include:
            1. Why this matters (real attack scenario)
            2. Exact configuration fix (Nginx / Apache / Cloudflare or DNS record)
            3. How to verify the fix after deployment.
        """.trimIndent()

        val fullText = runWithFallback { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
            accumulated.toString()
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("AI remediation returned an empty response.")
        }
    }
}
