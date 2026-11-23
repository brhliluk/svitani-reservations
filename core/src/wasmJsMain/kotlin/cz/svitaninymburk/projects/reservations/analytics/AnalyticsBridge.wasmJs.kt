package cz.svitaninymburk.projects.reservations.analytics

@JsFun("() => globalThis.svitaniAnalytics != null")
private external fun hasAnalyticsJs(): Boolean

@JsFun("() => globalThis.svitaniAnalytics.consent()")
private external fun storedConsentJs(): String?

@JsFun("(granted) => globalThis.svitaniAnalytics.setConsent(granted)")
private external fun setConsentJs(granted: Boolean)

@JsFun("(path) => globalThis.svitaniAnalytics.pageView(path)")
private external fun pageViewJs(path: String)

@JsFun("(name, paramsJson) => globalThis.svitaniAnalytics.event(name, paramsJson)")
private external fun eventJs(name: String, paramsJson: String)

actual fun platformAnalyticsBridge(): AnalyticsBridge? {
    if (!hasAnalyticsJs()) return null
    return object : AnalyticsBridge {
        override fun storedConsent(): Boolean? = when (storedConsentJs()) {
            "granted" -> true
            "denied" -> false
            else -> null
        }

        override fun storeConsent(granted: Boolean) = setConsentJs(granted)

        override fun pageView(path: String) = pageViewJs(path)

        override fun event(name: String, paramsJson: String) = eventJs(name, paramsJson)
    }
}
