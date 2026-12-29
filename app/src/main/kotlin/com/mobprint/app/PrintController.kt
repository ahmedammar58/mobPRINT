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
import dev.jenil.capt.Sleeper

/**
 * Ties the pieces together: open the document, rasterise it, compress it,
 * and drive the CAPT job over USB.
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
     * @throws Exception on any failure; the message is fit for the log.
     */
    fun print(
        device: UsbDevice,
        uri: Uri,
        settings: PrintSettings = PrintSettings(),
        mode: ProtocolMode = ProtocolMode.AUTO,
    ) {
        val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        val transport = UsbCaptTransport.open(manager, device, logger)
        try {
            val session = CaptSession(transport, logger)

            val deviceId = session.deviceId()
            val model = ModelProfiles.parseModel(deviceId)
            val profile = ModelProfiles.select(device, model, mode)
            logger.log("device ID: $deviceId")
            logger.log("model: $model")
            logger.log("engine profile: ${profile.name} (${device.vendorId.toString(16)}:${device.productId.toString(16)})")
            val geometry = PageGeometry.forFamily(profile.geometryFamily, settings.paperSize)
            logger.log(
                "geometry: ${geometry.name}, line=${geometry.lineSize}B, raster=${geometry.rasterBytesPerLine}B, " +
                    "bands=${geometry.bandCount}x${geometry.bandSize} lines, " +
                    "margins=${geometry.marginWidth}/${geometry.marginHeight}pt",
            )
            val shortModel = model.substringBefore('/').trim()
            if (model.isNotEmpty() && supportedModels.none { model.uppercase().contains(it) }) {
                logger.log("warning: '$shortModel' is not a model this app was built for; trying anyway")
            }

            val job = Lbp2900Job(
                session = session,
                geometry = geometry,
                options = settings.pageOptions,
                logger = logger,
                sleeper = Sleeper.REAL,
                profile = profile,
            )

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

                    val source = object : Lbp2900Job.PageSource {
                        override val pageCount = sheets.size

                        override fun bandsForPage(index: Int): List<ByteArray> {
                            val pdfPage = sheets[index]
                            logger.log("rasterising page ${pdfPage + 1} (sheet ${index + 1}/${sheets.size})...")
                            val started = System.currentTimeMillis()
                            val bands = compressor.compressPage(
                                rasterizer.sourceFor(pdfPage),
                            ) { done, total ->
                                if (done % 20 == 0 || done == total) logger.log("  band $done/$total")
                            }
                            val elapsed = System.currentTimeMillis() - started
                            logger.log("  compressed to ${bands.sumOf { it.size } / 1024} KB in ${elapsed}ms")
                            return bands
                        }
                    }

                    job.print(source)
                    logger.log("done")
                }
            }
        } catch (t: Throwable) {
            logger.log("ERROR: ${t.message}")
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
}
