package cz.svitaninymburk.projects.reservations.ui.admin.events.detail

import cz.svitaninymburk.projects.reservations.event.EventInstance
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.AddLessonInput
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.AddLessonSubmission
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.LessonKind
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.addLessonSubmission
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.addLessonDefaults
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.parseAddLessonInput
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

private fun lesson(start: LocalDateTime, end: LocalDateTime) = EventInstance(
    id = Uuid.random(),
    definitionId = Uuid.random(),
    title = "Lekce",
    description = "",
    startDateTime = start,
    endDateTime = end,
    price = 100.0,
    capacity = 10,
)

class AddLessonUseCasesSpec {

    @Test
    fun defaultsOfferTheSameSlotNextWeek() {
        val defaults = addLessonDefaults(
            lesson(LocalDateTime(2026, 3, 2, 9, 5), LocalDateTime(2026, 3, 2, 10, 30)),
        )
        assertEquals("2026-03-09", defaults.date)
        assertEquals("09:05", defaults.startTime)
        assertEquals("10:30", defaults.endTime)
    }

    @Test
    fun defaultsAreEmptyForTheFirstLesson() {
        val defaults = addLessonDefaults(null)
        assertEquals("", defaults.date)
        assertEquals("", defaults.startTime)
        assertEquals("", defaults.endTime)
    }

    @Test
    fun validInputCombinesDateWithBothTimes() {
        val input = parseAddLessonInput("2026-03-09", "09:05", "10:30") as AddLessonInput.Valid
        assertEquals(LocalDateTime(2026, 3, 9, 9, 5), input.startDateTime)
        assertEquals(LocalDateTime(2026, 3, 9, 10, 30), input.endDateTime)
    }

    @Test
    fun blankOrMalformedInputIsRejected() {
        assertTrue(parseAddLessonInput("", "09:05", "10:30") is AddLessonInput.Invalid)
        assertTrue(parseAddLessonInput("2026-03-09", "", "10:30") is AddLessonInput.Invalid)
        assertTrue(parseAddLessonInput("2026-03-09", "09:05", "") is AddLessonInput.Invalid)
        assertTrue(parseAddLessonInput("9. 3. 2026", "09:05", "10:30") is AddLessonInput.Invalid)
    }

    @Test
    fun lessonCannotEndBeforeOrWhenItStarts() {
        assertTrue(parseAddLessonInput("2026-03-09", "10:30", "09:05") is AddLessonInput.Invalid)
        assertTrue(parseAddLessonInput("2026-03-09", "10:30", "10:30") is AddLessonInput.Invalid)
    }

    @Test
    fun lessonCannotBeAddedWithoutChoosingWhoItIsFor() {
        assertEquals(
            AddLessonSubmission.KindMissing,
            addLessonSubmission("2026-12-16", "09:00", "10:00", kind = null, isDropIn = false, extraPrice = null),
        )
    }

    @Test
    fun invalidDateTimeIsReportedBeforeTheMissingChoice() {
        assertEquals(
            AddLessonSubmission.InvalidDateTime,
            addLessonSubmission("", "09:00", "10:00", kind = null, isDropIn = false, extraPrice = null),
        )
    }

    @Test
    fun courseLessonKeepsTheIndividualBookingChoice() {
        val ready = addLessonSubmission("2026-12-16", "09:00", "10:00", LessonKind.COURSE, isDropIn = true, extraPrice = 300.0)
            as AddLessonSubmission.Ready
        assertEquals(LessonKind.COURSE, ready.kind)
        assertTrue(ready.isDropIn)
        assertEquals(LocalDateTime(2026, 12, 16, 9, 0), ready.startDateTime)
    }

    @Test
    fun lessonOutsideTheCourseIgnoresTheIndividualBookingChoice() {
        val ready = addLessonSubmission("2026-12-16", "09:00", "10:00", LessonKind.OUTSIDE_COURSE, isDropIn = true, extraPrice = 170.0)
            as AddLessonSubmission.Ready
        assertEquals(LessonKind.OUTSIDE_COURSE, ready.kind)
        assertEquals(false, ready.isDropIn)
        assertEquals(170.0, ready.price)
    }

    @Test
    fun courseLessonDoesNotSendItsOwnPrice() {
        val ready = addLessonSubmission("2026-12-16", "09:00", "10:00", LessonKind.COURSE, isDropIn = false, extraPrice = 170.0)
            as AddLessonSubmission.Ready
        assertEquals(null, ready.price)
    }

    @Test
    fun lessonOutsideTheCourseNeedsAPrice() {
        assertEquals(
            AddLessonSubmission.PriceMissing,
            addLessonSubmission("2026-12-16", "09:00", "10:00", LessonKind.OUTSIDE_COURSE, isDropIn = false, extraPrice = null),
        )
        assertEquals(
            AddLessonSubmission.PriceMissing,
            addLessonSubmission("2026-12-16", "09:00", "10:00", LessonKind.OUTSIDE_COURSE, isDropIn = false, extraPrice = -1.0),
        )
    }
}
