package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class CalculatedWeekDates(
    val startDateStr: String,
    val endDateStr: String,
    val headerDateStr: String,
    val sessionDateStr: String
)

data class DateParts(
    val day: String,
    val month: String,
    val year: String
)

object DateFormulaEngine {

    private val fullDateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply {
        isLenient = false
    }

    /**
     * Parses a raw date string such as "30/11", "30/11/2026", "07/12", or "1/12/2026"
     * using the guidance [targetMonth] and [targetYear] to resolve cross-month or cross-year boundaries.
     */
    fun parseFlexibleDate(raw: String, targetMonth: Int, targetYear: Int): Calendar? {
        val cleaned = raw.trim()
            .replace(".", "/")
            .replace("-", "/")
            .replace(Regex("[^0-9/]"), "")
        if (cleaned.isBlank()) return null

        val parts = cleaned.split("/").filter { it.isNotBlank() }
        if (parts.size < 2) return null

        val day = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val year = when {
            parts.size >= 3 -> {
                val y = parts[2].toIntOrNull() ?: targetYear
                if (y < 100) 2000 + y else y
            }
            // Cross-year edge cases: e.g. week 1 of Jan 2027 starts on 28/12 (year 2026)
            targetMonth == 1 && month == 12 -> targetYear - 1
            // Week 4/5 of Dec 2026 ends on 03/01 (year 2027)
            targetMonth == 12 && month == 1 -> targetYear + 1
            else -> targetYear
        }

        if (day !in 1..31 || month !in 1..12) return null

        return Calendar.getInstance(Locale.US).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
        }
    }

    /**
     * Computes deterministic military document dates per regulation:
     * - Header date: Sunday immediately preceding [rawStartDate] (for Monday start -> start - 1 day)
     * - Session date: Header date + 2 days (Tuesday of that week, at 20h00)
     */
    fun computeWeekDates(
        rawStartDate: String,
        rawEndDate: String,
        targetMonth: Int,
        targetYear: Int,
        weekNumber: Int
    ): CalculatedWeekDates {
        val startCal = parseFlexibleDate(rawStartDate, targetMonth, targetYear)
            ?: defaultWeekStartCalendar(targetMonth, targetYear, weekNumber)

        val endCal = parseFlexibleDate(rawEndDate, targetMonth, targetYear)
            ?: (startCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 6) }

        val headerCal = computePrecedingSunday(startCal)
        val sessionCal = (headerCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, 2)
        }

        return CalculatedWeekDates(
            startDateStr = formatCalendar(startCal),
            endDateStr = formatCalendar(endCal),
            headerDateStr = formatCalendar(headerCal),
            sessionDateStr = formatCalendar(sessionCal)
        )
    }

    /**
     * Given a [startDate] (typically Monday), returns the Sunday immediately before it.
     * If [startDate] is Monday -> minus 1 day (Sunday).
     * If [startDate] is another weekday -> rolls back to the preceding Sunday (or -1 if Sunday).
     */
    fun computePrecedingSunday(startDate: Calendar): Calendar {
        val cal = startDate.clone() as Calendar
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val daysToSubtract = when (dayOfWeek) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 1
            else -> 1
        }
        cal.add(Calendar.DAY_OF_MONTH, -daysToSubtract)
        return cal
    }

    fun splitDateParts(ddMmYyyy: String): DateParts {
        val parts = ddMmYyyy.split("/")
        return if (parts.size == 3) {
            DateParts(
                day = parts[0].padStart(2, '0'),
                month = parts[1].padStart(2, '0'),
                year = parts[2]
            )
        } else {
            DateParts(day = "01", month = "01", year = "2026")
        }
    }

    fun formatCalendar(cal: Calendar): String = synchronized(fullDateFormat) {
        fullDateFormat.format(cal.time)
    }

    private fun defaultWeekStartCalendar(month: Int, year: Int, weekNumber: Int): Calendar {
        val cal = Calendar.getInstance(Locale.US).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, 1)
        }
        // Align to first Monday on or near the 1st of month
        while (cal.get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY) {
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        if (cal.get(Calendar.DAY_OF_MONTH) > 4) {
            cal.add(Calendar.DAY_OF_MONTH, -7)
        }
        cal.add(Calendar.DAY_OF_MONTH, (weekNumber - 1) * 7)
        return cal
    }
}
