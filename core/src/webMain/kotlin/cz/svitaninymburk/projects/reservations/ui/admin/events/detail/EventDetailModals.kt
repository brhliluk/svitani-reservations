package cz.svitaninymburk.projects.reservations.ui.admin.events.detail

import cz.svitaninymburk.projects.reservations.ui.util.ModalBackdrop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import cz.svitaninymburk.projects.reservations.event.CustomFieldDefinition
import cz.svitaninymburk.projects.reservations.event.EventInstance
import cz.svitaninymburk.projects.reservations.i18n.strings
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.AddLessonSubmission
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.CancellationRefundsDraft
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.LessonKind
import cz.svitaninymburk.projects.reservations.ui.util.AMOUNT_INPUT_LOCALE
import cz.svitaninymburk.projects.reservations.ui.util.formatAmount
import cz.svitaninymburk.projects.reservations.ui.util.ConfirmModal
import cz.svitaninymburk.projects.reservations.util.humanReadable
import dev.kilua.core.IComponent
import dev.kilua.form.InputType
import dev.kilua.form.check.checkBox
import dev.kilua.form.form
import dev.kilua.form.number.numeric
import dev.kilua.form.text.text
import dev.kilua.html.*
import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid

@Composable
fun IComponent.DeleteEventModal(
    isSeries: Boolean,
    reservationCount: Int,
    refundMoney: Boolean,
    onRefundMoneyChange: (Boolean) -> Unit,
    isLoading: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val currentStrings by strings

    ConfirmModal(
        title = currentStrings.confirmDeleteTitle,
        confirmLabel = if (isSeries) currentStrings.deleteSeriesLabel else currentStrings.deleteEventLabel,
        dismissLabel = currentStrings.modalBack,
        isLoading = isLoading,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        titleClassName = "text-error",
        confirmClassName = "btn-error",
    ) {
        p(className = "py-4") { +currentStrings.deleteEventImpact(reservationCount) }
        RefundToggle(refundMoney, onRefundMoneyChange, toggleClassName = "toggle-error")
    }
}

@Composable
fun IComponent.CancelEventModal(
    reservationCount: Int,
    isRunningCourse: Boolean,
    refundMoney: Boolean,
    onRefundMoneyChange: (Boolean) -> Unit,
    /** Jednotlivá akce nebo lekce: místo přepínače seznam lidí, komu vrátit. Kurz jako celek: false. */
    perPersonRefunds: Boolean,
    refunds: CancellationRefundsDraft?,
    onToggleRefund: (Uuid) -> Unit,
    isLoading: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val currentStrings by strings

    ConfirmModal(
        title = currentStrings.cancelEventConfirmTitle,
        confirmLabel = currentStrings.cancelEventLabel,
        dismissLabel = currentStrings.modalBack,
        isLoading = isLoading,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        titleClassName = "text-warning",
        confirmClassName = "btn-warning",
        confirmEnabled = !perPersonRefunds || refunds != null,
    ) {
        p(className = "py-4") {
            +if (isRunningCourse) currentStrings.cancelRunningCourseConfirmBody else currentStrings.cancelEventConfirmBody(reservationCount)
        }
        if (perPersonRefunds) CancellationRefundList(refunds, onToggleRefund)
        else RefundToggle(refundMoney, onRefundMoneyChange, toggleClassName = "toggle-warning")
    }
}

/**
 * Přeposlání mailu z historie. Potvrzuje se, protože jeden klik odešle zákazníkovi
 * skutečný e-mail a vrátit to nejde.
 */
@Composable
fun IComponent.ResendEmailModal(
    recipient: String,
    isLoading: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val currentStrings by strings

    ConfirmModal(
        title = currentStrings.auditResendConfirmTitle,
        confirmLabel = currentStrings.auditResendConfirm,
        dismissLabel = currentStrings.modalBack,
        isLoading = isLoading,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        confirmClassName = "btn-primary",
    ) {
        p(className = "pt-4") { +currentStrings.auditResendConfirmBody(recipient) }
        p(className = "pb-2 text-sm text-base-content/60") { +currentStrings.auditResendConfirmNote }
    }
}

@Composable
private fun IComponent.RefundToggle(
    refundMoney: Boolean,
    onRefundMoneyChange: (Boolean) -> Unit,
    toggleClassName: String,
) {
    val currentStrings by strings

    div(className = "form-control mt-2") {
        label(className = "label cursor-pointer justify-start gap-3") {
            checkBox(value = refundMoney, className = "toggle $toggleClassName") {
                onChange { onRefundMoneyChange(value) }
            }
            span(className = "label-text") { +currentStrings.refundOnCancelLabel }
        }
    }
}

@Composable
fun IComponent.CancelLessonModal(
    lesson: EventInstance,
    refunds: CancellationRefundsDraft?,
    onToggleRefund: (Uuid) -> Unit,
    isLoading: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val currentStrings by strings

    ConfirmModal(
        title = currentStrings.cancelLessonModalTitle,
        confirmLabel = currentStrings.cancelLessonButton,
        dismissLabel = currentStrings.cancel,
        isLoading = isLoading,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        confirmEnabled = refunds != null,
    ) {
        p(className = "py-4") {
            +currentStrings.cancelLessonModalBody(lesson.startDateTime.date.humanReadable)
        }
        CancellationRefundList(refunds, onToggleRefund)
    }
}

/**
 * Kdo přijde zrušením o místo a jestli mu vrátit kredit. Zaškrtávat jde jen ty,
 * u kterých je co vracet; ostatní jsou v seznamu, ať admin vidí všechny přihlášené.
 */
@Composable
private fun IComponent.CancellationRefundList(
    refunds: CancellationRefundsDraft?,
    onToggleRefund: (Uuid) -> Unit,
) {
    val currentStrings by strings

    if (refunds == null) {
        div(className = "flex justify-center py-2") { span(className = "loading loading-spinner loading-sm") }
        return
    }
    if (refunds.rows.isEmpty()) return

    div(className = "flex flex-col gap-1") {
        p(className = "font-medium") { +currentStrings.cancelRefundsHeading }
        p(className = "text-sm text-base-content/70 mb-1") { +currentStrings.cancelRefundsHint }
        refunds.rows.forEach { row ->
            val refundable = row.refundAmount > 0.0
            label(className = "flex items-center gap-3 py-1" + if (refundable) " cursor-pointer" else "") {
                checkBox(value = refunds.isRefunded(row), className = "checkbox checkbox-sm checkbox-warning") {
                    disabled(!refundable)
                    onChange { onToggleRefund(row.reservationId) }
                }
                span(className = "flex-1") {
                    +row.contactName
                    if (row.fromSeries) span(className = "badge badge-ghost badge-sm ml-2") { +currentStrings.cancelRefundCourseBadge }
                }
                span(className = if (refunds.isRefunded(row)) "font-medium" else "text-base-content/50") {
                    +if (refundable) formatAmount(row.refundAmount, currentStrings) else currentStrings.cancelRefundNothing
                }
            }
        }
        div(className = "flex justify-between font-semibold border-t border-base-300 pt-1 mt-1") {
            span { +currentStrings.cancelRefundsTotal }
            span { +formatAmount(refunds.totalRefund, currentStrings) }
        }
    }
}

@Composable
fun IComponent.AddLessonModal(
    lastLesson: EventInstance?,
    inheritedCustomFields: List<CustomFieldDefinition>,
    /** Obsazená místa kurzu — kolik lidí lekci kurzu dostane v ceně. */
    enrolledSeats: Int,
    /** Cena za lekci nastavená u kurzu — předvyplní cenu lekce mimo kurz. */
    courseLessonPrice: Double?,
    isSubmitting: Boolean,
    onSubmit: (AddLessonSubmission) -> Unit,
    onDismiss: () -> Unit,
) {
    val currentStrings by strings

    val form = remember(lastLesson, courseLessonPrice) { AddLessonFormModel(lastLesson, courseLessonPrice) }

    div(className = "modal modal-open") {
        div(className = "modal-box") {
            h3(className = "font-bold text-lg mb-4") { +currentStrings.addLessonModalTitle }
            div(className = "flex flex-col gap-3") {
                div(className = "form-control w-full") {
                    label(className = "label") { span(className = "label-text") { +currentStrings.addLessonDateLabel } }
                    text(value = form.date, type = InputType.Date, className = "input input-bordered w-full") { onInput { form.date = value ?: "" } }
                }
                div(className = "grid grid-cols-2 gap-3") {
                    div(className = "form-control w-full") {
                        label(className = "label") { span(className = "label-text") { +currentStrings.addLessonStartLabel } }
                        text(value = form.startTime, type = InputType.Time, className = "input input-bordered w-full") { onInput { form.startTime = value ?: "" } }
                    }
                    div(className = "form-control w-full") {
                        label(className = "label") { span(className = "label-text") { +currentStrings.addLessonEndLabel } }
                        text(value = form.endTime, type = InputType.Time, className = "input input-bordered w-full") { onInput { form.endTime = value ?: "" } }
                    }
                }
                div(className = "flex flex-col gap-2") {
                    span(className = "label-text font-semibold") { +currentStrings.addLessonKindQuestion }
                    LessonKindOption(
                        selected = form.kind == LessonKind.COURSE,
                        title = currentStrings.addLessonKindCourse,
                        hint = currentStrings.addLessonKindCourseHint(enrolledSeats),
                        onSelect = { form.kind = LessonKind.COURSE },
                    )
                    if (form.kind == LessonKind.COURSE) {
                        label(className = "label cursor-pointer justify-start gap-2 pl-4") {
                            checkBox(value = form.isDropIn, className = "checkbox checkbox-sm") { onClick { form.isDropIn = this.value } }
                            span(className = "label-text") { +currentStrings.addLessonDropInLabel }
                        }
                    }
                    LessonKindOption(
                        selected = form.kind == LessonKind.OUTSIDE_COURSE,
                        title = currentStrings.addLessonKindOutside,
                        hint = currentStrings.addLessonKindOutsideHint,
                        onSelect = { form.kind = LessonKind.OUTSIDE_COURSE },
                    )
                    if (form.kind == LessonKind.OUTSIDE_COURSE) {
                        div(className = "form-control w-full pl-4") {
                            label(className = "label") { span(className = "label-text") { +currentStrings.addLessonExtraPriceLabel } }
                            div(className = "relative flex items-center") {
                                numeric(
                                    value = form.extraPrice, min = 0, decimals = 0, locale = AMOUNT_INPUT_LOCALE,
                                    className = "input input-bordered w-full pr-12",
                                ) {
                                    onInput { form.extraPrice = value }
                                    onChange { form.extraPrice = value }
                                }
                                span(className = "absolute right-4 text-base-content/50 font-medium") { +currentStrings.currency }
                            }
                        }
                    }
                }
                if (inheritedCustomFields.isNotEmpty()) {
                    div(className = "alert alert-info text-sm flex flex-col items-start gap-1") {
                        span { +currentStrings.addLessonInheritedFieldsNote }
                        ul(className = "list-disc list-inside") {
                            inheritedCustomFields.forEach { field ->
                                li { +field.label }
                            }
                        }
                    }
                }
            }
            div(className = "modal-action") {
                button(className = "btn") { disabled(isSubmitting); onClick { onDismiss() }; +currentStrings.cancel }
                button(className = "btn btn-primary") {
                    disabled(isSubmitting)
                    onClick { onSubmit(form.submission()) }
                    if (isSubmitting) span(className = "loading loading-spinner loading-sm")
                    +currentStrings.addLessonButton
                }
            }
        }
        ModalBackdrop(enabled = !isSubmitting, onDismiss = onDismiss)
    }
}


/** Volba „pro koho je lekce“ — velká klikací karta, ať se na mobilu nedá minout. */
@Composable
private fun IComponent.LessonKindOption(selected: Boolean, title: String, hint: String, onSelect: () -> Unit) {
    div(
        className = if (selected) "rounded-box border-2 border-primary bg-primary/10 p-3 cursor-pointer"
        else "rounded-box border-2 border-base-300 p-3 cursor-pointer hover:border-base-content/30"
    ) {
        attribute("role", "radio")
        attribute("aria-checked", selected.toString())
        onClick { onSelect() }
        div(className = "flex items-center gap-2 font-medium") {
            if (selected) span(className = "icon-[heroicons--check-circle-solid] size-5 text-primary")
            else span(className = "size-5 rounded-full border-2 border-base-content/30")
            +title
        }
        p(className = "text-sm text-base-content/70 mt-1") { +hint }
    }
}

@Composable
fun IComponent.RevokeOptOutModal(
    participantName: String,
    isLoading: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val currentStrings by strings

    ConfirmModal(
        title = currentStrings.revokeOptOutConfirmTitle,
        confirmLabel = currentStrings.revokeOptOut,
        dismissLabel = currentStrings.modalBack,
        isLoading = isLoading,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        confirmClassName = "btn-primary",
    ) {
        p(className = "pt-4") { +currentStrings.revokeOptOutConfirmText(participantName) }
        p(className = "pb-4 text-sm text-base-content/70") { +currentStrings.revokeOptOutCreditNote }
    }
}

/**
 * Zrušení účasti z detailu lekce či akce. Zapsaného na kurz omluví z téhle lekce,
 * jinak zruší celou rezervaci. Zaškrtávátko přepíše uzávěrku storna — provoz tak
 * vrací peníze, když se ráno před lekcí stane něco, za co zákazník nemůže.
 */
@Composable
fun IComponent.CancelParticipationModal(
    participantName: String,
    isLessonOptOut: Boolean,
    refundAfterDeadline: Boolean,
    onRefundAfterDeadlineChange: (Boolean) -> Unit,
    isLoading: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val currentStrings by strings

    ConfirmModal(
        title = currentStrings.cancelParticipationTitle,
        confirmLabel = currentStrings.cancelParticipation,
        dismissLabel = currentStrings.modalBack,
        isLoading = isLoading,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        confirmClassName = "btn-error",
    ) {
        p(className = "py-4") {
            +if (isLessonOptOut) currentStrings.cancelParticipationLessonText(participantName)
            else currentStrings.cancelParticipationReservationText(participantName)
        }
        label(className = "label cursor-pointer justify-start gap-2") {
            checkBox(value = refundAfterDeadline, className = "checkbox checkbox-sm") {
                disabled(isLoading)
                onClick { onRefundAfterDeadlineChange(this.value) }
            }
            span(className = "label-text") { +currentStrings.cancelParticipationRefundLabel }
        }
        p(className = "pb-4 text-xs text-base-content/60 whitespace-normal") { +currentStrings.cancelParticipationRefundHint }
    }
}
