package ke.ac.dkut.desa.admin.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class NairobiTimeUtilsTest {

    @Test
    fun `converts UTC instant to Africa Nairobi date and time correctly`() {
        // 2026-11-24T21:30:00Z is 2026-11-25 00:30 in Africa/Nairobi (UTC+3)
        val instant = Instant.parse("2026-11-24T21:30:00Z")
        assertEquals("2026-11-25", NairobiTimeUtils.currentDate(instant))
        assertEquals("00:30", NairobiTimeUtils.currentTime(instant))
    }

    @Test
    fun `validates Nairobi meeting dates and opening closing windows`() {
        val instant = Instant.parse("2026-11-24T09:00:00Z") // 12:00 EAT
        assertTrue(NairobiTimeUtils.isMeetingDateTodayOrFuture("2026-11-24", instant))
        assertFalse(NairobiTimeUtils.isMeetingDateTodayOrFuture("2026-11-23", instant))
        assertTrue(NairobiTimeUtils.isClosingAfterOpening("14:00", "17:00"))
        assertFalse(NairobiTimeUtils.isClosingAfterOpening("17:00", "17:00"))
        assertFalse(NairobiTimeUtils.isClosingAfterOpening("18:00", "17:00"))
    }

    @Test
    fun `computes explicit Closed automatically when Nairobi window passes`() {
        val afternoonNairobi = Instant.parse("2026-11-24T15:00:00Z") // 18:00 EAT
        assertEquals(
            "Closed automatically",
            NairobiTimeUtils.computeEffectiveState(
                status = "Open",
                sessionDate = "2026-11-24",
                opensAt = "14:00",
                closesAt = "17:30",
                now = afternoonNairobi
            )
        )
        assertEquals(
            "Open",
            NairobiTimeUtils.computeEffectiveState(
                status = "Open",
                sessionDate = "2026-11-24",
                opensAt = "14:00",
                closesAt = "18:30",
                now = afternoonNairobi
            )
        )
        assertEquals(
            "Draft",
            NairobiTimeUtils.computeEffectiveState(
                status = "Draft",
                sessionDate = "2026-11-24",
                opensAt = "14:00",
                closesAt = "17:30",
                now = afternoonNairobi
            )
        )
    }
}
