package com.imageguard.app

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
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
 * Uses the accessibility screenshot API (Android 11+). Each check scores every sizeable picture
 * on screen (found through the accessibility tree, e.g. images on a web page in Chrome) plus
 * overlapping square tiles of the whole screen, on the phone, with the same model as the photo
 * scan. Screenshots are never saved or sent anywhere. Touches pass through the cover, so the user
 * can scroll away or go back.
 */
class ScreenGuardService : AccessibilityService() {

    /** What the last check saw, shown in the app so problems can be diagnosed. */
    data class Status(val at: Long, val pkg: String?, val score: Float?, val error: Int?, val pictures: Int)

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var store: Store
    private var cover: View? = null
    private var busy = false
    private var changed = true
    private var lastCheck = 0L
    private var windowShotsFail = false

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
        val covered = cover != null
        val useWindow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            root != null && !windowShotsFail
        if (!useWindow && covered) {
            // The cover would be in a whole-screen screenshot, so only look again after the app
            // changed (scrolled, new page), lifting the cover for a moment to do it.
            if (!wasChanged) {
                busy = false
                return
            }
            hideCover()
        }
        val delayMs = if (!useWindow && covered) 150L else 0L
        main.postDelayed({
            worker.execute {
                try {
                    shoot(root, pkg, useWindow, covered)
                } catch (t: Throwable) {
                    main.post { busy = false }
                }
            }
        }, delayMs)
    }

    /** Runs on the worker thread. */
    private fun shoot(root: AccessibilityNodeInfo?, pkg: String?, useWindow: Boolean, wasCovered: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val pictures = root?.let { findPictures(it) } ?: emptyList()
        var offsetX = 0
        var offsetY = 0
        if (useWindow && root != null) {
            try {
                val r = Rect()
                root.window?.getBoundsInScreen(r)
                offsetX = r.left
                offsetY = r.top
            } catch (t: Throwable) {
            }
        }
        val cb = callback(pkg, pictures, offsetX, offsetY, wasCovered, useWindow)
        if (useWindow && root != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            takeScreenshotOfWindow(root.windowId, worker, cb)
        } else {
            takeScreenshot(Display.DEFAULT_DISPLAY, worker, cb)
        }
    }

    /** On-screen bounds of pictures in the app (web images in Chrome, ImageViews in apps). */
    private fun findPictures(root: AccessibilityNodeInfo): List<ScreenPolicy.Box> {
        val out = ArrayList<ScreenPolicy.Box>()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        var visited = 0
        val r = Rect()
        try {
            while (stack.isNotEmpty() && visited < MAX_NODES) {
                val n = stack.removeLast()
                visited++
                val cls = n.className?.toString() ?: ""
                if (cls.endsWith("Image") || cls.endsWith("ImageView") || cls.endsWith("VideoView")) {
                    n.getBoundsInScreen(r)
                    out.add(ScreenPolicy.Box(r.left, r.top, r.right, r.bottom))
                }
                for (i in 0 until n.childCount) n.getChild(i)?.let { stack.add(it) }
            }
        } catch (t: Throwable) {
        }
        return out
    }

    private fun activeInterval(): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 700L else 1_100L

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
    private fun callback(
        pkg: String?, pictures: List<ScreenPolicy.Box>, offsetX: Int, offsetY: Int,
        wasCovered: Boolean, fromWindow: Boolean,
    ) = object : TakeScreenshotCallback {
        override fun onSuccess(result: ScreenshotResult) {
            var count = 0
            val score = try {
                score(result, pictures, offsetX, offsetY) { count = it }
            } catch (t: Throwable) {
                null
            }
            lastStatus = Status(System.currentTimeMillis(), pkg, score, null, count)
            main.post {
                busy = false
                if (score != null) apply(score, wasCovered)
            }
        }

        override fun onFailure(errorCode: Int) {
            lastStatus = Status(System.currentTimeMillis(), pkg, null, errorCode, 0)
            main.post {
                busy = false
                // If screenshots of single windows don't work on this phone, use whole-screen ones.
                if (fromWindow && errorCode != ERROR_TAKE_SCREENSHOT_SECURE_WINDOW) windowShotsFail = true
                changed = true
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun score(
        result: ScreenshotResult, pictures: List<ScreenPolicy.Box>, offsetX: Int, offsetY: Int,
        onCount: (Int) -> Unit,
    ): Float? {
        val buffer = result.hardwareBuffer
        try {
            val hw = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace) ?: return null
            val soft = hw.copy(Bitmap.Config.ARGB_8888, false)
            hw.recycle()
            if (soft == null || soft.width < 16 || soft.height < 16) return null
            val classifier = NsfwClassifier.get(this)
            var best = 0f

            // 1. Each picture on screen, at full detail.
            val boxes = ScreenPolicy.cropBoxes(pictures, offsetX, offsetY, soft.width, soft.height)
            onCount(boxes.size)
            for (b in boxes) {
                val crop = Bitmap.createBitmap(soft, b.left, b.top, b.right - b.left, b.bottom - b.top)
                try {
                    best = maxOf(best, classifier.score(crop))
                } finally {
                    if (crop !== soft) crop.recycle()
                }
            }

            // 2. The whole screen, in overlapping squares (catches pictures the tree doesn't list).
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
                for (t in ScreenPolicy.tiles(small.width, small.height)) {
                    val tile = Bitmap.createBitmap(small, t.x, t.y, t.size, t.size)
                    try {
                        best = maxOf(best, classifier.score(tile))
                    } finally {
                        if (tile !== small) tile.recycle()
                    }
                }
            } finally {
                small.recycle()
            }
            return best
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
        private const val MAX_NODES = 2_000

        @Volatile var running = false
            private set

        @Volatile var lastStatus: Status? = null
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
