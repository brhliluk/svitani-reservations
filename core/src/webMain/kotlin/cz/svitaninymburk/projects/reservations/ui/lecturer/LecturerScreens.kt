package cz.svitaninymburk.projects.reservations.ui.lecturer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import cz.svitaninymburk.projects.reservations.event.CustomFieldDefinition
import cz.svitaninymburk.projects.reservations.i18n.strings
import cz.svitaninymburk.projects.reservations.lecturer.LecturerCourseDetail
import cz.svitaninymburk.projects.reservations.lecturer.LecturerEventListItem
import cz.svitaninymburk.projects.reservations.lecturer.LecturerLessonDetail
import cz.svitaninymburk.projects.reservations.lecturer.LecturerParticipant
import cz.svitaninymburk.projects.reservations.ui.SessionModel
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.lecturerCoursePath
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.lecturerDetailPath
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.lecturerKindLabel
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.lecturerLessonPath
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.lecturerParticipantBadge
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.lecturerTermLabel
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.lecturerWhenLabel
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.seatTotal
import cz.svitaninymburk.projects.reservations.ui.reservation.CustomFieldsDisplay
import cz.svitaninymburk.projects.reservations.ui.util.StatusBadge
import cz.svitaninymburk.projects.reservations.util.humanReadable
import dev.kilua.core.IComponent
import dev.kilua.form.check.checkBox
import dev.kilua.html.a
import dev.kilua.html.button
import dev.kilua.html.div
import dev.kilua.html.h1
import dev.kilua.html.h2
import dev.kilua.html.label
import dev.kilua.html.p
import dev.kilua.html.span
import kotlin.uuid.Uuid

// --- Obrazovky ---

/** Přehled „Moje lekce“: kurzy, lekce a akce lektora od nejbližší. */
@Composable
fun IComponent.LecturerEventsScreen(
    session: SessionModel,
    inviteToken: String?,
    onOpen: (String) -> Unit,
    onInviteDone: () -> Unit,
) {
    val currentStrings by strings
    val scope = rememberCoroutineScope()
    val model = remember { buildLecturerEventsModel(scope) }
    val userId = session.currentUser?.id

    LaunchedEffect(userId) { if (userId != null && inviteToken == null) model.load() }

    LecturerPage(onBack = null) {
        div(className = "flex flex-wrap items-center justify-between gap-3") {
            div(className = "flex items-center gap-3") {
                span(className = "icon-[heroicons--academic-cap] size-7 text-primary")
                h1(className = "text-2xl sm:text-3xl font-bold text-base-content") { +currentStrings.lecturerMyLessons }
            }
            if (userId != null && inviteToken == null) {
                label(className = "label cursor-pointer gap-2 min-h-11") {
                    span(className = "label-text text-sm") { +currentStrings.showPastLabel }
                    checkBox(value = model.includePast, className = "toggle toggle-sm toggle-primary") {
                        onChange { model.setIncludePast(value) }
                    }
                }
            }
        }

        LecturerAccessGate(session, inviteToken, onInviteDone) {
            LoadStateView(model.list.state, onRetry = { model.load() }) { items ->
                if (items.isEmpty()) {
                    div(className = "alert bg-base-100 shadow-sm") {
                        span(className = "icon-[heroicons--information-circle] size-6 text-info")
                        +currentStrings.lecturerNoEvents
                    }
                } else {
                    div(className = "flex flex-col gap-3") {
                        items.forEach { item -> EventCard(item, onClick = { onOpen(lecturerDetailPath(item)) }) }
                    }
                }
            }
        }
    }
}

@Composable
fun IComponent.LecturerLessonScreen(
    session: SessionModel,
    lessonId: Uuid,
    inviteToken: String?,
    onNavigate: (String) -> Unit,
    onInviteDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val queries = remember { lecturerQueries() }
    val model = remember(lessonId) { LecturerLoadModel(scope) { queries.lesson(lessonId) } }
    val userId = session.currentUser?.id

    LaunchedEffect(userId) { if (userId != null && inviteToken == null) model.load() }

    LecturerPage(onBack = { onNavigate("/lektor") }) {
        LecturerAccessGate(session, inviteToken, onInviteDone) {
            LoadStateView(model.state, onRetry = { model.load() }) { lesson ->
                LessonDetail(lesson, onOpenCourse = { onNavigate(lecturerCoursePath(it)) })
            }
        }
    }
}

@Composable
fun IComponent.LecturerCourseScreen(
    session: SessionModel,
    courseId: Uuid,
    inviteToken: String?,
    onNavigate: (String) -> Unit,
    onInviteDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val queries = remember { lecturerQueries() }
    val model = remember(courseId) { LecturerLoadModel(scope) { queries.course(courseId) } }
    val userId = session.currentUser?.id

    LaunchedEffect(userId) { if (userId != null && inviteToken == null) model.load() }

    LecturerPage(onBack = { onNavigate("/lektor") }) {
        LecturerAccessGate(session, inviteToken, onInviteDone) {
            LoadStateView(model.state, onRetry = { model.load() }) { course ->
                CourseDetail(course, onOpenLesson = { onNavigate(lecturerLessonPath(it)) })
            }
        }
    }
}

// --- Rám, přístup, stav načítání ---

@Composable
private fun IComponent.LecturerPage(onBack: (() -> Unit)?, content: @Composable IComponent.() -> Unit) {
    val currentStrings by strings
    div(className = "min-h-screen bg-base-200") {
        div(className = "w-full max-w-5xl mx-auto px-3 py-4 sm:px-4 sm:py-8 flex flex-col gap-4 sm:gap-6") {
            if (onBack != null) {
                button(className = "btn btn-ghost btn-sm self-start gap-2 min-h-11") {
                    onClick { onBack() }
                    span(className = "icon-[heroicons--arrow-left] size-5")
                    +currentStrings.lecturerBackToList
                }
            }
            content()
        }
    }
}

/**
 * Co musí platit, než se dá cokoli načíst: přihlášení a u odkazu z mailu
 * připojení adresy. Teprve pak se vykreslí [content].
 */
@Composable
private fun IComponent.LecturerAccessGate(
    session: SessionModel,
    inviteToken: String?,
    onInviteDone: () -> Unit,
    content: @Composable IComponent.() -> Unit,
) {
    val currentStrings by strings
    val user = session.currentUser
    when {
        user == null -> GateCard(
            title = if (inviteToken != null) currentStrings.lecturerInviteTitle else currentStrings.lecturerMyLessons,
            text = if (inviteToken != null) currentStrings.lecturerInviteLoginText else currentStrings.errorLecturerNotLoggedIn,
        ) {
            button(className = "btn btn-primary min-h-11") {
                onClick { session.requestLogin() }
                +currentStrings.logIn
            }
        }

        inviteToken != null -> InviteLinkCard(session, inviteToken, user.email, onInviteDone)

        else -> content()
    }
}

@Composable
private fun IComponent.InviteLinkCard(
    session: SessionModel,
    token: String,
    accountEmail: String,
    onInviteDone: () -> Unit,
) {
    val currentStrings by strings
    val scope = rememberCoroutineScope()
    val model = remember(token) {
        buildLecturerInviteModel(scope, token) { result ->
            session.markLecturer()
            session.showMessage(currentStrings.lecturerInviteLinked(result.email))
            onInviteDone()
        }
    }
    GateCard(title = currentStrings.lecturerInviteTitle, text = currentStrings.lecturerInviteLinkText(accountEmail)) {
        (model.state as? LecturerInviteState.Failed)?.let { failed ->
            div(className = "alert alert-error") { +failed.message }
        }
        val linking = model.state == LecturerInviteState.Linking
        button(className = "btn btn-primary min-h-11") {
            if (linking) attribute("disabled", "disabled")
            onClick { model.link() }
            if (linking) span(className = "loading loading-spinner loading-sm")
            +currentStrings.lecturerInviteLinkButton
        }
    }
}

@Composable
private fun IComponent.GateCard(title: String, text: String, actions: @Composable IComponent.() -> Unit) {
    div(className = "card bg-base-100 shadow-sm border border-base-200 max-w-xl") {
        div(className = "card-body gap-4") {
            h2(className = "card-title") { +title }
            p(className = "text-base-content/80") { +text }
            div(className = "flex flex-col gap-3 items-start") { actions() }
        }
    }
}

@Composable
private fun <T> IComponent.LoadStateView(
    state: LecturerLoadState<T>,
    onRetry: () -> Unit,
    content: @Composable IComponent.(T) -> Unit,
) {
    val currentStrings by strings
    when (state) {
        is LecturerLoadState.Loading -> div(className = "flex justify-center py-12") {
            span(className = "loading loading-spinner loading-lg text-primary")
        }
        is LecturerLoadState.Failed -> div(className = "alert alert-error") {
            span(className = "icon-[heroicons--exclamation-circle] size-6")
            span { +state.message }
            // Bez přístupu nemá opakování smysl; výpadek spojení ano.
            if (state.error == null) {
                button(className = "btn btn-sm min-h-11") {
                    onClick { onRetry() }
                    +currentStrings.retry
                }
            }
        }
        is LecturerLoadState.Loaded -> content(state.data)
    }
}

// --- Přehled ---

@Composable
private fun IComponent.EventCard(item: LecturerEventListItem, onClick: () -> Unit) {
    val currentStrings by strings
    div(className = "card bg-base-100 shadow-sm border border-base-200 hover:shadow-md transition-shadow cursor-pointer") {
        onClick { onClick() }
        div(className = "card-body p-4 sm:p-5 gap-2") {
            div(className = "flex flex-wrap items-center gap-2") {
                span(className = "badge badge-primary badge-outline") { +lecturerKindLabel(item.kind, currentStrings) }
                if (item.isCancelled) span(className = "badge badge-error") { +currentStrings.lecturerCancelled }
                else if (item.isPast) span(className = "badge badge-ghost") { +currentStrings.badgePast }
            }
            div(className = "font-bold text-base sm:text-lg text-base-content") { +item.title }
            div(className = "flex items-center gap-2 text-sm text-base-content/70") {
                span(className = "icon-[heroicons--calendar] size-4 shrink-0")
                span { +lecturerWhenLabel(item, currentStrings) }
            }
            div(className = "flex flex-wrap gap-x-4 gap-y-1 text-sm text-base-content/70") {
                span(className = "flex items-center gap-1") {
                    span(className = "icon-[heroicons--user-group] size-4")
                    +currentStrings.lecturerOccupancy(item.occupiedSpots, item.capacity)
                }
                if (item.waitlistCount > 0) span { +currentStrings.lecturerWaitlistCount(item.waitlistCount) }
                item.lessonCount?.let { span { +currentStrings.lecturerLessonCount(it) } }
            }
        }
    }
}

// --- Detaily ---

@Composable
private fun IComponent.LessonDetail(lesson: LecturerLessonDetail, onOpenCourse: (Uuid) -> Unit) {
    val currentStrings by strings
    div(className = "flex flex-col gap-2") {
        div(className = "flex flex-wrap items-center gap-2") {
            h1(className = "text-2xl sm:text-3xl font-bold text-base-content") { +lesson.title }
            if (lesson.isCancelled) span(className = "badge badge-error") { +currentStrings.lecturerCancelled }
        }
        div(className = "flex items-center gap-2 text-base-content/70") {
            span(className = "icon-[heroicons--calendar] size-5")
            +lecturerTermLabel(lesson.startDateTime, lesson.endDateTime)
        }
        val seriesId = lesson.seriesId
        val seriesTitle = lesson.seriesTitle
        if (seriesId != null && seriesTitle != null) {
            div(className = "flex flex-wrap items-center gap-2 text-sm text-base-content/70") {
                span { +currentStrings.lecturerPartOfCourse(seriesTitle) }
                if (lesson.canOpenSeries) {
                    button(className = "btn btn-link btn-sm px-0 min-h-11") {
                        onClick { onOpenCourse(seriesId) }
                        +currentStrings.lecturerOpenCourse
                    }
                }
            }
        }
        div(className = "text-sm text-base-content/70") {
            +currentStrings.lecturerOccupancy(lesson.occupiedSpots, lesson.capacity)
        }
    }

    ParticipantSection(currentStrings.lecturerParticipants, lesson.participants, lesson.customFields, showEmpty = true)
    ParticipantSection(currentStrings.lecturerOptedOut, lesson.optedOut, lesson.customFields)
    ParticipantSection(currentStrings.lecturerWaitlist, lesson.waitlist, lesson.customFields)
}

@Composable
private fun IComponent.CourseDetail(course: LecturerCourseDetail, onOpenLesson: (Uuid) -> Unit) {
    val currentStrings by strings
    div(className = "flex flex-col gap-2") {
        div(className = "flex flex-wrap items-center gap-2") {
            h1(className = "text-2xl sm:text-3xl font-bold text-base-content") { +course.title }
            if (course.isCancelled) span(className = "badge badge-error") { +currentStrings.lecturerCancelled }
        }
        div(className = "flex items-center gap-2 text-base-content/70") {
            span(className = "icon-[heroicons--calendar] size-5")
            +"${course.startDate.humanReadable} – ${course.endDate.humanReadable}"
        }
        div(className = "text-sm text-base-content/70") {
            +currentStrings.lecturerOccupancy(course.occupiedSpots, course.capacity)
        }
    }

    if (course.lessons.isNotEmpty()) div(className = "card bg-base-100 shadow-sm border border-base-200") {
        div(className = "card-body p-4 sm:p-5 gap-2") {
            h2(className = "card-title text-lg") { +currentStrings.lecturerCourseLessons }
            div(className = "flex flex-col divide-y divide-base-200") {
                course.lessons.forEach { lesson ->
                    div(className = "flex flex-wrap items-center justify-between gap-2 py-2 min-h-11 cursor-pointer hover:text-primary") {
                        onClick { onOpenLesson(lesson.id) }
                        span(className = if (lesson.isCancelled) "line-through text-base-content/50" else "font-medium") {
                            +lecturerTermLabel(lesson.startDateTime, lesson.endDateTime)
                        }
                        div(className = "flex flex-wrap items-center gap-3 text-sm text-base-content/70") {
                            if (lesson.isCancelled) span(className = "badge badge-error badge-sm") { +currentStrings.lecturerCancelled }
                            else {
                                span { +currentStrings.lecturerOccupancy(lesson.occupiedSpots, lesson.capacity) }
                                if (lesson.optedOutCount > 0) span { +currentStrings.lecturerOptedOutCount(lesson.optedOutCount) }
                            }
                            span(className = "icon-[heroicons--chevron-right] size-4")
                        }
                    }
                }
            }
        }
    }

    ParticipantSection(currentStrings.lecturerParticipants, course.participants, course.customFields, showEmpty = true)
    ParticipantSection(currentStrings.lecturerWaitlist, course.waitlist, course.customFields)
}

@Composable
private fun IComponent.ParticipantSection(
    title: String,
    participants: List<LecturerParticipant>,
    customFields: List<CustomFieldDefinition>,
    showEmpty: Boolean = false,
) {
    val currentStrings by strings
    if (participants.isEmpty() && !showEmpty) return
    div(className = "flex flex-col gap-3") {
        h2(className = "text-lg font-bold text-base-content") {
            +title
            if (participants.isNotEmpty()) {
                span(className = "ml-2 font-normal text-base-content/60") {
                    +"(${currentStrings.lecturerSeats(seatTotal(participants))})"
                }
            }
        }
        if (participants.isEmpty()) {
            p(className = "text-base-content/60") { +currentStrings.lecturerNoParticipants }
        } else {
            participants.forEach { ParticipantCard(it, customFields) }
        }
    }
}

@Composable
private fun IComponent.ParticipantCard(participant: LecturerParticipant, customFields: List<CustomFieldDefinition>) {
    val currentStrings by strings
    div(className = "card bg-base-100 shadow-sm border border-base-200") {
        div(className = "card-body p-4 gap-3") {
            div(className = "flex flex-wrap items-start justify-between gap-2") {
                div(className = "flex flex-col gap-1 min-w-0") {
                    div(className = "flex flex-wrap items-center gap-2") {
                        span(className = "font-bold text-base-content") { +participant.contactName }
                        if (participant.fromSeries) {
                            span(className = "badge badge-ghost badge-sm") { +currentStrings.lecturerFromCourse }
                        }
                    }
                    span(className = "text-sm text-base-content/70") { +currentStrings.lecturerSeats(participant.seatCount) }
                }
                StatusBadge(lecturerParticipantBadge(participant))
            }
            div(className = "flex flex-wrap gap-x-4 gap-y-1 text-sm") {
                a(href = "mailto:${participant.contactEmail}", className = "link link-hover flex items-center gap-1 break-all min-h-11 sm:min-h-0") {
                    span(className = "icon-[heroicons--envelope] size-4 shrink-0")
                    +participant.contactEmail
                }
                participant.contactPhone?.takeIf { it.isNotBlank() }?.let { phone ->
                    a(href = "tel:$phone", className = "link link-hover flex items-center gap-1 min-h-11 sm:min-h-0") {
                        span(className = "icon-[heroicons--phone] size-4 shrink-0")
                        +phone
                    }
                }
            }
            if (customFields.isNotEmpty()) {
                div(className = "border-t border-base-200 pt-3") {
                    CustomFieldsDisplay(customFields, participant.customValues)
                }
            }
        }
    }
}
