package io.github.iammhador.jomirkagoj

import io.github.iammhador.jomirkagoj.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ReminderPlannerTest {
    private val offsets = ReminderPlanner.DEFAULT_OFFSETS
    private val nine = LocalTime.of(9, 0)
    private val dhaka = ZoneId.of("Asia/Dhaka")
    private fun d(s: String) = LocalDate.parse(s)
    private fun at(s: String, z: ZoneId = dhaka) = LocalDateTime.parse(s).atZone(z)
    private val paper = Remindable("p1", d("2027-03-12"))

    /** Runs a day-by-day simulation and returns the days on which something was announced. */
    private fun simulate(items: List<Remindable>, from: LocalDate, to: LocalDate, off: (LocalDate) -> Boolean = { false }): List<LocalDate> {
        val shown = mutableMapOf<String, LocalDate>(); val days = mutableListOf<LocalDate>()
        var day = from
        while (day <= to) {
            if (!off(day)) {
                val due = ReminderPlanner.dueNow(items, offsets, shown, day.atTime(9, 0).atZone(dhaka), nine)
                if (due.isNotEmpty()) { days += day; due.forEach { shown[it.item.key] = it.slot } }
            }
            day = day.plusDays(1)
        }
        return days
    }

    @Test fun announcesEachOffsetThenWeekly() {
        assertEquals(
            listOf("2027-02-10", "2027-02-26", "2027-03-05", "2027-03-09", "2027-03-11", "2027-03-12", "2027-03-19", "2027-03-26").map(::d),
            simulate(listOf(paper), d("2027-01-01"), d("2027-03-30")),
        )
    }

    @Test fun phoneOffForDaysIsCaughtUpOnce() {
        val days = simulate(listOf(paper), d("2027-01-01"), d("2027-03-10")) { it in d("2027-02-20")..d("2027-03-07") }
        assertEquals(listOf("2027-02-10", "2027-03-08", "2027-03-09").map(::d), days)
    }

    @Test fun beforeTheChosenTimeNothingFiresForToday() {
        assertTrue(ReminderPlanner.dueNow(listOf(paper), offsets, emptyMap(), at("2027-02-10T08:59"), nine).isEmpty())
        assertEquals(1, ReminderPlanner.dueNow(listOf(paper), offsets, emptyMap(), at("2027-02-10T09:00"), nine).size)
    }

    @Test fun alarmIsForTheNextSlot() {
        assertEquals(at("2027-02-10T09:00").toInstant(), ReminderPlanner.nextFire(listOf(paper), offsets, at("2026-12-29T23:00"), nine))
        assertEquals(at("2027-02-10T09:00").toInstant(), ReminderPlanner.nextFire(listOf(paper), offsets, at("2027-02-10T08:00"), nine))
        assertEquals(at("2027-02-26T09:00").toInstant(), ReminderPlanner.nextFire(listOf(paper), offsets, at("2027-02-10T09:00"), nine))
        assertEquals(at("2027-03-19T09:00").toInstant(), ReminderPlanner.nextFire(listOf(paper), offsets, at("2027-03-12T10:00"), nine))
        assertEquals(at("2027-04-02T09:00").toInstant(), ReminderPlanner.nextFire(listOf(paper), offsets, at("2027-03-26T10:00"), nine))
        assertNull(ReminderPlanner.nextFire(emptyList(), offsets, at("2027-03-26T10:00"), nine))
    }

    @Test fun alarmIsAlwaysAhead() {
        var now = at("2026-12-01T00:30")
        repeat(4000) {
            assertTrue(ReminderPlanner.nextFire(listOf(paper), offsets, now, nine)!! > now.toInstant())
            now = now.plusHours(1)
        }
    }

    @Test fun timeZoneChangeKeepsThePrintedDay() {
        val ny = ZoneId.of("America/New_York")
        assertEquals(at("2027-02-10T09:00", ny).toInstant(), ReminderPlanner.nextFire(listOf(paper), offsets, at("2027-01-01T12:00", ny), nine))
    }

    @Test fun wrongClockDoesNotSilenceReminders() {
        // The phone showed a future date for a while, then the clock was corrected.
        val shown = mapOf("p1" to d("2027-03-05"))
        val due = ReminderPlanner.dueNow(listOf(paper), offsets, shown, at("2027-02-27T10:00"), nine)
        assertEquals(d("2027-02-26"), due.single().slot)
        assertTrue(ReminderPlanner.dueNow(listOf(paper), offsets, mapOf("p1" to due.single().slot), at("2027-02-27T10:05"), nine).isEmpty())
    }

    @Test fun skippedHourOnClockChangeStillFires() {
        val ny = ZoneId.of("America/New_York")
        val i = Remindable("x", d("2027-03-14"))
        val fire = ReminderPlanner.nextFire(listOf(i), listOf(0), at("2027-03-01T00:00", ny), LocalTime.of(2, 30))!!
        assertEquals(d("2027-03-14"), fire.atZone(ny).toLocalDate())
    }

    @Test fun manyPapersOnOneDayComeTogether() {
        val many = (1..25).map { Remindable("p$it", d("2027-03-12")) }
        assertEquals(25, ReminderPlanner.dueNow(many, offsets, emptyMap(), at("2027-03-12T09:01"), nine).size)
    }

    @Test fun yearlyNeverMarkedDoneStillCountsDownNextYear() {
        fun now(day: String, yearly: Boolean = true) = ReminderPlanner.thisTime(d("2026-06-30"), yearly, 30, d(day))
        assertEquals(d("2026-06-30"), now("2026-06-01")); assertEquals(d("2026-06-30"), now("2027-05-30"))
        assertEquals(d("2027-06-30"), now("2027-05-31")); assertEquals(d("2029-06-30"), now("2029-06-30"))
        assertEquals(d("2026-06-30"), now("2027-06-20", false))
        val late = Remindable("tax", d("2026-06-30"), d("2027-05-31"))
        assertEquals("the alarm is set for that very day", at("2027-05-31T09:00").toInstant(), ReminderPlanner.nextFire(listOf(late), offsets, at("2027-05-26T10:00"), nine))
    }

    @Test fun aMissedDayDoesNotSayTheSameTwiceInOneMorning() {
        assertTrue(ReminderPlanner.dueNow(listOf(paper), offsets, mapOf("p1" to d("2027-03-09")), at("2027-03-12T08:00"), nine).isEmpty())
        assertEquals(d("2027-03-12"), ReminderPlanner.dueNow(listOf(paper), offsets, mapOf("p1" to d("2027-03-09")), at("2027-03-12T09:00"), nine).single().slot)
    }

    @Test fun noOffsetsStillRemindsAfterExpiry() {
        assertEquals(d("2027-03-19"), ReminderPlanner.nextSlot(paper.due, emptyList(), d("2027-01-01")))
        assertNull(ReminderPlanner.currentSlot(paper.due, emptyList(), d("2027-03-13")))
    }
}
