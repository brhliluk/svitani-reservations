package cz.svitaninymburk.projects.reservations.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import cz.svitaninymburk.projects.reservations.analytics.Analytics
import cz.svitaninymburk.projects.reservations.i18n.strings
import dev.kilua.core.IComponent
import dev.kilua.html.a
import dev.kilua.html.button
import dev.kilua.html.div
import dev.kilua.html.p

/**
 * Lišta se souhlasem s cookies. Jeden souhlas pokrývá analytiku i měření reklam
 * (konverze do Google Ads). Dokud se návštěvník nerozhodne, nic od Googlu se nenačte.
 * Odmítnutí je stejně snadné jako souhlas — tlačítka mají stejnou váhu, jak to po
 * webech chce ÚOOÚ.
 */
@Composable
fun IComponent.ConsentBanner() {
    if (!Analytics.needsConsentDecision) return
    val currentStrings by strings

    div(className = "fixed inset-x-0 bottom-0 z-[150] p-4 pointer-events-none") {
        div(className = "max-w-3xl mx-auto card bg-base-100 shadow-xl border border-base-300 pointer-events-auto") {
            div(className = "card-body p-4 gap-3 sm:flex-row sm:items-center") {
                p(className = "text-sm text-base-content/80 flex-1") {
                    +currentStrings.cookieBannerText
                    +" "
                    a(href = "/privacy", className = "link") { +currentStrings.cookieBannerMore }
                }
                div(className = "flex gap-2 shrink-0") {
                    button(className = "btn btn-sm btn-primary flex-1 sm:flex-none") {
                        +currentStrings.cookieBannerReject
                        onClick { Analytics.setConsent(false) }
                    }
                    button(className = "btn btn-sm btn-primary flex-1 sm:flex-none") {
                        +currentStrings.cookieBannerAccept
                        onClick { Analytics.setConsent(true) }
                    }
                }
            }
        }
    }
}
