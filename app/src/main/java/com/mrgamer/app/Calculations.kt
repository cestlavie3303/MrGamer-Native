package com.mrgamer.app

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object Calculations {

    /**
     * Calculate play cost accumulated so far in a session
     */
    fun calculatePlayCost(session: ActiveSession, currentTimestamp: Long = System.currentTimeMillis()): Double {
        var totalCost = 0.0
        val sessionNow = currentTimestamp - ClockSync.offsetMs

        session.segments.forEachIndexed { idx, segment ->
            var segmentMs = segment.accumulatedMs

            // If this is the last segment and session is NOT paused, add running time
            if (idx == session.segments.size - 1 && !session.isPaused) {
                val elapsedSinceLastTick = sessionNow - session.lastTickTimestamp
                if (elapsedSinceLastTick > 0) {
                    segmentMs += elapsedSinceLastTick
                }
            }

            val hours = segmentMs / (1000.0 * 60 * 60)
            val segmentCost = hours * segment.ratePerHour
            totalCost += segmentCost
        }

        return Math.round(totalCost * 100) / 100.0
    }

    /**
     * Calculate total active playtime in milliseconds
     */
    fun calculateActivePlaytimeMs(session: ActiveSession, currentTimestamp: Long = System.currentTimeMillis()): Long {
        var totalMs = 0L
        val sessionNow = currentTimestamp - ClockSync.offsetMs

        session.segments.forEachIndexed { idx, segment ->
            var segmentMs = segment.accumulatedMs
            if (idx == session.segments.size - 1 && !session.isPaused) {
                val elapsedSinceLastTick = sessionNow - session.lastTickTimestamp
                if (elapsedSinceLastTick > 0) {
                    segmentMs += elapsedSinceLastTick
                }
            }
            totalMs += segmentMs
        }

        return totalMs
    }

    /**
     * Get hourly rate based on device type, player count, and settings
     */
    fun getHourlyRate(deviceType: DeviceType, playersCount: Int, settings: AppSettings): Double {
        val activeOffer = isOfferActive(settings, deviceType)

        return when (deviceType) {
            DeviceType.PLAYSTATION -> {
                if (activeOffer) {
                    when {
                        playersCount <= 2 -> settings.ps4OffersRate1_2
                        playersCount == 3 -> settings.ps4OffersRate3
                        else -> settings.ps4OffersRate4
                    }
                } else {
                    when {
                        playersCount <= 2 -> settings.ps4Rate1_2
                        playersCount == 3 -> settings.ps4Rate3
                        else -> settings.ps4Rate4
                    }
                }
            }
            DeviceType.PC -> {
                if (activeOffer) {
                    when (playersCount) {
                        1 -> settings.pcOffersRate1
                        2 -> settings.pcOffersRate2
                        else -> settings.pcOffersRate3_4
                    }
                } else {
                    when (playersCount) {
                        1 -> settings.pcRate1
                        2 -> settings.pcRate2
                        else -> settings.pcRate3_4
                    }
                }
            }
        }
    }

    /**
     * Check if offers/happy hour is currently active
     */
    fun isOfferActive(settings: AppSettings, deviceType: DeviceType): Boolean {
        val now = Calendar.getInstance()
        val currentStr = String.format(Locale.US, "%02d:%02d", now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE))

        return when (deviceType) {
            DeviceType.PLAYSTATION -> {
                if (!settings.ps4OffersEnabled) false
                else isTimeWithinRange(currentStr, settings.ps4OffersStart, settings.ps4OffersEnd)
            }
            DeviceType.PC -> {
                if (!settings.pcOffersEnabled) false
                else isTimeWithinRange(currentStr, settings.pcOffersStart, settings.pcOffersEnd)
            }
        }
    }

    /**
     * Check if a time is within a range (supports over-midnight)
     */
    private fun isTimeWithinRange(current: String, start: String, end: String): Boolean {
        if (start.isEmpty() || end.isEmpty()) return false
        return if (start <= end) {
            current in start..end
        } else {
            // Over midnight
            current >= start || current <= end
        }
    }

    /**
     * Format milliseconds into HH:MM:SS
     */
    fun formatDuration(ms: Long): String {
        val totalSeconds = ms / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60

        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    /**
     * Format currency (Syrian Pounds)
     */
    fun formatCurrency(amount: Double): String {
        val rounded = amount.roundToInt()
        return String.format(Locale.US, "%,d ل.س", rounded)
    }

    /**
     * Get today's date as YYYY-MM-DD
     */
    fun getLocalDateString(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date())
    }
}
