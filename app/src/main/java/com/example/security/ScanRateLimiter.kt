package com.example.security

import com.example.data.PlanTier
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class ScanRateLimiter(
    private val maxRequestsPerWindow: Int = 5,
    private val windowMillis: Long = 60_000L
) {
    private val recentTimestamps = ArrayDeque<Long>()

    @Synchronized
    fun checkAndConsume(dailyScansUsed: Int, activePlan: PlanTier): RateLimitDecision {
        val now = System.currentTimeMillis()
        while (recentTimestamps.isNotEmpty() && now - recentTimestamps.first() > windowMillis) {
            recentTimestamps.removeFirst()
        }

        if (recentTimestamps.size >= maxRequestsPerWindow) {
            val oldest = recentTimestamps.first()
            val waitSeconds = ((windowMillis - (now - oldest)) / 1000L).coerceAtLeast(1L)
            return RateLimitDecision.Blocked(
                "Rate limit active (max $maxRequestsPerWindow scans/min). Retry in ${waitSeconds}s."
            )
        }

        val limit = activePlan.dailyScanLimit
        if (dailyScansUsed >= limit) {
            return RateLimitDecision.Blocked(
                "Daily scan quota reached ($dailyScansUsed/$limit for ${activePlan.displayName}). Switch to Pro Preview in Plans or retry tomorrow (UTC)."
            )
        }

        recentTimestamps.addLast(now)
        return RateLimitDecision.Allowed
    }

    @Synchronized
    fun remainingInMinuteWindow(): Int {
        val now = System.currentTimeMillis()
        while (recentTimestamps.isNotEmpty() && now - recentTimestamps.first() > windowMillis) {
            recentTimestamps.removeFirst()
        }
        return (maxRequestsPerWindow - recentTimestamps.size).coerceAtLeast(0)
    }

    companion object {
        fun currentUtcDateString(): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            return sdf.format(Date())
        }
    }
}

sealed interface RateLimitDecision {
    data object Allowed : RateLimitDecision
    data class Blocked(val reason: String) : RateLimitDecision
}
