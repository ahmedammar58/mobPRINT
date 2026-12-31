package dev.jenil.capt

/**
 * Per-model differences in CAPT engine behaviour.
 *
 * Captdriver drives all its CAPT printers through one job state machine,
 * but a few pieces are selected per model: how status is polled, which GPIO
 * blob initialises the engine, and what counts as "user pressed the button"
 * while waiting for a manual feed.
 *
 * The LBP3010 family profile follows captdriver's `lbp3010_ops`:
 *   - status is read with CHKXSTATUS only (`capt_get_xstatus_only`)
 *   - the GPIO init blob starts with 0x13 and is 16 bytes long
 *   - the wait-for-user loop looks at the nERROR flag
 *
 * The LBP2900 profile keeps the byte-exact behaviour verified by the
 * upstream life-battery app on real LBP2900 hardware.
 */
class ModelProfile(
    val name: String,
    /** Poll CHKXSTATUS only instead of the CHKSTATUS / CHKXSTATUS pair. */
    val xstatusOnly: Boolean,
    /** GPIO blob sent during the job prologue. */
    val gpioInit: ByteArray,
    /** GPIO blob sent to cancel a job / finish waiting for the user. */
    val gpioCancel: ByteArray,
    /** GPIO blob that blinks the LED while waiting for the user. */
    val gpioBlink: ByteArray,
    /** Wait-for-user ends on the nERROR flag instead of the button bit. */
    val waitUserUsesNError: Boolean,
    /** PPD/raster geometry family for this engine. */
    val geometryFamily: GeometryFamily,
    /** Ink density used when PageOptions.density is below zero. */
    val defaultDensity: Int,
    /**
     * Use the printer's BufLevel (extended-status byte 5) for page-data
     * back-pressure and fire StartPrint early when a page is larger than the
     * printer buffer (streaming mode).
     */
    val bufferLevelFlowControl: Boolean,
    /**
     * End the CAPT job and start a new one for every page.
     *
     * Upstream captdriver's LBP3010-family users reported that keeping
     * several pages inside one job makes the printer hang; the documented
     * workaround is one job per page. Slower, but reliable. LBP2900 keeps
     * the multi-page behaviour that was verified on real hardware.
     */
    val singlePageJobs: Boolean = false,
) {
    /** Media-type byte for the page-parameter block (PPD cupsMediaType). */
    fun mediaCode(kind: MediaKind): Int = when (geometryFamily) {
        GeometryFamily.LBP2900 -> when (kind) {
            MediaKind.PLAIN -> 0x00
            MediaKind.THICK -> 0x01
            MediaKind.THICK_H -> 0x03
            MediaKind.TRANSPARENCY -> 0x04
            MediaKind.ENVELOPE -> 0x06
        }
        GeometryFamily.LBP3010 -> when (kind) {
            MediaKind.PLAIN -> 0x01
            MediaKind.THICK -> 0x04
            MediaKind.THICK_H -> 0x05
            MediaKind.TRANSPARENCY -> 0x18
            MediaKind.ENVELOPE -> 0x14
        }
    }

    /** Fuser mode byte for the page-parameter block. */
    fun fuserMode(kind: MediaKind): Int = when (geometryFamily) {
        GeometryFamily.LBP2900 -> when (kind) {
            MediaKind.PLAIN, MediaKind.THICK -> 0x01
            MediaKind.THICK_H -> 0x02
            MediaKind.TRANSPARENCY -> 0x13
            MediaKind.ENVELOPE -> 0x1C
        }
        GeometryFamily.LBP3010 -> when (kind) {
            MediaKind.PLAIN -> 0x01
            MediaKind.THICK, MediaKind.THICK_H -> 0x02
            MediaKind.TRANSPARENCY -> 0x13
            MediaKind.ENVELOPE -> 0x1C
        }
    }

    companion object {
        /** LBP2900 / LBP3000. Verified on real hardware by the reference app. */
        val LBP2900 = ModelProfile(
            name = "LBP2900/LBP3000 (legacy status)",
            xstatusOnly = false,
            // The reference app sends 16 zero bytes here and it works.
            gpioInit = ByteArray(16),
            gpioCancel = ByteArray(12),
            gpioBlink = byteArrayOf(
                0x00, 0x00, 0x01, 0x02, 0x01, 0x00, 0x00, 0x00,
                0x00, 0x00, 0x01, 0x00,
            ),
            waitUserUsesNError = false,
            geometryFamily = GeometryFamily.LBP2900,
            defaultDensity = 0,
            bufferLevelFlowControl = false,
        )

        /**
         * LBP3010 / LBP3018 / LBP3050 / LBP3100 / LBP3108 / LBP3150.
         * Registered in captdriver with `lbp3010_ops` as EXPERIMENTAL.
         */
        val LBP3010 = ModelProfile(
            name = "LBP3010 family (XSTATUS only)",
            xstatusOnly = true,
            gpioInit = byteArrayOf(
                0x13, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            ),
            gpioCancel = byteArrayOf(
                0x13, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            ),
            gpioBlink = byteArrayOf(
                0x31, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            ),
            waitUserUsesNError = true,
            geometryFamily = GeometryFamily.LBP3010,
            defaultDensity = 7,
            bufferLevelFlowControl = true,
            singlePageJobs = true,
        )
    }
}
