package com.imageguard.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserPolicyTest {
    private val own = "com.imageguard.app"
    private val detected = setOf("com.android.chrome", "com.sec.android.app.sbrowser", "com.example.newbrowser")

    @Test fun chromeIsAllowed() {
        for (p in BrowserPolicy.CHROME) assertFalse(p, BrowserPolicy.isBlocked(p, detected + p, own))
    }

    @Test fun otherBrowsersAreBlocked() {
        assertTrue(BrowserPolicy.isBlocked("com.sec.android.app.sbrowser", detected, own))
        assertTrue(BrowserPolicy.isBlocked("com.example.newbrowser", detected, own))
        // Known browsers are blocked even if Android didn't report them as browsers.
        assertTrue(BrowserPolicy.isBlocked("com.opera.gx", emptySet(), own))
        assertTrue(BrowserPolicy.isBlocked("com.opera.browser", emptySet(), own))
        assertTrue(BrowserPolicy.isBlocked("org.torproject.torbrowser", emptySet(), own))
    }

    @Test fun redditAppsBlockedOnlyWhenEnabled() {
        for (p in listOf("com.reddit.frontpage", "ml.docilealligator.infinityforreddit", "org.quantumbadger.redreader")) {
            assertTrue(p, BrowserPolicy.blockReason(p, detected, own, onlyChrome = false, blockReddit = true)
                == BrowserPolicy.Reason.REDDIT)
            assertTrue(p, BrowserPolicy.blockReason(p, detected, own, onlyChrome = true, blockReddit = false) == null)
        }
        // Reddit blocking alone doesn't block other browsers, and Chrome-only alone doesn't block Reddit.
        assertTrue(BrowserPolicy.blockReason("com.opera.gx", detected, own, onlyChrome = false, blockReddit = true) == null)
        assertTrue(BrowserPolicy.blockReason("com.opera.gx", detected, own, onlyChrome = true, blockReddit = false)
            == BrowserPolicy.Reason.OTHER_BROWSER)
    }

    @Test fun twitterAppsBlockedOnlyWhenEnabled() {
        for (p in BrowserPolicy.TWITTER_APPS) {
            assertTrue(p, BrowserPolicy.blockReason(p, detected, own, onlyChrome = false, blockTwitter = true)
                == BrowserPolicy.Reason.TWITTER)
            assertTrue(p, BrowserPolicy.blockReason(p, detected, own, onlyChrome = true, blockReddit = true) == null)
        }
        assertTrue(BrowserPolicy.blockReason("com.reddit.frontpage", detected, own, onlyChrome = false,
            blockTwitter = true) == null)
    }

    @Test fun live2dAppBlockedOnlyWhenEnabled() {
        val p = "com.pavostudio.live2dviewerex"
        assertTrue(BrowserPolicy.blockReason(p, detected, own, onlyChrome = false, blockLive2d = true)
            == BrowserPolicy.Reason.LIVE2D)
        assertTrue(BrowserPolicy.blockReason(p, detected, own, onlyChrome = true) == null)
    }

    @Test fun ordinaryAppsAndImageGuardAreNotBlocked() {
        assertFalse(BrowserPolicy.isBlocked("com.valvesoftware.android.steam.community", detected, own))
        assertFalse(BrowserPolicy.isBlocked("com.google.android.youtube", detected, own))
        assertFalse(BrowserPolicy.isBlocked(own, detected + own, own))
    }
}
