package com.imageguard.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateUtils
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.slider.Slider
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var store: Store
    private lateinit var statusText: TextView
    private lateinit var setupCard: MaterialCardView
    private lateinit var btnStorage: Button
    private lateinit var btnNotifications: Button
    private lateinit var btnBattery: Button
    private lateinit var switchAuto: MaterialSwitch
    private lateinit var thresholdLabel: TextView
    private lateinit var slider: Slider
    private lateinit var scanText: TextView
    private lateinit var scanProgress: LinearProgressIndicator
    private lateinit var btnScan: Button
    private lateinit var btnQuarantine: Button
    private lateinit var switchWeb: MaterialSwitch
    private lateinit var webStatus: TextView
    private lateinit var btnAlwaysOn: Button
    private lateinit var switchSteam: MaterialSwitch
    private lateinit var switchOnlyChrome: MaterialSwitch
    private lateinit var switchRedditApp: MaterialSwitch
    private lateinit var switchRedditWeb: MaterialSwitch
    private lateinit var switchTwitterApp: MaterialSwitch
    private lateinit var switchTwitterWeb: MaterialSwitch
    private lateinit var switchLive2d: MaterialSwitch
    private lateinit var switchAdultGames: MaterialSwitch
    private lateinit var switchScreen: MaterialSwitch
    private lateinit var screenStatus: TextView
    private lateinit var btnAccessibility: Button
    private lateinit var btnUsageAccess: Button
    private lateinit var btnOverlay: Button
    private lateinit var browserList: TextView
    private var updatingUi = false
    private lateinit var lockStatus: TextView
    private lateinit var lockBody: TextView
    private lateinit var lockChecklist: TextView
    private lateinit var btnAdmin: Button
    private lateinit var btnLock: Button
    private lateinit var btnUnlock: Button
    private var autoPrompted = false

    private val adminRequest =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }

    private val vpnRequest =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                store.webFilter = true
                WebFilterService.start(this)
            } else {
                Toast.makeText(this, R.string.vpn_denied, Toast.LENGTH_LONG).show()
            }
            refresh()
        }

    private val legacyStorageRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
    private val notificationRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = Store.get(this)
        GuardService.createChannels(this)

        statusText = findViewById(R.id.statusText)
        setupCard = findViewById(R.id.setupCard)
        btnStorage = findViewById(R.id.btnStorage)
        btnNotifications = findViewById(R.id.btnNotifications)
        btnBattery = findViewById(R.id.btnBattery)
        switchAuto = findViewById(R.id.switchAuto)
        switchScreen = findViewById(R.id.switchScreen)
        screenStatus = findViewById(R.id.screenStatus)
        btnAccessibility = findViewById(R.id.btnAccessibility)
        switchScreen.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            if (!checked && store.locked) {
                lockedToast()
                refresh()
                return@setOnCheckedChangeListener
            }
            if (checked && !ScreenGuardService.supported) {
                Toast.makeText(this, R.string.screen_status_unsupported, Toast.LENGTH_LONG).show()
                refresh()
                return@setOnCheckedChangeListener
            }
            store.screenGuard = checked
            if (checked && !ScreenGuardService.isEnabled(this)) openAccessibilitySettings()
            refresh()
        }
        btnAccessibility.setOnClickListener { openAccessibilitySettings() }
        thresholdLabel = findViewById(R.id.thresholdLabel)
        slider = findViewById(R.id.sliderThreshold)
        scanText = findViewById(R.id.scanText)
        scanProgress = findViewById(R.id.scanProgress)
        btnScan = findViewById(R.id.btnScan)
        btnQuarantine = findViewById(R.id.btnQuarantine)
        switchWeb = findViewById(R.id.switchWeb)
        webStatus = findViewById(R.id.webStatus)
        btnAlwaysOn = findViewById(R.id.btnAlwaysOn)
        switchSteam = findViewById(R.id.switchSteam)
        switchOnlyChrome = findViewById(R.id.switchOnlyChrome)
        btnUsageAccess = findViewById(R.id.btnUsageAccess)
        switchRedditApp = findViewById(R.id.switchRedditApp)
        switchRedditWeb = findViewById(R.id.switchRedditWeb)
        switchRedditApp.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            if (!checked && store.locked) {
                lockedToast()
                refresh()
                return@setOnCheckedChangeListener
            }
            if (checked && !AppBlocker.hasPermissions(this)) {
                Toast.makeText(this, R.string.only_chrome_needs_permissions, Toast.LENGTH_LONG).show()
                refresh()
                return@setOnCheckedChangeListener
            }
            store.blockRedditApp = checked
            GuardService.start(this)
            refresh()
        }
        switchRedditWeb.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            if (!checked && store.locked) {
                lockedToast()
                refresh()
                return@setOnCheckedChangeListener
            }
            store.blockRedditWeb = checked
        }
        switchTwitterApp = findViewById(R.id.switchTwitterApp)
        switchTwitterWeb = findViewById(R.id.switchTwitterWeb)
        switchTwitterApp.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            if (!checked && store.locked) {
                lockedToast()
                refresh()
                return@setOnCheckedChangeListener
            }
            if (checked && !AppBlocker.hasPermissions(this)) {
                Toast.makeText(this, R.string.only_chrome_needs_permissions, Toast.LENGTH_LONG).show()
                refresh()
                return@setOnCheckedChangeListener
            }
            store.blockTwitterApp = checked
            GuardService.start(this)
            refresh()
        }
        switchTwitterWeb.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            if (!checked && store.locked) {
                lockedToast()
                refresh()
                return@setOnCheckedChangeListener
            }
            store.blockTwitterWeb = checked
        }
        switchLive2d = findViewById(R.id.switchLive2d)
        switchAdultGames = findViewById(R.id.switchAdultGames)
        switchAdultGames.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            if (!checked && store.locked) {
                lockedToast()
                refresh()
                return@setOnCheckedChangeListener
            }
            store.blockAdultGames = checked
        }
        switchLive2d.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            if (!checked && store.locked) {
                lockedToast()
                refresh()
                return@setOnCheckedChangeListener
            }
            store.blockLive2d = checked
            if (checked && !AppBlocker.hasPermissions(this)) {
                Toast.makeText(this, R.string.only_chrome_needs_permissions, Toast.LENGTH_LONG).show()
            }
            GuardService.start(this)
            refresh()
        }
        btnOverlay = findViewById(R.id.btnOverlay)
        browserList = findViewById(R.id.browserList)
        switchOnlyChrome.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            if (!checked && store.locked) {
                lockedToast()
                refresh()
                return@setOnCheckedChangeListener
            }
            if (checked && !AppBlocker.hasPermissions(this)) {
                Toast.makeText(this, R.string.only_chrome_needs_permissions, Toast.LENGTH_LONG).show()
                refresh()
                return@setOnCheckedChangeListener
            }
            store.onlyChrome = checked
            GuardService.start(this) // starts the blocker, or lets the service stop if unneeded
            refresh()
        }
        btnUsageAccess.setOnClickListener {
            Toast.makeText(this, R.string.usage_access_hint, Toast.LENGTH_LONG).show()
            try {
                startActivity(AppBlocker.usageAccessIntent(this))
            } catch (e: ActivityNotFoundException) {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        }
        btnOverlay.setOnClickListener {
            try {
                startActivity(AppBlocker.overlayIntent(this))
            } catch (e: ActivityNotFoundException) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            }
        }
        switchSteam.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            if (!checked && store.locked) {
                lockedToast()
                refresh()
                return@setOnCheckedChangeListener
            }
            store.blockSteamCommunity = checked
        }

        switchWeb.setOnCheckedChangeListener { button, checked ->
            if (updatingUi) return@setOnCheckedChangeListener // ignore refresh() updates
            if (!checked && store.locked) {
                lockedToast()
                refresh()
                return@setOnCheckedChangeListener
            }
            if (checked) {
                val consent = VpnService.prepare(this)
                if (consent != null) {
                    vpnRequest.launch(consent)
                } else {
                    store.webFilter = true
                    WebFilterService.start(this)
                }
            } else {
                store.webFilter = false
                WebFilterService.stop(this)
            }
            // The service starts asynchronously; refresh shortly after.
            button.postDelayed({ refresh() }, 600)
        }
        btnAlwaysOn.setOnClickListener {
            Toast.makeText(this, R.string.always_on_hint, Toast.LENGTH_LONG).show()
            try {
                startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
            } catch (e: ActivityNotFoundException) {
                startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            }
        }

        btnStorage.setOnClickListener { requestStorage() }
        btnNotifications.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        btnBattery.setOnClickListener { requestBatteryExemption() }

        switchAuto.isChecked = store.autoProtect
        switchAuto.setOnCheckedChangeListener { button, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            if (!checked && store.locked) {
                lockedToast()
                refresh()
                return@setOnCheckedChangeListener
            }
            if (checked && !Permissions.hasStorage(this)) {
                button.isChecked = false
                Toast.makeText(this, R.string.need_storage, Toast.LENGTH_SHORT).show()
                return@setOnCheckedChangeListener
            }
            store.autoProtect = checked
            if (checked) {
                GuardService.start(this)
            } else if (!ScanState.progress.value.running) {
                GuardService.start(this, GuardService.ACTION_STOP)
            }
            refresh()
        }

        slider.value = snapToSlider(store.threshold)
        updateThresholdLabel(slider.value)
        slider.addOnChangeListener { s, value, fromUser ->
            val allowed = UnlockPolicy.allowedThreshold(store.locked, store.threshold, value / 100f)
            if (allowed != value / 100f) {
                if (fromUser) Toast.makeText(this, R.string.locked_threshold, Toast.LENGTH_SHORT).show()
                s.value = snapToSlider(allowed)
                return@addOnChangeListener
            }
            store.threshold = allowed
            updateThresholdLabel(value)
        }

        lockStatus = findViewById(R.id.lockStatus)
        lockBody = findViewById(R.id.lockBody)
        lockChecklist = findViewById(R.id.lockChecklist)
        btnAdmin = findViewById(R.id.btnAdmin)
        btnLock = findViewById(R.id.btnLock)
        btnUnlock = findViewById(R.id.btnUnlock)
        btnAdmin.setOnClickListener { adminRequest.launch(Lock.adminRequestIntent(this)) }
        btnLock.setOnClickListener { confirmLock() }
        btnUnlock.setOnClickListener { showUnlockDialog() }

        btnScan.setOnClickListener {
            if (ScanState.progress.value.running) {
                GuardService.start(this, GuardService.ACTION_CANCEL_SCAN)
            } else if (!Permissions.hasStorage(this)) {
                Toast.makeText(this, R.string.need_storage, Toast.LENGTH_SHORT).show()
            } else {
                GuardService.start(this, GuardService.ACTION_FULL_SCAN)
            }
        }
        btnQuarantine.setOnClickListener {
            startActivity(Intent(this, QuarantineActivity::class.java))
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ScanState.progress.collect { renderScan(it) }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    renderScreenStatus()
                    kotlinx.coroutines.delay(2_000)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
        // Make sure protection is running whenever the app is opened (e.g. after Samsung killed it).
        if ((store.autoProtect && Permissions.hasStorage(this)) || store.appBlocking) GuardService.start(this)
        if (store.webFilter && !WebFilterService.isRunning && VpnService.prepare(this) == null) {
            WebFilterService.start(this)
        }
        // While locked, ask (once per visit) to restore anything that was switched off.
        if (store.locked && !autoPrompted) {
            autoPrompted = true
            val consent = VpnService.prepare(this)
            when {
                consent != null -> vpnRequest.launch(consent)
                !Lock.isAdminActive(this) -> adminRequest.launch(Lock.adminRequestIntent(this))
                store.appBlocking && !AppBlocker.hasUsageAccess(this) ->
                    startActivity(AppBlocker.usageAccessIntent(this))
                store.appBlocking && !AppBlocker.canShowOverApps(this) ->
                    startActivity(AppBlocker.overlayIntent(this))
                store.screenGuard && ScreenGuardService.supported && !ScreenGuardService.isEnabled(this) ->
                    openAccessibilitySettings()
            }
        }
    }

    private fun refresh() {
        val storage = Permissions.hasStorage(this)
        val notifications = Permissions.hasNotifications(this)
        val battery = Permissions.ignoresBatteryOptimizations(this)

        btnStorage.visibility = if (storage) View.GONE else View.VISIBLE
        btnNotifications.visibility = if (notifications) View.GONE else View.VISIBLE
        btnBattery.visibility = if (battery) View.GONE else View.VISIBLE
        setupCard.visibility = if (storage && notifications && battery) View.GONE else View.VISIBLE

        statusText.setText(
            when {
                !storage -> R.string.status_needs_setup
                store.autoProtect -> R.string.status_protecting
                else -> R.string.status_off
            }
        )
        btnQuarantine.text = getString(R.string.btn_quarantine, store.quarantined().size)
        val webOn = store.webFilter
        updatingUi = true
        switchWeb.isChecked = webOn
        switchAuto.isChecked = store.autoProtect
        switchSteam.isChecked = store.blockSteamCommunity
        switchOnlyChrome.isChecked = store.onlyChrome
        switchRedditApp.isChecked = store.blockRedditApp
        switchRedditWeb.isChecked = store.blockRedditWeb
        switchTwitterApp.isChecked = store.blockTwitterApp
        switchTwitterWeb.isChecked = store.blockTwitterWeb
        switchLive2d.isChecked = store.blockLive2d
        switchAdultGames.isChecked = store.blockAdultGames
        switchScreen.isChecked = store.screenGuard
        updatingUi = false
        val screenEnabled = ScreenGuardService.isEnabled(this)
        renderScreenStatus()
        btnAccessibility.visibility =
            if (store.screenGuard && ScreenGuardService.supported && !screenEnabled) View.VISIBLE else View.GONE
        btnUsageAccess.visibility = if (AppBlocker.hasUsageAccess(this)) View.GONE else View.VISIBLE
        btnOverlay.visibility = if (AppBlocker.canShowOverApps(this)) View.GONE else View.VISIBLE
        AppBlocker.forgetBrowsers()
        val blocked = AppBlocker.blockedApps(this).map { AppBlocker.label(this, it) }
        browserList.text = if (blocked.isEmpty()) getString(R.string.browsers_none)
        else getString(R.string.browsers_blocked, blocked.joinToString(", "))
        renderLock(storage)
        webStatus.setText(if (webOn) R.string.web_on else R.string.web_off)
        btnAlwaysOn.visibility = if (webOn) View.VISIBLE else View.GONE
        renderScan(ScanState.progress.value)
    }

    private fun renderScan(p: ScanProgress) {
        if (p.running) {
            scanProgress.visibility = View.VISIBLE
            scanProgress.max = maxOf(p.total, 1)
            scanProgress.setProgressCompat(p.done, true)
            scanText.text = getString(R.string.scan_running, p.done, p.total, p.removed)
            btnScan.setText(R.string.btn_cancel_scan)
        } else {
            scanProgress.visibility = View.GONE
            btnScan.setText(R.string.btn_scan)
            scanText.text = when {
                p.total > 0 -> getString(R.string.scan_done, p.done, p.removed)
                store.lastFullScan > 0 -> getString(
                    R.string.scan_last,
                    DateUtils.getRelativeTimeSpanString(store.lastFullScan)
                )
                else -> getString(R.string.scan_never)
            }
            if (::btnQuarantine.isInitialized) {
                btnQuarantine.text = getString(R.string.btn_quarantine, store.quarantined().size)
            }
        }
    }

    private fun snapToSlider(threshold: Float): Float =
        (threshold * 100).roundToInt().coerceIn(30, 90).let { it - it % 5 }.toFloat()

    private fun renderScreenStatus() {
        screenStatus.visibility = if (store.screenGuard) View.VISIBLE else View.GONE
        if (!store.screenGuard) return
        val s = ScreenGuardService.lastStatus
        screenStatus.text = when {
            !ScreenGuardService.supported -> getString(R.string.screen_status_unsupported)
            !ScreenGuardService.isEnabled(this) -> getString(R.string.screen_status_needs_access)
            !ScreenGuardService.running -> getString(R.string.screen_status_not_running)
            s == null -> getString(R.string.screen_status_on)
            else -> {
                val app = s.pkg?.let { AppBlocker.label(this, it) } ?: getString(R.string.unknown)
                val ago = DateUtils.getRelativeTimeSpanString(
                    s.at, System.currentTimeMillis(), DateUtils.SECOND_IN_MILLIS
                ).toString()
                when {
                    s.score != null -> getString(
                        R.string.screen_status_last, app, ago, (s.score * 100).roundToInt(),
                        (store.threshold * 100).roundToInt(), s.pictures,
                    )
                    s.error == android.accessibilityservice.AccessibilityService
                        .ERROR_TAKE_SCREENSHOT_SECURE_WINDOW -> getString(R.string.screen_status_secure, app, ago)
                    else -> getString(R.string.screen_status_error, app, ago, s.error ?: -1)
                }
            }
        }
    }

    private fun openAccessibilitySettings() {
        Toast.makeText(this, R.string.screen_enable_hint, Toast.LENGTH_LONG).show()
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun lockedToast() =
        Toast.makeText(this, R.string.locked_toast, Toast.LENGTH_LONG).show()

    private fun renderLock(storage: Boolean) {
        val locked = store.locked
        val admin = Lock.isAdminActive(this)
        lockStatus.setText(if (locked) R.string.lock_on else R.string.lock_off)
        lockBody.setText(if (locked) R.string.lock_body_on else R.string.lock_body_off)
        val lines = mutableListOf(
            getString(if (admin) R.string.lock_check_admin_on else R.string.lock_check_admin_off),
            getString(
                if (WebFilterService.isRunning) R.string.lock_check_vpn_on else R.string.lock_check_vpn_off
            ),
            getString(
                if (WebFilterService.isAlwaysOnLockdown) R.string.lock_check_always_on
                else R.string.lock_check_always_on_off
            ),
        )
        if (!storage) lines += getString(R.string.lock_check_storage_off)
        lockChecklist.text = lines.joinToString("\n")
        btnAdmin.visibility = if (admin) View.GONE else View.VISIBLE
        btnLock.visibility = if (locked) View.GONE else View.VISIBLE
        btnUnlock.visibility = if (locked) View.VISIBLE else View.GONE
    }

    private fun confirmLock() {
        if (!Permissions.hasStorage(this)) {
            Toast.makeText(this, R.string.lock_need_storage, Toast.LENGTH_LONG).show()
            return
        }
        if (!Lock.isAdminActive(this)) {
            Toast.makeText(this, R.string.lock_need_admin, Toast.LENGTH_LONG).show()
            adminRequest.launch(Lock.adminRequestIntent(this))
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.lock_confirm_title)
            .setMessage(R.string.lock_confirm_body)
            .setPositiveButton(R.string.lock_confirm_yes) { _, _ ->
                Lock.lock(this)
                GuardService.start(this)
                val consent = VpnService.prepare(this)
                if (consent != null) vpnRequest.launch(consent) else WebFilterService.start(this)
                refresh()
                btnLock.postDelayed({ refresh() }, 800)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showUnlockDialog() {
        Toast.makeText(this, R.string.unlock_checking, Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val status = Lock.codeStatus(this@MainActivity)
            val message = when (status) {
                Lock.CodeStatus.NotRequested -> getString(R.string.unlock_not_requested)
                is Lock.CodeStatus.Waiting -> getString(
                    R.string.unlock_waiting,
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        .format(Date(status.revealAt))
                )
                is Lock.CodeStatus.Available -> getString(R.string.unlock_available, status.code)
                Lock.CodeStatus.Offline -> getString(R.string.unlock_offline)
            }
            val input = EditText(this@MainActivity).apply {
                setHint(R.string.unlock_hint)
                isSingleLine = true
            }
            val box = LinearLayout(this@MainActivity).apply {
                val pad = (20 * resources.displayMetrics.density).toInt()
                setPadding(pad, 0, pad, 0)
                addView(input, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ))
            }
            val builder = MaterialAlertDialogBuilder(this@MainActivity)
                .setTitle(R.string.unlock_title)
                .setMessage(message)
                .setView(box)
                .setPositiveButton(R.string.btn_do_unlock) { _, _ ->
                    if (Lock.tryUnlock(this@MainActivity, input.text.toString())) {
                        Toast.makeText(this@MainActivity, R.string.unlock_done, Toast.LENGTH_LONG).show()
                        Lock.clearTamper(this@MainActivity, R.string.tamper_vpn)
                        Lock.clearTamper(this@MainActivity, R.string.tamper_admin)
                    } else {
                        Toast.makeText(this@MainActivity, R.string.unlock_wrong, Toast.LENGTH_LONG).show()
                    }
                    refresh()
                }
                .setNegativeButton(R.string.close, null)
            when (status) {
                Lock.CodeStatus.NotRequested, Lock.CodeStatus.Offline ->
                    builder.setNeutralButton(R.string.btn_request_code) { _, _ -> requestCode() }
                is Lock.CodeStatus.Waiting, is Lock.CodeStatus.Available ->
                    builder.setNeutralButton(R.string.btn_cancel_request) { _, _ ->
                        Lock.cancelRequest(this@MainActivity)
                        Toast.makeText(
                            this@MainActivity, R.string.unlock_request_cancelled, Toast.LENGTH_SHORT
                        ).show()
                    }
            }
            builder.show()
        }
    }

    private fun requestCode() {
        lifecycleScope.launch {
            val ok = Lock.requestCode(this@MainActivity) != null
            Toast.makeText(
                this@MainActivity,
                if (ok) R.string.unlock_requested else R.string.unlock_offline,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun updateThresholdLabel(value: Float) {
        thresholdLabel.text = getString(R.string.threshold_label, value.roundToInt())
    }

    private fun requestStorage() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, R.string.storage_settings_hint, Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            legacyStorageRequest.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    @SuppressLint("BatteryLife") // Sideloaded protection app: staying alive is the whole point.
    private fun requestBatteryExemption() {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}
