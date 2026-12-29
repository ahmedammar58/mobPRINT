package com.mobprint.app

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import dev.jenil.capt.CaptLogger
import dev.jenil.capt.PageGeometry
import dev.jenil.capt.PageRange
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * mobPRINT: pick a PDF or an image, adjust a handful of settings, press
 * Print and watch a printer that normally requires a Windows driver print
 * straight from the phone over an OTG cable.
 */
class MainActivity : Activity() {

    private enum class PendingAction { SELECTED, TEST_PAGE }

    private lateinit var prefs: SharedPreferences

    private lateinit var statusView: TextView
    private lateinit var logView: TextView
    private lateinit var logScroll: ScrollView
    private lateinit var contentRoot: ScrollView
    private lateinit var settingsPanel: LinearLayout
    private lateinit var chooseButton: Button
    private lateinit var printButton: Button
    private lateinit var testButton: Button
    private lateinit var languageButton: Button
    private lateinit var copyButton: Button

    private lateinit var paperSpinner: Spinner
    private lateinit var scaleSpinner: Spinner
    private lateinit var mediaSpinner: Spinner
    private lateinit var modeSpinner: Spinner
    private lateinit var copiesField: EditText
    private lateinit var rangeField: EditText
    private lateinit var tonerSaveBox: CheckBox

    private val handler = Handler(Looper.getMainLooper())
    private val logLines = StringBuilder()
    private val timestamps = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    private var selectedUri: Uri? = null
    private var selectedIsPdf = false
    private var documentPages = 0
    private var printing = false
    private var waitingForPermission = false
    private var pendingAction: PendingAction? = null

    private val permissionAction: String get() = "$packageName.USB_PERMISSION"

    private val logger = CaptLogger { line ->
        handler.post {
            logLines.append(timestamps.format(Date())).append("  ").append(line).append('\n')
            logView.text = logLines
            logScroll.post { logScroll.fullScroll(ScrollView.FOCUS_DOWN) }
        }
    }

    private val controller by lazy { PrintController(this, logger) }

    private val usbPermissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != permissionAction) return
            waitingForPermission = false
            if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) {
                logger.log(getString(R.string.usb_permission_granted))
                val action = pendingAction
                pendingAction = null
                if (action != null) execute(action) else refreshStatus()
            } else {
                logger.log(getString(R.string.usb_permission_denied))
                pendingAction = null
                refreshStatus()
            }
        }
    }

    // ---- language ---------------------------------------------------------

    override fun attachBaseContext(newBase: Context) {
        val saved = newBase.getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .getString(KEY_LANG, null)
        val lang = saved
            ?: if (newBase.resources.configuration.locales[0].language == "ar") "ar" else "en"
        val locale = Locale(lang)
        Locale.setDefault(locale)
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        buildUi()

        val filter = IntentFilter(permissionAction)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(usbPermissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(usbPermissionReceiver, filter)
        }

        handleIncomingIntent(intent)
        refreshStatus()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
        refreshStatus()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(usbPermissionReceiver) }
        super.onDestroy()
    }

    // ---- UI ---------------------------------------------------------------

    private val dp: Int get() = (8 * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        val rtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp * 2, dp * 2, dp * 2, dp * 2)
            layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        }

        root.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 28f
            setTextColor(Color.rgb(13, 71, 161))
            setTypeface(typeface, Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = getString(R.string.subtitle)
            textSize = 12f
            setTextColor(Color.DKGRAY)
        })

        statusView = TextView(this).apply {
            textSize = 13.5f
            setPadding(0, dp, 0, dp / 2)
        }
        root.addView(statusView)

        settingsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        settingsPanel.addView(TextView(this).apply {
            text = getString(R.string.section_settings)
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp, 0, dp / 2)
        })

        paperSpinner = spinner(PageGeometry.ALL.map { it.name })
        scaleSpinner = spinner(listOf(
            getString(R.string.scale_fit),
            getString(R.string.scale_actual),
        ))
        mediaSpinner = spinner(listOf(
            getString(R.string.media_plain),
            getString(R.string.media_thick),
            getString(R.string.media_thick_h),
            getString(R.string.media_envelope),
        ))
        modeSpinner = spinner(listOf(
            getString(R.string.mode_auto),
            getString(R.string.mode_lbp3010),
            getString(R.string.mode_lbp2900),
        ))

        copiesField = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText("1")
            hint = "1"
            textSize = 13f
        }
        rangeField = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT
            hint = getString(R.string.pages_hint)
            textSize = 13f
        }
        tonerSaveBox = CheckBox(this).apply {
            text = getString(R.string.toner_save)
            textSize = 13f
        }

        settingsPanel.addView(labelled(getString(R.string.paper_size), paperSpinner))
        settingsPanel.addView(labelled(getString(R.string.scaling), scaleSpinner))
        settingsPanel.addView(labelled(getString(R.string.paper_type), mediaSpinner))
        settingsPanel.addView(labelled(getString(R.string.copies), copiesField))
        settingsPanel.addView(labelled(getString(R.string.pages), rangeField))
        settingsPanel.addView(tonerSaveBox)
        settingsPanel.addView(labelled(getString(R.string.protocol_mode), modeSpinner))
        root.addView(settingsPanel)

        chooseButton = button(getString(R.string.choose_file)) { pickFile() }
        printButton = button(getString(R.string.print)) {
            requestPermission(PendingAction.SELECTED)
        }
        testButton = button(getString(R.string.test_page)) {
            requestPermission(PendingAction.TEST_PAGE)
        }
        copyButton = button(getString(R.string.copy_log)) { copyLog() }
        languageButton = button(getString(R.string.language)) { toggleLanguage() }

        addButtonRow(root, chooseButton, printButton)
        addButtonRow(root, testButton, copyButton, languageButton)

        logScroll = ScrollView(this)
        logView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 9.5f
            setTextColor(Color.DKGRAY)
            setTextIsSelectable(true)
            textDirection = View.TEXT_DIRECTION_LTR
        }
        logScroll.addView(logView)
        root.addView(logScroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        val scroller = ScrollView(this).apply { isFillViewport = true }
        contentRoot = scroller
        scroller.addView(root, LinearLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        setContentView(scroller)
        applySystemBars()

        logger.log(getString(R.string.ready_log))
    }

    /** Draw edge-to-edge on Android 11+ and keep content clear of the system bars. */
    private fun applySystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
            )
            contentRoot.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(0, bars.top, 0, bars.bottom)
                insets
            }
            contentRoot.requestApplyInsets()
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                    View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
    }

    private fun spinner(items: List<String>): Spinner = Spinner(this).apply {
        adapter = ArrayAdapter(
            this@MainActivity, android.R.layout.simple_spinner_item, items,
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) =
                refreshStatus()

            override fun onNothingSelected(p: AdapterView<*>?) = Unit
        }
    }

    private fun labelled(label: String, field: View): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp / 5, 0, dp / 5)
        addView(TextView(this@MainActivity).apply {
            text = label
            textSize = 13f
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(field, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.25f))
    }

    private fun button(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 13f
        setOnClickListener { onClick() }
    }

    private fun addButtonRow(root: LinearLayout, vararg buttons: Button) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp / 3, 0, 0)
        }
        for (b in buttons) {
            row.addView(b, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        root.addView(row)
    }

    private fun setEnabledRecursive(view: View, enabled: Boolean) {
        view.isEnabled = enabled
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                setEnabledRecursive(view.getChildAt(i), enabled)
            }
        }
    }

    private fun currentSettings() = PrintSettings(
        paperSize = PageGeometry.ALL[paperSpinner.selectedItemPosition].name,
        copies = copiesField.text.toString().trim().toIntOrNull()?.coerceIn(1, 99) ?: 1,
        tonerSave = tonerSaveBox.isChecked,
        scaleMode = if (scaleSpinner.selectedItemPosition == 1) ScaleMode.ACTUAL else ScaleMode.FIT,
        media = Media.entries.getOrElse(mediaSpinner.selectedItemPosition) { Media.PLAIN },
        pageRange = rangeField.text.toString().trim(),
    )

    private fun currentProtocolMode(): ProtocolMode =
        when (modeSpinner.selectedItemPosition) {
            1 -> ProtocolMode.LBP3010
            2 -> ProtocolMode.LEGACY
            else -> ProtocolMode.AUTO
        }

    // ---- status / files ---------------------------------------------------

    private fun refreshStatus() {
        val device = controller.findPrinter()
        val printerText = if (device == null) {
            getString(R.string.printer_none)
        } else {
            val id = String.format(Locale.US, "%04X:%04X", device.vendorId, device.productId)
            getString(R.string.printer_found, printerName(device), id)
        }
        val fileText = selectedUri?.let {
            getString(R.string.file_selected, displayName(it), documentPages)
        } ?: getString(R.string.file_none)
        statusView.text = printerText + "\n" + fileText

        val idle = !printing && !waitingForPermission
        val deviceReady = device != null && idle
        printButton.isEnabled = deviceReady && selectedUri != null && documentPages > 0
        testButton.isEnabled = deviceReady
        chooseButton.isEnabled = idle
        languageButton.isEnabled = idle
        copyButton.isEnabled = true
    }

    private fun printerName(device: UsbDevice): String = when (device.productId) {
        ModelProfiles.PID_LBP3100_FAMILY -> "Canon LBP3100 / 3108 / 3150"
        ModelProfiles.PID_LBP3010_FAMILY -> "Canon LBP3010 / 3018 / 3050"
        ModelProfiles.PID_LBP2900 -> "Canon LBP2900"
        ModelProfiles.PID_LBP3000 -> "Canon LBP3000"
        else -> device.productName?.takeIf { it.isNotBlank() }
            ?: getString(R.string.printer_unknown)
    }

    private fun displayName(uri: Uri): String {
        val fromProvider = runCatching {
            contentResolver.query(
                uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) c.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
        return fromProvider ?: uri.lastPathSegment ?: uri.toString()
    }

    private fun looksLikePdf(uri: Uri): Boolean {
        val type = contentResolver.getType(uri) ?: ""
        if (type.startsWith("image/")) return false
        if (type == "application/pdf") return true
        return displayName(uri).lowercase(Locale.US).endsWith(".pdf")
    }

    private fun setDocument(uri: Uri) {
        selectedUri = uri
        selectedIsPdf = looksLikePdf(uri)
        documentPages = if (selectedIsPdf) {
            runCatching { controller.pageCount(uri) }.getOrDefault(0)
        } else {
            1
        }
        logger.log(
            "opened ${displayName(uri)}  ($documentPages page(s), " +
                (if (selectedIsPdf) "pdf" else "image") + ")",
        )
        refreshStatus()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val uri = when (intent.action) {
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                stream ?: intent.clipData?.getItemAt(0)?.uri
            }
            Intent.ACTION_VIEW -> intent.data
            else -> null
        } ?: return
        setDocument(uri)
    }

    private fun pickFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf("application/pdf", "image/*"),
            )
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
            )
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQUEST_PICK_FILE)
    }

    @Deprecated("Simple one-shot picker; the framework activity result API is not available in a plain Activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_PICK_FILE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            setDocument(uri)
        }
    }

    private fun copyLog() {
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(
                ClipData.newPlainText(getString(R.string.log_title), logLines.toString()),
            )
        Toast.makeText(this, getString(R.string.log_copied), Toast.LENGTH_SHORT).show()
    }

    private fun toggleLanguage() {
        val current = resources.configuration.locales[0].language
        prefs.edit().putString(KEY_LANG, if (current == "ar") "en" else "ar").apply()
        recreate()
    }

    // ---- printing ---------------------------------------------------------

    private fun requestPermission(action: PendingAction) {
        if (printing || waitingForPermission) return
        val device = controller.findPrinter() ?: run {
            logger.log(getString(R.string.no_printer))
            toast(getString(R.string.no_printer))
            return
        }

        if (action == PendingAction.SELECTED) {
            if (selectedUri == null) {
                logger.log(getString(R.string.file_none))
                return
            }
            try {
                PageRange.parse(currentSettings().pageRange, maxOf(documentPages, 1))
            } catch (e: IllegalArgumentException) {
                val msg = getString(R.string.invalid_pages, e.message ?: "")
                logger.log("invalid page range: ${e.message}")
                toast(msg, long = true)
                return
            }
        }

        val manager = getSystemService(Context.USB_SERVICE) as UsbManager
        if (manager.hasPermission(device)) {
            execute(action)
        } else {
            pendingAction = action
            waitingForPermission = true
            refreshStatus()
            logger.log(getString(R.string.usb_permission_request))
            manager.requestPermission(device, permissionIntent())
        }
    }

    private fun permissionIntent(): PendingIntent {
        // Must be mutable: the system fills in the device and result.
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
        return PendingIntent.getBroadcast(
            this, 0, Intent(permissionAction).setPackage(packageName), flags,
        )
    }

    private fun execute(action: PendingAction) {
        if (printing) return
        val device = controller.findPrinter() ?: run {
            logger.log(getString(R.string.no_printer))
            refreshStatus()
            return
        }
        val settings = currentSettings()
        val mode = currentProtocolMode()
        setBusy(true)

        Thread({
            try {
                val docUri: Uri = when (action) {
                    PendingAction.SELECTED -> {
                        val source = selectedUri
                            ?: throw IllegalStateException("no file selected")
                        if (selectedIsPdf) {
                            source
                        } else {
                            logger.log(getString(R.string.preparing_image))
                            Uri.fromFile(
                                PdfFactory.imageToPdf(
                                    this@MainActivity, source, settings.geometry,
                                ),
                            )
                        }
                    }
                    PendingAction.TEST_PAGE -> {
                        logger.log(getString(R.string.preparing_test_page))
                        val file = PdfFactory.testPagePdf(
                            this@MainActivity,
                            settings.geometry,
                            getString(R.string.test_page_heading),
                            getString(R.string.test_page_subtitle),
                            getString(R.string.test_page_meta, printerName(device)),
                        )
                        Uri.fromFile(file)
                    }
                }

                val effective = if (action == PendingAction.TEST_PAGE) {
                    settings.copy(copies = 1, pageRange = "")
                } else {
                    settings
                }

                controller.print(device, docUri, effective, mode)
                handler.post {
                    toast(getString(R.string.printed))
                }
            } catch (t: Throwable) {
                logger.log("failed: ${t.javaClass.simpleName}: ${t.message}")
                handler.post {
                    toast(getString(R.string.print_failed), long = true)
                }
            } finally {
                handler.post { setBusy(false) }
            }
        }, "mobprint-job").start()
    }

    private fun setBusy(busy: Boolean) {
        printing = busy
        printButton.text = getString(if (busy) R.string.printing else R.string.print)
        setEnabledRecursive(settingsPanel, !busy)
        refreshStatus()
    }

    private fun toast(message: String, long: Boolean = false) {
        Toast.makeText(this, message, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val PREFS_NAME = "mobprint"
        const val KEY_LANG = "lang"
        const val REQUEST_PICK_FILE = 1
    }
}
