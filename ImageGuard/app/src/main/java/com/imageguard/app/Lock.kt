package com.imageguard.app

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * The lock: once on, protection can't be switched off and the app can't be uninstalled
 * (device admin) without an unlock code the user is never shown. The code can be requested
 * and is revealed after [UnlockPolicy.WAIT_MS], measured with network time so changing the
 * phone's clock doesn't help.
 */
object Lock {

    fun isLocked(context: Context) = Store.get(context).locked

    fun lock(context: Context) {
        val store = Store.get(context)
        store.unlockCode = UnlockPolicy.newCode()
        store.unlockRequestedAt = 0L
        store.autoProtect = true
        store.webFilter = true
        store.locked = true
    }

    /** Returns true if [input] was the right code. Unlocking also removes uninstall protection. */
    fun tryUnlock(context: Context, input: String): Boolean {
        val store = Store.get(context)
        if (!UnlockPolicy.matches(store.unlockCode, input)) return false
        store.locked = false
        store.unlockCode = null
        store.unlockRequestedAt = 0L
        try {
            dpm(context).removeActiveAdmin(adminComponent(context))
        } catch (e: Exception) {
        }
        return true
    }

    /** Starts the waiting period. Returns the (network) time of the request, or null if offline. */
    suspend fun requestCode(context: Context): Long? {
        val now = trustedNow() ?: return null
        Store.get(context).unlockRequestedAt = now
        return now
    }

    fun cancelRequest(context: Context) {
        Store.get(context).unlockRequestedAt = 0L
    }

    sealed class CodeStatus {
        object NotRequested : CodeStatus()
        data class Waiting(val revealAt: Long) : CodeStatus()
        data class Available(val code: String) : CodeStatus()
        object Offline : CodeStatus()
    }

    suspend fun codeStatus(context: Context): CodeStatus {
        val store = Store.get(context)
        val requested = store.unlockRequestedAt
        if (requested <= 0) return CodeStatus.NotRequested
        val now = trustedNow() ?: return CodeStatus.Offline
        return if (UnlockPolicy.canReveal(requested, now)) {
            CodeStatus.Available(store.unlockCode ?: "")
        } else {
            CodeStatus.Waiting(UnlockPolicy.revealAt(requested))
        }
    }

    /** Current time from the Date header of well-known HTTPS servers. */
    suspend fun trustedNow(): Long? = withContext(Dispatchers.IO) {
        for (url in TIME_URLS) {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.requestMethod = "HEAD"
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                conn.instanceFollowRedirects = false
                try {
                    conn.responseCode
                    val date = conn.date
                    if (date > 0) return@withContext date
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                // try the next server
            }
        }
        null
    }

    // ---- uninstall protection (device admin) ----

    fun adminComponent(context: Context) = ComponentName(context, AdminReceiver::class.java)

    private fun dpm(context: Context) =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    fun isAdminActive(context: Context) = dpm(context).isAdminActive(adminComponent(context))

    fun adminRequestIntent(context: Context): Intent =
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent(context))
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                context.getString(R.string.admin_explanation)
            )

    // ---- tamper alerts ----

    fun notifyTampered(context: Context, messageRes: Int) {
        if (!Permissions.hasNotifications(context)) return
        GuardService.createChannels(context)
        val open = PendingIntent.getActivity(
            context, 2, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(context, GuardService.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(context.getString(R.string.tamper_title))
            .setContentText(context.getString(messageRes))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(messageRes)))
            .setContentIntent(open)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(messageRes, n)
    }

    fun clearTamper(context: Context, messageRes: Int) {
        context.getSystemService(NotificationManager::class.java).cancel(messageRes)
    }

    private val TIME_URLS = listOf(
        "https://www.google.com/generate_204",
        "https://www.cloudflare.com/",
        "https://www.apple.com/",
    )
}

/** Device admin, used only so Android refuses to uninstall ImageGuard while it is active. */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        context.getString(
            if (Lock.isLocked(context)) R.string.admin_disable_locked else R.string.admin_disable_unlocked
        )

    override fun onDisabled(context: Context, intent: Intent) {
        if (Lock.isLocked(context)) Lock.notifyTampered(context, R.string.tamper_admin)
    }

    override fun onEnabled(context: Context, intent: Intent) {
        Lock.clearTamper(context, R.string.tamper_admin)
    }
}
