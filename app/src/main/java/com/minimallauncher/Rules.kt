package com.minimallauncher

import java.time.LocalDateTime
import java.time.LocalTime

enum class RuleKind(val label: String, val detail: String) {
    ALWAYS("Always", ""),
    NIGHTS("Nights only", "22:00 to 07:00"),
    WORK("Work hours", "09:00 to 17:00, weekdays"),
    CUSTOM("Custom", "Pick times and days"),
}

/** Times are minutes after midnight. Days are 1 (Monday) to 7 (Sunday) and name the day a block starts. */
data class Rule(val kind: RuleKind, val from: Int, val until: Int, val days: Set<Int>) {

    /** The moment the block that is active at [now] ends, or null when nothing is blocked. */
    fun activeUntil(now: LocalDateTime): LocalDateTime? {
        if (kind == RuleKind.ALWAYS) return LocalDateTime.MAX
        for (back in 0L..1L) {
            val day = now.toLocalDate().minusDays(back)
            if (day.dayOfWeek.value !in days) continue
            val start = day.atTime(clock(from))
            val end = (if (until <= from) day.plusDays(1) else day).atTime(clock(until))
            if (!now.isBefore(start) && now.isBefore(end)) return end
        }
        return null
    }

    companion object {
        val EVERY_DAY = (1..7).toSet()
        val always = Rule(RuleKind.ALWAYS, 0, 0, EVERY_DAY)
        val nights = Rule(RuleKind.NIGHTS, 22 * 60, 7 * 60, EVERY_DAY)
        val work = Rule(RuleKind.WORK, 9 * 60, 17 * 60, (1..5).toSet())
        fun custom(from: Int, until: Int, days: Set<Int>) = Rule(RuleKind.CUSTOM, from, until, days)
        fun clock(minutes: Int): LocalTime = LocalTime.of(minutes / 60, minutes % 60)
    }
}

fun hhmm(minutes: Int): String = "%02d:%02d".format(java.util.Locale.ROOT, minutes / 60, minutes % 60)
