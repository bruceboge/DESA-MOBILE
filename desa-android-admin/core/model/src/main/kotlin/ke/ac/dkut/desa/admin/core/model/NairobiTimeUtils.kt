package ke.ac.dkut.desa.admin.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object NairobiTimeUtils {
    val NAIROBI_ZONE: ZoneId = ZoneId.of("Africa/Nairobi")
    private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun currentDate(now: Instant = Instant.now()): String =
        ZonedDateTime.ofInstant(now, NAIROBI_ZONE).toLocalDate().format(DATE_FORMATTER)

    fun currentTime(now: Instant = Instant.now()): String =
        ZonedDateTime.ofInstant(now, NAIROBI_ZONE).toLocalTime().format(TIME_FORMATTER)

    fun isValidIsoDate(value: String): Boolean =
        runCatching { LocalDate.parse(value, DATE_FORMATTER) }.isSuccess

    fun isValidClockTime(value: String): Boolean =
        Regex("""^([01]\d|2[0-3]):[0-5]\d$""").matches(value) &&
            runCatching { LocalTime.parse(value, TIME_FORMATTER) }.isSuccess

    fun isMeetingDateTodayOrFuture(sessionDate: String, now: Instant = Instant.now()): Boolean {
        if (!isValidIsoDate(sessionDate)) return false
        return sessionDate >= currentDate(now)
    }

    fun isClosingAfterOpening(opensAt: String, closesAt: String): Boolean {
        if (!isValidClockTime(opensAt) || !isValidClockTime(closesAt)) return false
        return closesAt > opensAt
    }

    fun computeEffectiveState(
        status: String,
        sessionDate: String,
        opensAt: String,
        closesAt: String,
        now: Instant = Instant.now()
    ): String {
        if (status == "Draft") return "Draft"
        if (status == "Closed") return "Closed"
        val today = currentDate(now)
        val time = currentTime(now)
        if (sessionDate < today) return "Closed automatically"
        if (sessionDate == today && time >= closesAt) return "Closed automatically"
        return "Open"
    }
}
