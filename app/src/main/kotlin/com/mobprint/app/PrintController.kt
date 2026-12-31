package com.mobprint.app

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import dev.jenil.capt.BandCompressor
import dev.jenil.capt.CaptLogger
import dev.jenil.capt.CaptSession
import dev.jenil.capt.Lbp2900Job
import dev.jenil.capt.PageGeometry
import dev.jenil.capt.PageRange
import dev.jenil.capt.PrintCancelledException
import dev.jenil.capt.Sleeper
import java.io.Closeable
import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Progress of one physical print run. [sheet] is the 1-based sheet currently
 * being handled (0 while the first page is still being prepared) and
 * [completed] counts sheets that have reached the output path.
 */
data class PrintProgress(
    val sheet: Int,
    val completed: Int,
    val total: Int,
)

/**
 * Ties the pieces together: open the document, rasterise it, compress it,
 * and drive the CAPT job over USB.
 *
 * Pages are prepared on a one-page-ahead background thread while the printer
 * is busy with the current sheet. That overlap is what keeps a multi-page or
 * multi-copy run moving without pausing between sheets. The printer itself is
 * still driven synchronously, so a failed page or a lost cable is handled
 * exactly as before.
 *
 * Everything here blocks and belongs on a worker thread.
 */
class PrintController(
    private val context: Context,
    private val logger: CaptLogger,
) {
    /** Models this state machine is known to drive. */
    private val supportedModels = setOf(
        "LBP2900", "LBP2900B", "LBP3000",
        "LBP3010", "LBP3018", "LBP3050",
        "LBP3100", "LBP3108", "LBP3150",
    )

    fun pageCount(uri: Uri): Int =
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            val renderer = android.graphics.pdf.PdfRenderer(pfd)
            try {
                renderer.pageCount
            } finally {
                renderer.close()
            }
        } ?: 0

    /**
     * Prints [uri] on [device]. Blocking — call from a worker thread.
     *
     * @param isCancelled polled between pages, compressed bands and USB
     *   chunks. The printer receives a best-effort cancel and this method
     *   throws [PrintCancelledException].
     * @param onProgress called for each sheet transition. May be called from
     *   a worker thread.
     * @throws Exception on any failure; the message is fit for the log.
     */
    fun print(
        device: UsbDevice,
        uri: Uri,
        settings: PrintSettings = PrintSettings(),
        mode: ProtocolMode = ProtocolMode.AUTO,
        isCancelled: () -> Boolean = { false },
        onProgress: (PrintProgress) -> Unit = {},
    ) {
        if (isCancelled()) throw PrintCancelledException()
        val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        val transport = UsbCaptTransport.open(manager, device, logger)
        try {
            val session = CaptSession(transport, logger)

            val deviceId = session.deviceId()
            val model = ModelProfiles.parseModel(deviceId)
            val profile = ModelProfiles.select(device, model, mode)
            logger.log("device ID: $deviceId")
            logger.log("model: $model")
            logger.log(
                "engine profile: ${profile.name} " +
                    "(${device.vendorId.toString(16)}:${device.productId.toString(16)})",
            )
            val geometry = PageGeometry.forFamily(profile.geometryFamily, settings.paperSize)
            logger.log(
                "geometry: ${geometry.name}, line=${geometry.lineSize}B, " +
                    "raster=${geometry.rasterBytesPerLine}B, " +
                    "bands=${geometry.bandCount}x${geometry.bandSize} lines, " +
                    "margins=${geometry.marginWidth}/${geometry.marginHeight}pt",
            )
            val shortModel = model.substringBefore('/').trim()
            if (model.isNotEmpty() && supportedModels.none { model.uppercase().contains(it) }) {
                logger.log("warning: '$shortModel' is not a model this app was built for; trying anyway")
            }
            if (isCancelled()) throw PrintCancelledException()

            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: throw IllegalArgumentException("cannot open the selected file")

            pfd.use { descriptor ->
                PdfRasterizer(
                    descriptor = descriptor,
                    geometry = geometry,
                    logger = logger,
                    scaleMode = settings.scaleMode,
                ).use { rasterizer ->
                    val compressor = BandCompressor(geometry)
                    logger.log("document has ${rasterizer.pageCount} page(s)")

                    val selected = PageRange.parse(settings.pageRange, rasterizer.pageCount)
                    // Collated: whole document, then again.
                    val sheets = buildList {
                        repeat(settings.copies) { addAll(selected) }
                    }
                    logger.log("printing ${sheets.size} sheet(s): ${settings.summary()}")
                    onProgress(PrintProgress(sheet = 0, completed = 0, total = sheets.size))

                    val pipeline = PagePipeline(
                        rasterizer = rasterizer,
                        compressor = compressor,
                        sheetPages = sheets,
                        logger = logger,
                        isCancelled = isCancelled,
                    )
                    try {
                        val job = Lbp2900Job(
                            session = session,
                            geometry = geometry,
                            options = settings.pageOptions,
                            logger = logger,
                            sleeper = Sleeper.REAL,
                            profile = profile,
                            listener = object : Lbp2900Job.Listener {
                                override fun onPageStarted(pageIndex: Int, pageCount: Int) {
                                    onProgress(
                                        PrintProgress(
                                            sheet = pageIndex + 1,
                                            completed = pageIndex,
                                            total = pageCount,
                                        ),
                                    )
                                }

                                override fun onPageFinished(pageIndex: Int, pageCount: Int) {
                                    onProgress(
                                        PrintProgress(
                                            sheet = pageIndex + 1,
                                            completed = pageIndex + 1,
                                            total = pageCount,
                                        ),
                                    )
                                }
                            },
                        )

                        val source = object : Lbp2900Job.PageSource {
                            override val pageCount = sheets.size

                            override fun bandsForPage(index: Int): List<ByteArray> {
                                logger.log(
                                    "sheet ${index + 1}/${sheets.size}: " +
                                        "PDF page ${sheets[index] + 1}",
                                )
                                return pipeline.bandsFor(index)
                            }
                        }

                        job.print(source, isCancelled)
                        logger.log("done")
                    } finally {
                        pipeline.close()
                    }
                }
            }
        } catch (t: Throwable) {
            if (t !is PrintCancelledException) logger.log("ERROR: ${t.message}")
            throw t
        } finally {
            transport.close()
        }
    }

    fun findPrinter(): UsbDevice? {
        val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        val candidates = UsbCaptTransport.findPrinters(manager)
        if (candidates.isEmpty()) return null
        // Prefer a Canon device if several are attached.
        return candidates.firstOrNull { it.vendorId == ModelProfiles.CANON_VENDOR_ID }
            ?: candidates.first()
    }

    /**
     * Owns the PDF renderer and HiSCoA compressor on a single background
     * thread. Only the thread that drives the CAPT job calls into this class,
     * while compression happens on its own single-thread executor.
     */
    private class PagePipeline(
        private val rasterizer: PdfRasterizer,
        private val compressor: BandCompressor,
        private val sheetPages: List<Int>,
        private val logger: CaptLogger,
        private val isCancelled: () -> Boolean,
    ) : Closeable {
        private val closed = AtomicBoolean(false)
        private val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "mobprint-prepare").apply { isDaemon = true }
        }
        private val futures = HashMap<Int, Future<List<ByteArray>>>()
        private val cache = object : LinkedHashMap<Int, List<ByteArray>>(4, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<Int, List<ByteArray>>?,
            ): Boolean = size > CACHED_PAGES
        }

        init {
            schedule(0)
            schedule(1)
        }

        fun bandsFor(sheetIndex: Int): List<ByteArray> {
            val future = futures.remove(sheetIndex)
                ?: schedule(sheetIndex)
                ?: throw IllegalStateException("sheet $sheetIndex is outside the print job")
            val bands = try {
                future.get()
            } catch (e: ExecutionException) {
                when (val cause = e.cause) {
                    is PrintCancelledException -> throw cause
                    is CancellationException -> throw PrintCancelledException()
                    null -> throw e
                    else -> throw cause
                }
            } catch (_: CancellationException) {
                throw PrintCancelledException()
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                throw PrintCancelledException()
            }
            schedule(sheetIndex + 2)
            return bands
        }

        private fun schedule(sheetIndex: Int): Future<List<ByteArray>>? {
            if (sheetIndex >= sheetPages.size) return null
            futures[sheetIndex]?.let { return it }
            val future = executor.submit(Callable {
                if (closed.get() || isCancelled()) throw PrintCancelledException()
                val pdfPage = sheetPages[sheetIndex]
                cache[pdfPage]?.let {
                    logger.log("using cached sheet for PDF page ${pdfPage + 1}")
                    return@Callable it
                }
                val started = System.currentTimeMillis()
                val bands = compressor.compressPage(
                    rasterizer.sourceFor(pdfPage),
                ) { done, total ->
                    if (closed.get() || isCancelled()) throw PrintCancelledException()
                    if (done % 20 == 0 || done == total) {
                        logger.log("  page ${pdfPage + 1}: band $done/$total")
                    }
                }
                if (closed.get() || isCancelled()) throw PrintCancelledException()
                cache[pdfPage] = bands
                logger.log(
                    "  page ${pdfPage + 1}: ${bands.sumOf { it.size } / 1024} KB " +
                        "in ${System.currentTimeMillis() - started}ms",
                )
                bands
            })
            futures[sheetIndex] = future
            return future
        }

        override fun close() {
            closed.set(true)
            futures.values.forEach { it.cancel(true) }
            futures.clear()
            executor.shutdownNow()
            try {
                executor.awaitTermination(3, TimeUnit.SECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }

        private companion object {
            const val CACHED_PAGES = 4
        }
    }
}
