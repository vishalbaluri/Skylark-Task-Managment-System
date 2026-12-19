package com.skylark.tasks.core.common.time

import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

object OrgClock {
    const val DEFAULT_TIMEZONE_ID: String = "Asia/Kolkata"

    fun todayDateKey(
        timezoneId: String = DEFAULT_TIMEZONE_ID,
        clock: Clock = Clock.System,
    ): String = dateKeyFor(clock.now(), timezoneId)

    fun dateKeyFor(
        instant: Instant,
        timezoneId: String = DEFAULT_TIMEZONE_ID,
    ): String = instant.toLocalDateTime(safeTimeZone(timezoneId)).date.toString()

    fun shiftDateKey(dateKey: String, deltaDays: Int): String {
        val date = LocalDate.parse(dateKey)
        val shifted = if (deltaDays >= 0) {
            date.plus(DatePeriod(days = deltaDays))
        } else {
            date.minus(DatePeriod(days = -deltaDays))
        }
        return shifted.toString()
    }

    fun formatTimeHm(
        instant: Instant,
        timezoneId: String = DEFAULT_TIMEZONE_ID,
    ): String {
        val local = instant.toLocalDateTime(safeTimeZone(timezoneId))
        return "%02d:%02d".format(local.hour, local.minute)
    }

    fun formatTimeHms(
        instant: Instant,
        timezoneId: String = DEFAULT_TIMEZONE_ID,
    ): String {
        val local = instant.toLocalDateTime(safeTimeZone(timezoneId))
        return "%02d:%02d:%02d".format(local.hour, local.minute, local.second)
    }

    private fun safeTimeZone(timezoneId: String): TimeZone =
        runCatching { TimeZone.of(timezoneId) }.getOrDefault(TimeZone.of(DEFAULT_TIMEZONE_ID))
}
