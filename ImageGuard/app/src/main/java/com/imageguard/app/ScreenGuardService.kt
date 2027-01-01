package com.imageguard.app

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.TextView
import androidx.annotation.RequiresApi
import java.util.concurrent.Executors
import kotlin.math.min

/**
 * Checks what is on screen for nudity and covers it with a black screen.
 *
 * Uses the accessibility screenshot API (Android 11+). Screenshots are scored on the phone
 * with the same model as the photo scan and are never saved or sent anywhere.
 * Touches pass through the cover, so the user can scroll away or go back.
 */
class ScreenGuardService : AccessibilityService() {

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var store: Store
    private var cover: View? = null
    private var busy = false
    private var changed = true
    private var lastCheck = 0L

    private val tick = object : Runnable {
        override fun run() {
            try {
                maybeCheck()
            } catch (t: Throwable) {
                busy = false
            }
            main.postDelayed(this, TICK_MS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        store = Store.get(this)
        running = true
        main.removeCallbacks(tick)
        main.post(tick)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != packageName) changed = true
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        running = false
        main.removeCallbacksAndMessages(null)
        hideCover()
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun maybeCheck() {
        if (busy) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !store.screenGuard) {
            hideCover()
            return
        }
        if (!getSystemService(PowerManager::class.java).isInteractive) return
        val now = SystemClock.uptimeMillis()
        val interval = if (changed) activeInterval() else IDLE_INTERVAL_MS
        if (now - lastCheck < interval) return

        val root = try {
            rootInActiveWindow
        } catch (t: Throwable) {
            null
        }
        val pkg = root?.packageName?.toString()
        val wasChanged = changed
        changed = false
        lastCheck = now
        if (pkg == packageName || (pkg != null && isExcluded(root, pkg))) {
            hideCover()
            return
        }

        busy = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && root != null) {
            // Android 14+: screenshot only the app's window, so our own cover isn't in it.
            val covered = cover != null
            takeScreenshotOfWindow(root.windowId, worker, callback(covered))
        } else if (cover != null) {
            // Older Android: the cover would be in the screenshot, so only look again after the
            // app changed (scrolled, new page), lifting the cover for a moment to do it.
            if (!wasChanged) {
                busy = false
                return
            }
            hideCover()
            main.postDelayed({ screenshotDisplay(true) }, 150)
        } else {
            screenshotDisplay(false)
        }
    }

    private fun activeInterval(): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 700L else 1_100L

    @RequiresApi(Build.VERSION_CODES.R)
    private fun screenshotDisplay(wasCovered: Boolean) {
        try {
            takeScreenshot(android.view.Display.DEFAULT_DISPLAY, worker, callback(wasCovered))
        } catch (t: Throwable) {
            busy = false
        }
    }

    private fun isExcluded(root: AccessibilityNodeInfo?, pkg: String): Boolean {
        if (pkg in ScreenPolicy.EXCLUDED_APPS) return true
        if (pkg !in BrowserPolicy.CHROME || root == null) return false
        return try {
            val bar = root.findAccessibilityNodeInfosByViewId("$pkg:id/url_bar").firstOrNull()
            val text = bar?.text?.toString()
            text != null && ScreenPolicy.isExcludedUrl(text)
        } catch (t: Throwable) {
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun callback(wasCovered: Boolean) = object : TakeScreenshotCallback {
        override fun onSuccess(result: ScreenshotResult) {
            val score = try {
                score(result)
            } catch (t: Throwable) {
                null
            }
            main.post {
                busy = false
                if (score != null) apply(score, wasCovered)
            }
        }

        override fun onFailure(errorCode: Int) {
            main.post { busy = false }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun score(result: ScreenshotResult): Float? {
        val buffer = result.hardwareBuffer
        try {
            val hw = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace) ?: return null
            val soft = hw.copy(Bitmap.Config.ARGB_8888, false)
            hw.recycle()
            if (soft == null || soft.width < 16 || soft.height < 16) return null
            val scale = SCAN_SIDE.toFloat() / min(soft.width, soft.height)
            val small = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    soft, (soft.width * scale).toInt().coerceAtLeast(1),
                    (soft.height * scale).toInt().coerceAtLeast(1), true,
                )
            } else {
                soft
            }
            if (small !== soft) soft.recycle()
            try {
                val classifier = NsfwClassifier.get(this)
                return ScreenPolicy.tiles(small.width, small.height).maxOfOrNull { t ->
                    val tile = Bitmap.createBitmap(small, t.x, t.y, t.size, t.size)
                    try {
                        classifier.score(tile)
                    } finally {
                        if (tile !== small) tile.recycle()
                    }
                }
            } finally {
                small.recycle()
            }
        } finally {
            buffer.close()
        }
    }

    private fun apply(score: Float, wasCovered: Boolean) {
        if (!store.screenGuard) {
            hideCover()
            return
        }
        if (ScreenPolicy.shouldCover(score, store.threshold, wasCovered)) showCover() else hideCover()
    }

    private fun showCover() {
        if (cover != null) return
        val view = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(
                TextView(context).apply {
                    setText(R.string.screen_cover_text)
                    setTextColor(Color.WHITE)
                    textSize = 18f
                    gravity = Gravity.CENTER
                    setPadding(64, 64, 64, 64)
                },
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER,
                ),
            )
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        )
        try {
            getSystemService(WindowManager::class.java).addView(view, lp)
            cover = view
        } catch (t: Throwable) {
            cover = null
        }
    }

    private fun hideCover() {
        val v = cover ?: return
        cover = null
        try {
            getSystemService(WindowManager::class.java).removeView(v)
        } catch (t: Throwable) {
        }
    }

    companion object {
        private const val TICK_MS = 250L
        private const val IDLE_INTERVAL_MS = 2_500L
        private const val SCAN_SIDE = 360

        @Volatile var running = false
            private set

        /** True if the user has turned ImageGuard on in Accessibility settings. */
        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val me = ComponentName(context, ScreenGuardService::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }

        val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    }
}
