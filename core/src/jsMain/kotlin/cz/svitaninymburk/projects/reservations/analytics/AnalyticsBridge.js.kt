package cz.svitaninymburk.projects.reservations.analytics

actual fun platformAnalyticsBridge(): AnalyticsBridge? {
    val api: dynamic = js("globalThis.svitaniAnalytics")
    if (api == null || api == undefined) return null
    return object : AnalyticsBridge {
        override fun storedConsent(): Boolean? = when (api.consent() as String?) {
            "granted" -> true
            "denied" -> false
            else -> null
        }

        override fun storeConsent(granted: Boolean) {
            api.setConsent(granted)
        }

        override fun pageView(path: String) {
            api.pageView(path)
        }

        override fun event(name: String, paramsJson: String) {
            api.event(name, paramsJson)
        }
    }
}
