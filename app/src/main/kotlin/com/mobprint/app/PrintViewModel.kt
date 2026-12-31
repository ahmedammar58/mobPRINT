package com.mobprint.app

import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jenil.capt.CaptLogger
import dev.jenil.capt.PageRange
import dev.jenil.capt.PrintCancelledException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** Details shown on the printer card. A null name means "unknown model". */
data class PrinterUi(
    val displayName: String?,
    val usbId: String,
)

enum class DocumentStatus { PREPARING, READY, ERROR }

/** The selected source file and its prepared PDF, if one was needed. */
data class DocumentUi(
    val uri: Uri,
    val name: String,
    val kind: DocumentKind,
    val status: DocumentStatus,
    val pageCount: Int = 0,
    val preparedFile: File? = null,
    val paperSize: String? = null,
    val error: String? = null,
)

enum class BannerTone { SUCCESS, ERROR, INFO }

/**
 * A transient message. The UI resolves [messageRes] with [args] in the
 * activity's current locale so in-app language changes are respected.
 */
data class BannerMessage(
    val id: Long,
    val tone: BannerTone,
    val messageRes: Int,
    val args: List<String> = emptyList(),
)

enum class JobKind { DOCUMENT, TEST_PAGE }

enum class MainTab { PRINT, SETTINGS }

sealed interface PrintRunState {
    data object Idle : PrintRunState

    data class Running(
        val kind: JobKind,
        val sheet: Int,
        val completed: Int,
        val totalSheets: Int,
        val stopping: Boolean = false,
    ) : PrintRunState
}

/**
 * Owns the selected document, print settings, USB state and the single
 * long-running print worker. Keeping this in a ViewModel means a language
 * change or rotation does not tear down an in-flight print.
 */
class PrintViewModel(application: Application) : AndroidViewModel(application) {
    private val app: Application = application
    private val prefs = app.getSharedPreferences(MobPrintPrefs.FILE, Context.MODE_PRIVATE)
    private val usbManager = app.getSystemService(Context.USB_SERVICE) as UsbManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val permissionAction = "${app.packageName}.USB_PERMISSION"

    // ---- logging: bounded and never rendered in the UI ---------------------

    private val logLock = Any()
    private val logLines = ArrayDeque<String>()
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    private val logger = CaptLogger { line ->
        val stamped = "${LocalTime.now().format(timeFormat)}  $line"
        synchronized(logLock) {
            logLines.addLast(stamped)
            while (logLines.size > MAX_LOG_LINES) logLines.removeFirst()
        }
        if (BuildConfig.DEBUG) Log.d("mobPRINT", stamped)
    }

    private val controller = PrintController(app, logger)

    // ---- observable state ---------------------------------------------------

    val printer = MutableStateFlow<PrinterUi?>(null)
    val document = MutableStateFlow<DocumentUi?>(null)
    val settings = MutableStateFlow(PrintSettings())
    val engineMode = MutableStateFlow(ProtocolMode.AUTO)
    val printState = MutableStateFlow<PrintRunState>(PrintRunState.Idle)
    val usbPermissionPending = MutableStateFlow(false)
    val banner = MutableStateFlow<BannerMessage?>(null)
    val mainTab = MutableStateFlow(MainTab.PRINT)

    // ---- internals ----------------------------------------------------------

    private enum class PendingAction { PRINT_DOCUMENT, TEST_PAGE }

    private var pendingAction: PendingAction? = null
    private var preparationJob: Job? = null
    private var preparationSequence = 0L
    private val printLock = Any()
    private var activeCancel: AtomicBoolean? = null
    private val bannerIds = AtomicLong(0)
    private val printExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "mobprint-print").apply { isDaemon = true }
    }
    private var receiverRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                permissionAction -> handlePermissionResult(intent)
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> refreshPrinter()
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    refreshPrinter()
                    if (printState.value is PrintRunState.Running) {
                        stopPrinting()
                    }
                }
            }
        }
    }

    init {
        cleanStaleTemporaryFiles()
        registerUsbReceiver()
        refreshPrinter()
        logger.log("mobPRINT ${BuildConfig.VERSION_NAME} ready")
    }

    // ---- printer / USB ------------------------------------------------------

    /** Refreshes the attached-printer card. Safe to call from the UI thread. */
    fun refreshPrinter() {
        val device = controller.findPrinter()
        printer.value = device?.let {
            PrinterUi(
                displayName = printerDisplayName(it),
                usbId = String.format(Locale.US, "%04X:%04X", it.vendorId, it.productId),
            )
        }
    }

    private fun printerDisplayName(device: UsbDevice): String? = when (device.productId) {
        ModelProfiles.PID_LBP3100_FAMILY -> "Canon LBP3100 / 3108 / 3150"
        ModelProfiles.PID_LBP3010_FAMILY -> "Canon LBP3010 / 3018 / 3050"
        ModelProfiles.PID_LBP2900 -> "Canon LBP2900"
        ModelProfiles.PID_LBP3000 -> "Canon LBP3000"
        else -> device.productName?.takeIf { it.isNotBlank() }
    }

    private fun registerUsbReceiver() {
        val filter = IntentFilter().apply {
            addAction(permissionAction)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(
            app, usbReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
    }

    private fun permissionIntent(): PendingIntent {
        // The system fills in the device and result, so this must be mutable.
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
        return PendingIntent.getBroadcast(
            app, 0, Intent(permissionAction).setPackage(app.packageName), flags,
        )
    }

    private fun requestPermission(action: PendingAction) {
        val device = controller.findPrinter()
        if (device == null) {
            refreshPrinter()
            logger.log("no printer attached")
            showBanner(BannerTone.ERROR, R.string.no_printer)
            return
        }
        if (usbManager.hasPermission(device)) {
            executeAction(action)
        } else {
            pendingAction = action
            usbPermissionPending.value = true
            logger.log("requesting USB permission")
            usbManager.requestPermission(device, permissionIntent())
        }
    }

    private fun handlePermissionResult(intent: Intent) {
        usbPermissionPending.value = false
        val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
        val action = pendingAction
        pendingAction = null
        if (granted) {
            logger.log("USB permission granted")
            if (action != null) executeAction(action)
        } else {
            logger.log("USB permission denied")
            showBanner(BannerTone.ERROR, R.string.usb_permission_denied)
        }
        refreshPrinter()
    }

    // ---- document selection and preparation ---------------------------------

    /**
     * Selects [uri] for printing. [mimeHint] comes from a share/open intent
     * and is used when the content provider cannot report its own type.
     */
    fun openDocument(uri: Uri, mimeHint: String? = null) {
        if (isBusy()) {
            showBanner(BannerTone.INFO, R.string.finish_current_job)
            return
        }
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val name = DocumentFormats.displayName(app, uri)
        val mime = DocumentFormats.mimeType(app, uri).ifBlank { mimeHint.orEmpty() }
        val kind = DocumentFormats.detect(name, mime)
        if (kind == DocumentKind.UNSUPPORTED) {
            logger.log("unsupported file: $name ($mime)")
            showBanner(
                BannerTone.ERROR,
                if (DocumentFormats.isLegacyWord(name, mime)) R.string.legacy_doc_unsupported
                else R.string.unsupported_file,
            )
            return
        }
        logger.log("opened $name (${kind.name.lowercase(Locale.US)}, ${mime.ifBlank { "unknown type" }})")
        mainTab.value = MainTab.PRINT
        replaceDocument(DocumentUi(uri, name, kind, DocumentStatus.PREPARING))
    }

    fun selectTab(tab: MainTab) {
        mainTab.value = tab
    }

    private fun replaceDocument(next: DocumentUi) {
        val previous = document.value
        if (previous?.kind?.needsPreparation == true) {
            previous.preparedFile?.delete()
        }
        preparationJob?.cancel()
        document.value = next
        startPreparation(next)
    }

    private fun startPreparation(doc: DocumentUi) {
        val sequence = ++preparationSequence
        val geometry = settings.value.geometry
        preparationJob = viewModelScope.launch {
            var producedFile: File? = null
            try {
                val updated = withContext(Dispatchers.IO) {
                    if (doc.kind == DocumentKind.PDF) {
                        val pages = controller.pageCount(doc.uri)
                        if (pages <= 0) error("PDF has no readable pages")
                        doc.copy(status = DocumentStatus.READY, pageCount = pages)
                    } else {
                        val prepared = DocumentPreparer.prepare(
                            context = app,
                            uri = doc.uri,
                            kind = doc.kind,
                            geometry = geometry,
                            logger = logger,
                        )
                        producedFile = prepared.pdfFile
                        doc.copy(
                            status = DocumentStatus.READY,
                            pageCount = prepared.pageCount,
                            preparedFile = prepared.pdfFile,
                            paperSize = prepared.paperSize,
                        )
                    }
                }
                if (sequence != preparationSequence) {
                    producedFile?.delete()
                    return@launch
                }
                document.value = updated
            } catch (e: CancellationException) {
                producedFile?.delete()
                throw e
            } catch (t: Throwable) {
                if (sequence != preparationSequence) {
                    producedFile?.delete()
                    return@launch
                }
                logger.log("prepare failed: ${t.javaClass.simpleName}: ${t.message}")
                if (BuildConfig.DEBUG) Log.e("mobPRINT", "document preparation failed", t)
                document.value = doc.copy(status = DocumentStatus.ERROR, error = t.message)
                showBanner(
                    BannerTone.ERROR,
                    if (t is DocumentTooLargeException) R.string.file_too_large
                    else R.string.document_open_failed,
                )
            }
        }
    }

    // ---- settings ------------------------------------------------------------

    fun setPaperSize(name: String) {
        if (isBusy() || settings.value.paperSize == name) return
        settings.value = settings.value.copy(paperSize = name)
        val doc = document.value ?: return
        if (doc.kind.needsPreparation) {
            logger.log("paper size changed to $name; reprepare ${doc.name}")
            replaceDocument(
                doc.copy(
                    status = DocumentStatus.PREPARING,
                    pageCount = 0,
                    preparedFile = null,
                    paperSize = name,
                    error = null,
                ),
            )
        }
    }

    fun setScaleMode(mode: ScaleMode) {
        if (!isBusy()) settings.value = settings.value.copy(scaleMode = mode)
    }

    fun setMedia(media: Media) {
        if (!isBusy()) settings.value = settings.value.copy(media = media)
    }

    fun setCopies(copies: Int) {
        if (!isBusy()) settings.value = settings.value.copy(copies = copies.coerceIn(1, 99))
    }

    fun setPageRange(range: String) {
        if (!isBusy()) settings.value = settings.value.copy(pageRange = range.take(80))
    }

    fun setTonerSave(save: Boolean) {
        if (!isBusy()) settings.value = settings.value.copy(tonerSave = save)
    }

    fun setEngineMode(mode: ProtocolMode) {
        if (!isBusy()) engineMode.value = mode
    }

    // ---- printing -----------------------------------------------------------

    fun printDocument() {
        if (isBusy()) return
        val doc = document.value ?: run {
            showBanner(BannerTone.ERROR, R.string.choose_file_first)
            return
        }
        if (doc.status == DocumentStatus.PREPARING) {
            showBanner(BannerTone.INFO, R.string.document_still_preparing)
            return
        }
        if (doc.status != DocumentStatus.READY || doc.pageCount <= 0 ||
            (doc.kind.needsPreparation && doc.preparedFile?.exists() != true)
        ) {
            showBanner(BannerTone.ERROR, R.string.document_not_ready)
            return
        }
        if (!validatePageRange(doc.pageCount)) return
        requestPermission(PendingAction.PRINT_DOCUMENT)
    }

    fun printTestPage() {
        if (isBusy()) return
        requestPermission(PendingAction.TEST_PAGE)
    }

    private fun validatePageRange(pageCount: Int): Boolean =
        try {
            PageRange.parse(settings.value.pageRange, pageCount)
            true
        } catch (e: IllegalArgumentException) {
            logger.log("invalid page range: ${e.message}")
            showBanner(BannerTone.ERROR, R.string.invalid_pages, listOf(e.message.orEmpty()))
            false
        }

    private fun executeAction(action: PendingAction) {
        if (printState.value is PrintRunState.Running) return
        val device = controller.findPrinter() ?: run {
            refreshPrinter()
            showBanner(BannerTone.ERROR, R.string.no_printer)
            return
        }
        val currentSettings = settings.value
        when (action) {
            PendingAction.PRINT_DOCUMENT -> {
                val doc = document.value
                if (doc == null || doc.status != DocumentStatus.READY ||
                    doc.pageCount <= 0 ||
                    (doc.kind.needsPreparation && doc.preparedFile?.exists() != true)
                ) {
                    showBanner(BannerTone.ERROR, R.string.document_not_ready)
                    return
                }
                val selected = try {
                    PageRange.parse(currentSettings.pageRange, doc.pageCount)
                } catch (e: IllegalArgumentException) {
                    showBanner(BannerTone.ERROR, R.string.invalid_pages, listOf(e.message.orEmpty()))
                    return
                }
                val totalSheets = selected.size * currentSettings.copies
                val uri = doc.preparedFile?.let { Uri.fromFile(it) } ?: doc.uri
                val cancelToken = AtomicBoolean(false)
                setRunning(JobKind.DOCUMENT, totalSheets, cancelToken)
                logger.log("print requested: ${doc.name}, ${selected.size} page(s), ${currentSettings.copies} copy/copies")
                launchPrint(
                    kind = JobKind.DOCUMENT,
                    device = device,
                    uri = uri,
                    printSettings = currentSettings,
                    mode = engineMode.value,
                    cancelToken = cancelToken,
                )
            }
            PendingAction.TEST_PAGE -> {
                val cancelToken = AtomicBoolean(false)
                setRunning(JobKind.TEST_PAGE, 1, cancelToken)
                logger.log("test page requested")
                launchPrint(
                    kind = JobKind.TEST_PAGE,
                    device = device,
                    uri = null,
                    printSettings = currentSettings.copy(copies = 1, pageRange = ""),
                    mode = engineMode.value,
                    cancelToken = cancelToken,
                )
            }
        }
    }

    private fun setRunning(kind: JobKind, totalSheets: Int, cancelToken: AtomicBoolean) {
        synchronized(printLock) {
            activeCancel = cancelToken
            printState.value = PrintRunState.Running(
                kind = kind,
                sheet = 0,
                completed = 0,
                totalSheets = totalSheets,
                stopping = false,
            )
        }
    }

    private fun launchPrint(
        kind: JobKind,
        device: UsbDevice,
        uri: Uri?,
        printSettings: PrintSettings,
        mode: ProtocolMode,
        cancelToken: AtomicBoolean,
    ) {
        printExecutor.execute {
            var temporaryFile: File? = null
            try {
                val target = if (kind == JobKind.TEST_PAGE) {
                    val localized = localizedContext()
                    val printerName = printerDisplayName(device)
                        ?: localized.getString(R.string.printer_unknown)
                    val file = PdfFactory.testPagePdf(
                        context = localized,
                        geometry = printSettings.geometry,
                        heading = localized.getString(R.string.test_page_heading),
                        subtitle = localized.getString(R.string.test_page_subtitle),
                        meta = localized.getString(R.string.test_page_meta, printerName),
                    )
                    temporaryFile = file
                    Uri.fromFile(file)
                } else {
                    uri ?: error("no document to print")
                }

                controller.print(
                    device = device,
                    uri = target,
                    settings = printSettings,
                    mode = mode,
                    isCancelled = { cancelToken.get() },
                    onProgress = ::handleProgress,
                )
                finishRun()
                showBanner(BannerTone.SUCCESS, R.string.printed)
            } catch (_: PrintCancelledException) {
                finishRun()
                logger.log("print cancelled")
                showBanner(BannerTone.INFO, R.string.print_stopped)
            } catch (t: Throwable) {
                logger.log("print failed: ${t.javaClass.simpleName}: ${t.message}")
                if (BuildConfig.DEBUG) Log.e("mobPRINT", "print failed", t)
                finishRun()
                if (cancelToken.get()) {
                    showBanner(BannerTone.INFO, R.string.print_stopped)
                } else {
                    showBanner(BannerTone.ERROR, R.string.print_failed)
                }
            } finally {
                temporaryFile?.delete()
                mainHandler.post { refreshPrinter() }
            }
        }
    }

    private fun finishRun() {
        synchronized(printLock) {
            printState.value = PrintRunState.Idle
            activeCancel = null
        }
    }

    private fun handleProgress(progress: PrintProgress) {
        synchronized(printLock) {
            val current = printState.value as? PrintRunState.Running ?: return
            printState.value = current.copy(
                sheet = progress.sheet,
                completed = progress.completed.coerceAtMost(progress.total),
                totalSheets = progress.total,
            )
        }
    }

    /** Stops the current run after the in-flight USB step. */
    fun stopPrinting() {
        synchronized(printLock) {
            val current = printState.value as? PrintRunState.Running ?: return
            if (current.stopping) return
            activeCancel?.set(true)
            logger.log("stop requested")
            printState.value = current.copy(stopping = true)
        }
    }

    private fun isBusy(): Boolean =
        printState.value is PrintRunState.Running || usbPermissionPending.value

    private fun localizedContext(): Context {
        val language = prefs.getString(MobPrintPrefs.KEY_LANGUAGE, null)
            ?: app.resources.configuration.locales[0].language
        val config = Configuration(app.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(language))
        }
        return app.createConfigurationContext(config)
    }

    // ---- settings-tab utilities ---------------------------------------------

    fun logText(): String = synchronized(logLock) {
        if (logLines.isEmpty()) "mobPRINT log (empty)" else logLines.joinToString("\n")
    }

    fun notifyLogCopied() {
        showBanner(BannerTone.SUCCESS, R.string.log_copied)
    }

    // ---- banners -------------------------------------------------------------

    private fun showBanner(tone: BannerTone, messageRes: Int, args: List<String> = emptyList()) {
        banner.value = BannerMessage(
            id = bannerIds.incrementAndGet(),
            tone = tone,
            messageRes = messageRes,
            args = args,
        )
    }

    fun dismissBanner(id: Long) {
        val current = banner.value ?: return
        if (current.id == id) banner.value = null
    }

    // ---- lifecycle -----------------------------------------------------------

    override fun onCleared() {
        preparationSequence++
        preparationJob?.cancel()
        synchronized(printLock) { activeCancel?.set(true) }
        if (receiverRegistered) {
            runCatching { app.unregisterReceiver(usbReceiver) }
            receiverRegistered = false
        }
        printExecutor.shutdown()
        if (printState.value !is PrintRunState.Running) {
            document.value?.preparedFile?.delete()
        }
        super.onCleared()
    }

    private fun cleanStaleTemporaryFiles() {
        runCatching {
            app.cacheDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith("mobprint_") && file.name.endsWith(".pdf")) {
                    file.delete()
                }
            }
        }
    }

    private companion object {
        const val MAX_LOG_LINES = 1500
    }
}
