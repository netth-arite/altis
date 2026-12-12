package com.altis.domain

import java.util.Locale
import kotlin.math.roundToInt

data class StepDuration(
    val seconds: Int,
    val label: String
)

object StepTimerParser {
    private val compoundPattern = Regex(
        """\b(\d+)\s*(?:hours?|hrs?|hr)\s*(?:and\s+)?(\d+)\s*(?:minutes?|mins?|min)\b""",
        RegexOption.IGNORE_CASE
    )
    private val singlePattern = Regex(
        """\b(\d+(?:\.\d+)?)(?:\s*(?:-|–|to)\s*\d+(?:\.\d+)?)?\s*(hours?|hrs?|hr|minutes?|mins?|min|seconds?|secs?|sec)\b""",
        RegexOption.IGNORE_CASE
    )

    fun extractDurations(stepText: String): List<StepDuration> {
        val found = mutableListOf<StepDuration>()
        val consumedRanges = mutableListOf<IntRange>()

        compoundPattern.findAll(stepText).forEach { match ->
            val hours = match.groupValues[1].toIntOrNull() ?: return@forEach
            val mins = match.groupValues[2].toIntOrNull() ?: return@forEach
            val totalSeconds = hours * 3600 + mins * 60
            if (totalSeconds > 0) {
                consumedRanges += match.range
                found += StepDuration(
                    seconds = totalSeconds,
                    label = "${hours}h${mins}m"
                )
            }
        }

        singlePattern.findAll(stepText).forEach { match ->
            val overlaps = consumedRanges.any { range ->
                match.range.first <= range.last && match.range.last >= range.first
            }
            if (overlaps) return@forEach

            val value = match.groupValues[1].toDoubleOrNull() ?: return@forEach
            val unit = match.groupValues[2].lowercase(Locale.US)
            val totalSeconds = when {
                unit.startsWith("h") -> (value * 3600.0).roundToInt()
                unit.startsWith("m") -> (value * 60.0).roundToInt()
                else -> value.roundToInt()
            }
            if (totalSeconds > 0) {
                val shortUnit = when {
                    unit.startsWith("h") -> "hr"
                    unit.startsWith("m") -> "min"
                    else -> "sec"
                }
                val cleanValue = if (value % 1.0 == 0.0) {
                    value.toInt().toString()
                } else {
                    value.toString()
                }
                found += StepDuration(
                    seconds = totalSeconds,
                    label = "$cleanValue$shortUnit"
                )
            }
        }

        return found.distinctBy { it.seconds }
    }

    fun formatClock(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}