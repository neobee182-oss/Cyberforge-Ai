package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiSecurityRepository
import com.example.data.ChatMessage
import com.example.data.LiveScanResult
import com.example.data.LocalScanRepository
import com.example.data.PlanTier
import com.example.data.ScanRecord
import com.example.data.SecurityFinding
import com.example.data.UiState
import com.example.security.LiveSecurityScanner
import com.example.security.RateLimitDecision
import com.example.security.ScanRateLimiter
import com.example.security.SsrfBlockedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

sealed interface ScannerUiState {
    data object Idle : ScannerUiState
    data class Scanning(val stage: String) : ScannerUiState
    data class Result(val scan: LiveScanResult, val savedLocally: Boolean, val storageNote: String? = null) : ScannerUiState
    data class Error(val message: String, val isSecurityBlock: Boolean = false) : ScannerUiState
}

sealed interface RemediationUiState {
    data object Idle : RemediationUiState
    data class Loading(val findingTitle: String) : RemediationUiState
    data class Streaming(val findingTitle: String, val markdownText: String) : RemediationUiState
    data class Success(val findingTitle: String, val markdownText: String) : RemediationUiState
    data class Error(val findingTitle: String, val message: String) : RemediationUiState
}

class CyberForgeViewModel(
    private val localRepository: LocalScanRepository,
    private val aiRepository: AiSecurityRepository,
    private val scanner: LiveSecurityScanner,
    private val rateLimiter: ScanRateLimiter
) : ViewModel() {

    val scanHistory: StateFlow<UiState<List<ScanRecord>>> = localRepository.observeScanHistory()
        .map<List<ScanRecord>, UiState<List<ScanRecord>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.e(TAG, "Error observing local scan history", error)
            emit(UiState.Error(error.localizedMessage ?: "Failed to load scan history"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val _activePlan = MutableStateFlow(PlanTier.FREE)
    val activePlan: StateFlow<PlanTier> = _activePlan.asStateFlow()

    val dailyScansUsed: StateFlow<Int> = scanHistory
        .map { state ->
            val list = (state as? UiState.Success)?.data.orEmpty()
            val todayUtc = ScanRateLimiter.currentUtcDateString()
            val df = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            list.count { df.format(Date(it.createdAtMillis)) == todayUtc }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0
        )

    private val _scannerState = MutableStateFlow<ScannerUiState>(ScannerUiState.Idle)
    val scannerState: StateFlow<ScannerUiState> = _scannerState.asStateFlow()

    private val _remediationState = MutableStateFlow<RemediationUiState>(RemediationUiState.Idle)
    val remediationState: StateFlow<RemediationUiState> = _remediationState.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(
        listOf(
            ChatMessage(
                id = "welcome",
                isUser = false,
                text = "Welcome to CyberForge AI Analyst. Run a live website scan or ask any defensive AppSec, TLS, HTTP header, or DNS security question.",
                timestampLabel = currentTimeLabel()
            )
        )
    )
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _isChatStreaming = MutableStateFlow(false)
    val isChatStreaming: StateFlow<Boolean> = _isChatStreaming.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _remainingScansInMinute = MutableStateFlow(rateLimiter.remainingInMinuteWindow())
    val remainingScansInMinute: StateFlow<Int> = _remainingScansInMinute.asStateFlow()

    private val _actionFeedback = MutableStateFlow<String?>(null)
    val actionFeedback: StateFlow<String?> = _actionFeedback.asStateFlow()

    fun clearFeedback() {
        _actionFeedback.value = null
    }

    fun selectPlan(plan: PlanTier) {
        _activePlan.value = plan
        _actionFeedback.value = "Switched to ${plan.displayName} ($0 preview)."
    }

    fun runLiveScan(rawUrl: String) {
        val decision = rateLimiter.checkAndConsume(
            dailyScansUsed = dailyScansUsed.value,
            activePlan = _activePlan.value
        )
        when (decision) {
            is RateLimitDecision.Blocked -> {
                _scannerState.value = ScannerUiState.Error(decision.reason, isSecurityBlock = true)
                _remainingScansInMinute.value = rateLimiter.remainingInMinuteWindow()
                return
            }
            RateLimitDecision.Allowed -> {
                _remainingScansInMinute.value = rateLimiter.remainingInMinuteWindow()
            }
        }

        viewModelScope.launch {
            _scannerState.value = ScannerUiState.Scanning("Initializing SSRF-safe scanner...")
            try {
                val result = scanner.scanWebsite(rawUrl) { stage ->
                    _scannerState.value = ScannerUiState.Scanning(stage)
                }
                val saveRes = localRepository.saveLiveScan(result)
                _scannerState.value = ScannerUiState.Result(
                    scan = result,
                    savedLocally = saveRes.isSuccess,
                    storageNote = saveRes.exceptionOrNull()?.localizedMessage
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: SsrfBlockedException) {
                Log.w(TAG, "SSRF Guard blocked target: ${e.message}")
                _scannerState.value = ScannerUiState.Error(
                    message = e.message ?: "Blocked by SSRF Guard.",
                    isSecurityBlock = true
                )
            } catch (e: Exception) {
                Log.e(TAG, "Live scan failed", e)
                _scannerState.value = ScannerUiState.Error(
                    message = e.localizedMessage ?: "Scan failed. Verify the public URL and network connectivity."
                )
            }
        }
    }

    fun deleteScan(scanId: Long) {
        viewModelScope.launch {
            val res = localRepository.deleteScan(scanId)
            _actionFeedback.value = if (res.isSuccess) {
                "Scan record deleted."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Failed to delete scan."
            }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            val res = localRepository.clearAllScans()
            _actionFeedback.value = if (res.isSuccess) {
                "All local scan history cleared."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Failed to clear history."
            }
        }
    }

    fun requestFindingRemediation(hostname: String, finding: SecurityFinding) {
        viewModelScope.launch {
            _remediationState.value = RemediationUiState.Loading(finding.title)
            try {
                var latestText = ""
                aiRepository.streamFindingRemediation(hostname, finding).collect { accumulated ->
                    latestText = accumulated
                    _remediationState.value = RemediationUiState.Streaming(finding.title, accumulated)
                }
                _remediationState.value = if (latestText.isNotBlank()) {
                    RemediationUiState.Success(finding.title, latestText)
                } else {
                    RemediationUiState.Error(finding.title, "AI returned an empty remediation.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Remediation timed out", e)
                _remediationState.value = RemediationUiState.Error(
                    finding.title,
                    "AI remediation request timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI remediation failed", e)
                _remediationState.value = RemediationUiState.Error(
                    finding.title,
                    e.localizedMessage ?: "AI remediation failed."
                )
            }
        }
    }

    fun dismissRemediation() {
        _remediationState.value = RemediationUiState.Idle
    }

    fun sendChatMessage(prompt: String, includeLatestScan: Boolean = true) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() || _isChatStreaming.value) return

        val latestScan = if (includeLatestScan) {
            (_scannerState.value as? ScannerUiState.Result)?.scan
        } else null

        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = trimmed,
            timestampLabel = currentTimeLabel()
        )
        val assistantMsgId = UUID.randomUUID().toString()
        val priorHistory = _chatMessages.value

        _chatError.value = null
        _isChatStreaming.value = true
        _chatMessages.value = priorHistory + userMsg + ChatMessage(
            id = assistantMsgId,
            isUser = false,
            text = "Analyzing...",
            timestampLabel = currentTimeLabel(),
            isStreaming = true
        )

        viewModelScope.launch {
            try {
                var finalReply = ""
                aiRepository.streamChatReply(priorHistory, trimmed, latestScan).collect { text ->
                    finalReply = text
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == assistantMsgId) {
                            msg.copy(text = text, isStreaming = true)
                        } else msg
                    }
                }
                _chatMessages.value = _chatMessages.value.map { msg ->
                    if (msg.id == assistantMsgId) {
                        msg.copy(text = finalReply, isStreaming = false)
                    } else msg
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI chat timed out", e)
                _chatError.value = "AI assistant timed out. Please try again."
                _chatMessages.value = _chatMessages.value.filterNot { it.id == assistantMsgId }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat failed", e)
                _chatError.value = e.localizedMessage ?: "AI request failed."
                _chatMessages.value = _chatMessages.value.filterNot { it.id == assistantMsgId }
            } finally {
                _isChatStreaming.value = false
            }
        }
    }

    private fun currentTimeLabel(): String =
        SimpleDateFormat("HH:mm", Locale.US).format(Date())

    companion object {
        private const val TAG = "CyberForgeVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
