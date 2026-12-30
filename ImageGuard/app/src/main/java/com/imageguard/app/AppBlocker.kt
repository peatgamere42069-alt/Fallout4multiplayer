package com.imageguard.app

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings

/**
 * "Only allow Chrome": watches which app is on screen (Usage access) and covers any other
 * browser with a blocking screen (Display over other apps lets it appear from the background).
 */
object AppBlocker {

    @Volatile private var browsers: Set<String> = emptySet()
    @Volatile private var browsersAt = 0L
    private var lastQuery = 0L
    private var foreground: String? = null
    @Volatile private var lastBlockAt = 0L

    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun canShowOverApps(context: Context) = Settings.canDrawOverlays(context)

    fun hasPermissions(context: Context) = hasUsageAccess(context) && canShowOverApps(context)

    fun usageAccessIntent(context: Context) =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))

    fun overlayIntent(context: Context) =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))

    /** Installed apps that can open any web address, i.e. browsers. */
    fun detectBrowsers(context: Context): Set<String> {
        val now = System.currentTimeMillis()
        if (now - browsersAt < 60_000 && browsers.isNotEmpty()) return browsers
        val pm = context.packageManager
        val found = HashSet<String>()
        for (url in listOf("https://example.com/", "http://example.org/page")) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
            val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            }
            list.mapTo(found) { it.activityInfo.packageName }
        }
        // Also catch known browsers that are installed but don't advertise themselves.
        for (pkg in BrowserPolicy.KNOWN_BROWSERS) {
            if (isInstalled(pm, pkg)) found += pkg
        }
        browsers = found
        browsersAt = now
        return found
    }

    /** Installed apps that are blocked with the current settings. */
    fun blockedApps(context: Context): List<String> {
        val store = Store.get(context)
        val pm = context.packageManager
        val candidates = detectBrowsers(context) +
            (BrowserPolicy.REDDIT_APPS + BrowserPolicy.TWITTER_APPS + BrowserPolicy.LIVE2D_APPS).filter { isInstalled(pm, it) }
        return candidates.filter {
            BrowserPolicy.blockReason(
                it, browsers, context.packageName, store.onlyChrome, store.blockRedditApp,
                store.blockTwitterApp, store.blockLive2d,
            ) != null
        }.sorted()
    }

    fun forgetBrowsers() {
        browsersAt = 0L
    }

    private fun isInstalled(pm: PackageManager, pkg: String): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, 0)
        }
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    fun label(context: Context, pkg: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }

    /** The app currently on screen, from recent usage events. */
    @Synchronized
    private fun currentForeground(context: Context): String? {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val from = if (lastQuery == 0L) now - 60_000 else lastQuery - 2_000
        val events = usm.queryEvents(from, now)
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            @Suppress("DEPRECATION")
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) foreground = e.packageName
        }
        lastQuery = now
        return foreground
    }

    /** Called about once a second by [GuardService]. */
    fun check(context: Context) {
        if (!hasUsageAccess(context)) return
        val fg = currentForeground(context) ?: return
        if (fg == context.packageName) return
        val store = Store.get(context)
        val reason = BrowserPolicy.blockReason(
            fg, if (store.onlyChrome) detectBrowsers(context) else emptySet(), context.packageName,
            store.onlyChrome, store.blockRedditApp, store.blockTwitterApp, store.blockLive2d,
        ) ?: return
        val now = System.currentTimeMillis()
        if (now - lastBlockAt < 1_500) return
        lastBlockAt = now
        block(context, fg, reason)
    }

    private fun block(context: Context, pkg: String, reason: BrowserPolicy.Reason) {
        if (!canShowOverApps(context)) {
            Lock.notifyTampered(context, R.string.tamper_browser_permission)
            return
        }
        try {
            context.startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            context.startActivity(
                Intent(context, BlockedActivity::class.java)
                    .putExtra(BlockedActivity.EXTRA_PACKAGE, pkg)
                    .putExtra(BlockedActivity.EXTRA_NOT_BROWSER, reason != BrowserPolicy.Reason.OTHER_BROWSER)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
        } catch (e: Exception) {
            // Background start refused; the next check tries again.
        }
    }
}
