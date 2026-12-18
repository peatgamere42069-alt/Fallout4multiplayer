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

    @Test fun ordinaryAppsAndImageGuardAreNotBlocked() {
        assertFalse(BrowserPolicy.isBlocked("com.valvesoftware.android.steam.community", detected, own))
        assertFalse(BrowserPolicy.isBlocked("com.google.android.youtube", detected, own))
        assertFalse(BrowserPolicy.isBlocked(own, detected + own, own))
    }
}
