package com.imageguard.app

/** Which apps count as "another browser" when only Chrome is allowed. Pure Kotlin, unit-tested. */
object BrowserPolicy {

    /** Google Chrome in all its release channels. */
    val CHROME = setOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary")

    /**
     * Browsers blocked even if they don't tell Android they can open any web address
     * (normally that's how browsers are detected).
     */
    val KNOWN_BROWSERS = setOf(
        "com.opera.gx", "com.opera.browser", "com.opera.browser.beta", "com.opera.mini.native",
        "com.opera.mini.native.beta", "com.opera.touch",
        "com.sec.android.app.sbrowser", "com.sec.android.app.sbrowser.beta",
        "org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix", "org.mozilla.focus",
        "org.mozilla.klar", "com.brave.browser", "com.brave.browser_beta", "com.brave.browser_nightly",
        "com.microsoft.emmx", "com.duckduckgo.mobile.android", "org.torproject.torbrowser",
        "org.torproject.torbrowser_alpha", "com.vivaldi.browser", "com.kiwibrowser.browser",
        "com.UCMobile.intl", "com.uc.browser.en", "mark.via.gp", "com.ecosia.android",
        "com.yandex.browser", "com.cloudmosa.puffinFree", "com.mi.globalbrowser",
        "com.huawei.browser", "org.bromite.bromite", "org.cromite.cromite", "us.spotco.fennec_dos",
        "io.github.forkmaintainers.iceraven", "org.ironfoxoss.ironfox", "com.stoutner.privacybrowser.standard",
    )

    fun isBlocked(pkg: String, detectedBrowsers: Set<String>, ownPackage: String): Boolean =
        pkg != ownPackage && pkg !in CHROME && (pkg in detectedBrowsers || pkg in KNOWN_BROWSERS)
}
