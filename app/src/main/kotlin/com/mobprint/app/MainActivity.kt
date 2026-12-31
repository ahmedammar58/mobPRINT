package com.mobprint.app

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.ui.platform.LocalConfiguration
import com.mobprint.app.ui.MobPrintApp
import com.mobprint.app.ui.MobPrintTheme
import java.util.Locale

/**
 * Single-activity host. The activity itself only deals with locale wrapping,
 * edge-to-edge chrome and incoming share/open intents; all state lives in
 * [PrintViewModel] so printing survives rotation and language changes.
 */
class MainActivity : ComponentActivity() {
    private val viewModel: PrintViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        val saved = newBase.getSharedPreferences(MobPrintPrefs.FILE, Context.MODE_PRIVATE)
            .getString(MobPrintPrefs.KEY_LANGUAGE, null)
        val language = saved
            ?: if (newBase.resources.configuration.locales[0].language == "ar") "ar" else "en"
        val locale = Locale.forLanguageTag(language)
        Locale.setDefault(locale)
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncoming(intent)
        setContent {
            MobPrintTheme {
                val language = LocalConfiguration.current.locales[0].language
                MobPrintApp(
                    viewModel = viewModel,
                    onLanguageSelected = { next ->
                        if (next != language) {
                            getSharedPreferences(MobPrintPrefs.FILE, Context.MODE_PRIVATE)
                                .edit()
                                .putString(MobPrintPrefs.KEY_LANGUAGE, next)
                                .apply()
                            recreate()
                        }
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncoming(intent)
        viewModel.refreshPrinter()
    }

    private fun handleIncoming(intent: Intent?) {
        val uri = when (intent?.action) {
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                    ?: intent.clipData?.getItemAt(0)?.uri
            }
            Intent.ACTION_VIEW -> intent.data
            else -> null
        }
        if (uri != null) viewModel.openDocument(uri, intent?.type)
    }
}
