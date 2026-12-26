package com.imageguard.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

/** Shown on top of a blocked browser. */
class BlockedActivity : AppCompatActivity() {

    private var pkg: String? = null
    private lateinit var message: TextView
    private lateinit var openChromeButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()
        message = TextView(this).apply {
            textSize = 18f
            gravity = Gravity.CENTER
        }
        openChromeButton = Button(this).apply {
            setText(R.string.blocked_open_chrome)
            setOnClickListener { openChrome() }
        }
        val remove = Button(this).apply {
            setText(R.string.blocked_uninstall)
            setOnClickListener { uninstall() }
        }
        val close = Button(this).apply {
            setText(R.string.close)
            setOnClickListener { goHome() }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
            addView(message)
            addView(openChromeButton)
            addView(remove)
            addView(close)
        })
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })
        show(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        show(intent)
    }

    private fun show(intent: Intent?) {
        pkg = intent?.getStringExtra(EXTRA_PACKAGE)
        val name = pkg?.let { AppBlocker.label(this, it) } ?: getString(R.string.unknown)
        val reddit = intent?.getBooleanExtra(EXTRA_NOT_BROWSER, false) == true
        message.text = getString(if (reddit) R.string.blocked_message_reddit else R.string.blocked_message, name)
        openChromeButton.visibility = if (reddit) android.view.View.GONE else android.view.View.VISIBLE
    }

    private fun openChrome() {
        val chrome = BrowserPolicy.CHROME.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
        if (chrome != null) startActivity(chrome) else goHome()
        finish()
    }

    private fun uninstall() {
        val p = pkg ?: return
        try {
            // Built-in browsers (like Samsung Internet) can't be uninstalled, only disabled.
            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$p")))
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$p")))
        }
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE = "pkg"
        const val EXTRA_NOT_BROWSER = "not_browser"
    }
}
