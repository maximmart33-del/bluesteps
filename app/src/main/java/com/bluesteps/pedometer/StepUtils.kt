package com.bluesteps.pedometer

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object StepUtils {
    private val ruLocale = Locale("ru", "RU")
    private val dbFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    private val numberFormat: DecimalFormat = DecimalFormat("#,###").apply {
        decimalFormatSymbols = DecimalFormatSymbols(ruLocale).apply {
            groupingSeparator = ' '
        }
    }

    private val monthNamesNom = arrayOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
    )

    private val monthNamesShort = arrayOf(
        "Янв", "Фев", "Мар", "Апр", "Май", "Июн",
        "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек"
    )

    private val dayNamesShort = arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

    fun todayKey(): String = LocalDate.now().format(dbFormatter)

    fun dateToKey(date: LocalDate): String = date.format(dbFormatter)

    fun keyToDate(key: String): LocalDate = LocalDate.parse(key, dbFormatter)

    fun formatNumber(value: Int): String = numberFormat.format(value)

    fun formatLong(value: Long): String = numberFormat.format(value)

    fun formatCompact(value: Int): String {
        return when {
            value >= 10000 -> String.format(Locale.US, "%.0fk", value / 1000f)
            value >= 1000 -> String.format(Locale.US, "%.1fk", value / 1000f)
            else -> value.toString()
        }
    }

    fun formatDateHuman(date: LocalDate): String {
        val today = LocalDate.now()
        return when (date) {
            today -> "Сегодня"
            today.minusDays(1) -> "Вчера"
            else -> {
                val dow = dayNamesShort[date.dayOfWeek.value - 1]
                val month = monthNamesShort[date.monthValue - 1]
                if (date.year == today.year) {
                    "$dow, ${date.dayOfMonth} $month"
                } else {
                    "${date.dayOfMonth} $month ${date.year}"
                }
            }
        }
    }

    fun formatMonthYear(year: Int, month: Int): String {
        return "${monthNamesNom[month - 1]} $year"
    }

    fun formatWeekRange(monday: LocalDate): String {
        val sunday = monday.plusDays(6)
        val m1 = monthNamesShort[monday.monthValue - 1]
        val m2 = monthNamesShort[sunday.monthValue - 1]
        return if (monday.monthValue == sunday.monthValue) {
            "${monday.dayOfMonth} – ${sunday.dayOfMonth} $m2 ${sunday.year}"
        } else {
            "${monday.dayOfMonth} $m1 – ${sunday.dayOfMonth} $m2"
        }
    }

    fun mondayOf(date: LocalDate): LocalDate {
        return date.with(DayOfWeek.MONDAY)
    }

    fun calcKcal(steps: Int, weightKg: Int): Int {
        // Approx 0.04 kcal per step scaled by weight (70 kg baseline)
        return ((steps * 0.04) * (weightKg / 70.0)).toInt()
    }

    fun calcDistanceMeters(steps: Int, stepLengthCm: Int): Int {
        return ((steps * stepLengthCm) / 100.0).toInt()
    }

    fun formatDistance(steps: Int, stepLengthCm: Int): String {
        val meters = calcDistanceMeters(steps, stepLengthCm)
        return if (meters < 1000) {
            "$meters м"
        } else {
            String.format(Locale.US, "%.2f км", meters / 1000.0)
        }
    }

    fun calcMinutes(steps: Int): Int {
        return steps / 100
    }
}
