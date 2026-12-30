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

    /** The official Reddit app and third-party Reddit apps. */
    val REDDIT_APPS = setOf(
        "com.reddit.frontpage",
        "ml.docilealligator.infinityforreddit",
        "ml.docilealligator.infinityforreddit.plus",
        "com.rubenmayayo.reddit",
        "org.quantumbadger.redreader",
        "com.laurencedawson.reddit_sync",
        "com.laurencedawson.reddit_sync.pro",
        "com.laurencedawson.reddit_sync.dev",
        "free.reddit.news",
        "reddit.news",
        "o.o.joey",
        "me.ccrama.redditslide",
        "me.edgan.redditslide",
        "com.andrewshu.android.reddit",
        "com.andrewshu.android.redditdonation",
        "com.onelouder.baconreader",
        "com.onelouder.baconreader.premium",
    )

    /** X (Twitter) and X Lite. */
    val TWITTER_APPS = setOf("com.twitter.android", "com.twitter.android.lite")

    /** Live2D model viewer apps. */
    val LIVE2D_APPS = setOf("com.pavostudio.live2dviewerex")

    enum class Reason { OTHER_BROWSER, REDDIT, TWITTER, LIVE2D }

    /** Why [pkg] is blocked, or null if it isn't. */
    fun blockReason(
        pkg: String,
        detectedBrowsers: Set<String>,
        ownPackage: String,
        onlyChrome: Boolean = true,
        blockReddit: Boolean = false,
        blockTwitter: Boolean = false,
        blockLive2d: Boolean = false,
    ): Reason? = when {
        pkg == ownPackage -> null
        blockReddit && pkg in REDDIT_APPS -> Reason.REDDIT
        blockTwitter && pkg in TWITTER_APPS -> Reason.TWITTER
        blockLive2d && pkg in LIVE2D_APPS -> Reason.LIVE2D
        onlyChrome && pkg !in CHROME && (pkg in detectedBrowsers || pkg in KNOWN_BROWSERS) ->
            Reason.OTHER_BROWSER
        else -> null
    }

    fun isBlocked(pkg: String, detectedBrowsers: Set<String>, ownPackage: String): Boolean =
        blockReason(pkg, detectedBrowsers, ownPackage) != null
}
