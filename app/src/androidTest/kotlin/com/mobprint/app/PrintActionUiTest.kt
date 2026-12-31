package com.mobprint.app

import android.content.res.Configuration
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Exercises the action-bar swap that accompanies a print job. The USB path
 * itself cannot run without a physical printer, so the ViewModel's public
 * print-state flow is driven directly and the resulting accessibility tree is
 * checked. Actual cooperative cancellation is covered by the capt-core test.
 */
@RunWith(AndroidJUnit4::class)
class PrintActionUiTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    @Before
    fun wakeScreen() {
        // ActivityScenario needs a live display; a long test batch can
        // otherwise run after the emulator has turned its screen off.
        runCatching {
            instrumentation.uiAutomation
                .executeShellCommand("input keyevent KEYCODE_WAKEUP").close()
            instrumentation.uiAutomation
                .executeShellCommand("wm dismiss-keyguard").close()
        }
        SystemClock.sleep(300)
    }

    @Test
    fun stopButtonAppearsWhileAPrintRunIsActive() {
        // The activity follows the stored app language; pin it to English so
        // the labels checked here match the activity's configuration even on
        // a phone whose system language is different.
        val prefs = context.getSharedPreferences(MobPrintPrefs.FILE, android.content.Context.MODE_PRIVATE)
        val previousLanguage = prefs.getString(MobPrintPrefs.KEY_LANGUAGE, null)
        prefs.edit().putString(MobPrintPrefs.KEY_LANGUAGE, "en").commit()
        val english = context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) },
        )
        val stopLabel = english.getString(R.string.action_stop_printing)
        val stoppingLabel = english.getString(R.string.action_stopping)
        val pageLabel = english.getString(R.string.status_printing_page, 2, 3)

        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    val viewModel = ViewModelProvider(activity)[PrintViewModel::class.java]
                    viewModel.selectTab(MainTab.PRINT)
                    viewModel.printState.value = PrintRunState.Running(
                        kind = JobKind.DOCUMENT,
                        sheet = 2,
                        completed = 1,
                        totalSheets = 3,
                        stopping = false,
                    )
                }
                assertTrue("stop action bar should be shown", waitForText(stopLabel))
                assertTrue("sheet progress label should be shown", waitForText(pageLabel))

                scenario.onActivity { activity ->
                    val viewModel = ViewModelProvider(activity)[PrintViewModel::class.java]
                    val current = viewModel.printState.value as PrintRunState.Running
                    viewModel.printState.value = current.copy(stopping = true)
                }
                assertTrue("stop button should report that it is stopping", waitForText(stoppingLabel))

                scenario.onActivity { activity ->
                    val viewModel = ViewModelProvider(activity)[PrintViewModel::class.java]
                    viewModel.printState.value = PrintRunState.Idle
                }
                assertTrue("stop label should disappear once idle", waitUntilGone(stopLabel))
                assertTrue("stopping label should disappear once idle", waitUntilGone(stoppingLabel))
            }
        } finally {
            val editor = prefs.edit()
            if (previousLanguage == null) editor.remove(MobPrintPrefs.KEY_LANGUAGE)
            else editor.putString(MobPrintPrefs.KEY_LANGUAGE, previousLanguage)
            editor.commit()
        }
    }

    private fun waitForText(text: String, timeoutMs: Long = 6000): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        do {
            instrumentation.uiAutomation.waitForIdle(200, 2000)
            if (treeContains(text)) return true
            SystemClock.sleep(120)
        } while (SystemClock.uptimeMillis() < deadline)
        return false
    }

    private fun waitUntilGone(text: String, timeoutMs: Long = 6000): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        do {
            instrumentation.uiAutomation.waitForIdle(200, 2000)
            if (!treeContains(text)) return true
            SystemClock.sleep(120)
        } while (SystemClock.uptimeMillis() < deadline)
        return false
    }

    private fun treeContains(text: String): Boolean {
        val roots = buildList {
            add(instrumentation.uiAutomation.rootInActiveWindow)
            instrumentation.uiAutomation.windows.forEach { add(it.root) }
        }
        return roots.any { nodeContains(it, text) }
    }

    private fun nodeContains(node: AccessibilityNodeInfo?, text: String): Boolean {
        if (node == null) return false
        try {
            if (node.text?.toString()?.contains(text) == true ||
                node.contentDescription?.toString()?.contains(text) == true
            ) {
                return true
            }
            for (index in 0 until node.childCount) {
                if (nodeContains(node.getChild(index), text)) return true
            }
        } finally {
            @Suppress("DEPRECATION")
            node.recycle()
        }
        return false
    }
}
