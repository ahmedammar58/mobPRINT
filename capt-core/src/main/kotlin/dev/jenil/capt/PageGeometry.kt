package dev.jenil.capt

/**
 * Page geometry for CAPT printers at 600dpi.
 *
 * These numbers are not guesses. The upstream driver gets them from CUPS,
 * so they were obtained by compiling captdriver's `canon-lbp.drv` with
 * `ppdc` and running CUPS's own `cupsRasterInterpretPPD()` against the
 * resulting PPD — the exact call chain a real print job goes through.
 *
 * Two quirks worth knowing, both faithful to upstream:
 *
 *  1. [lineSize] is NOT the raster's bytes-per-line. Upstream sets it from
 *     `header->PageSize[0]`, the page WIDTH IN POINTS. For the LBP2900 that
 *     is 595 while the raster line is 591 bytes; for the LBP3010 family it
 *     is 595 while the raster line is 592 bytes. The raster is centred
 *     inside that wider line, giving a 2-byte (LBP2900) or 1-byte (LBP3010)
 *     left shift. Reproducing this is mandatory: the printer is told
 *     [lineSize], so a "corrected" value skews every scanline.
 *
 *  2. Upstream's media-size lookup compares against `header->MediaType`
 *     ("Plain") rather than the page size name, so no case ever matches and
 *     the code always falls through to A4's 0x02. That means A4 is the only
 *     size with real-world mileage; the other codes here come from the
 *     source table but have never actually been exercised.
 *
 * The LBP3010 family (LBP3010/3018/3050/3100/3108/3150) uses its own PPD
 * values: 160-line bands, 4.7095835 mm hardware margins and a 592-byte A4
 * raster line. See [A4_LBP3010].
 */
data class PageGeometry(
    val name: String,
    /** Media size code sent in page parameters byte 4. */
    val sizeCode: Int,
    /** Bytes per line in the band buffer handed to the compressor. */
    val lineSize: Int,
    /** Total scanlines in the page. */
    val numLines: Int,
    /** Printable width in pixels at 600dpi. */
    val paperWidth: Int,
    /** Printable height in pixels at 600dpi. */
    val paperHeight: Int,
    /** Bottom margin in points, as CUPS reports it. */
    val marginHeight: Int,
    /** Left margin in points, as CUPS reports it. */
    val marginWidth: Int,
    /** Bytes per line of actual raster data ((paperWidth + 7) / 8). */
    val rasterBytesPerLine: Int,
    /** Scanlines per band. */
    val bandSize: Int = 70,
) {
    /** Left shift applied when centring the raster in the wider line. */
    val shiftBytes: Int get() = (lineSize - rasterBytesPerLine) / 2

    /** Number of bands in a full page; the last one may be short. */
    val bandCount: Int get() = (numLines + bandSize - 1) / bandSize

    fun linesInBand(index: Int): Int {
        val start = index * bandSize
        return minOf(bandSize, numLines - start)
    }

    init {
        require(lineSize >= rasterBytesPerLine) { "lineSize must not be narrower than the raster" }
        require(bandSize > 0 && numLines > 0)
    }

    companion object {
        /**
         * A4 at 600dpi with the driver's 5mm hardware margins.
         * The only size with real-world confirmation — see note (2) above.
         */
        val A4 = PageGeometry(
            name = "A4",
            sizeCode = 0x02,
            lineSize = 595,
            numLines = 6780,
            paperWidth = 4722,
            paperHeight = 6780,
            marginHeight = 14,
            marginWidth = 14,
            rasterBytesPerLine = 591,
        )

        /** US Letter. Derived the same way, but untested against hardware. */
        val LETTER = PageGeometry(
            name = "Letter",
            sizeCode = 0x0D,
            lineSize = 612,
            numLines = 6364,
            paperWidth = 4864,
            paperHeight = 6364,
            marginHeight = 14,
            marginWidth = 14,
            rasterBytesPerLine = 608,
        )

        val ALL = listOf(A4, LETTER)

        fun byName(name: String): PageGeometry =
            ALL.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: A4

        /**
         * LBP3010-family A4, as produced from its PPD:
         * HWMargins 4.7095835 mm -> 13 pt in the raster header,
         * cupsWidth/cupsHeight 4736 x 6794 px, cupsBytesPerLine 592,
         * PageSize[0] 595, cupsRowCount 160.
         */
        val A4_LBP3010 = PageGeometry(
            name = "A4",
            sizeCode = 0x02,
            lineSize = 595,
            numLines = 6794,
            paperWidth = 4736,
            paperHeight = 6794,
            marginHeight = 13,
            marginWidth = 13,
            rasterBytesPerLine = 592,
            bandSize = 160,
        )

        /** LBP3010-family Letter, derived the same way from the same PPD. */
        val LETTER_LBP3010 = PageGeometry(
            name = "Letter",
            sizeCode = 0x0D,
            lineSize = 612,
            numLines = 6378,
            paperWidth = 4878,
            paperHeight = 6378,
            marginHeight = 13,
            marginWidth = 13,
            rasterBytesPerLine = 610,
            bandSize = 160,
        )

        private val LBP3010_ALL = listOf(A4_LBP3010, LETTER_LBP3010)

        /** The geometry the given printer family's PPD yields for [name]. */
        fun forFamily(family: GeometryFamily, name: String): PageGeometry =
            when (family) {
                GeometryFamily.LBP2900 -> byName(name)
                GeometryFamily.LBP3010 ->
                    LBP3010_ALL.firstOrNull { it.name.equals(name, ignoreCase = true) }
                        ?: A4_LBP3010
            }
    }
}

enum class GeometryFamily {
    /** LBP2900 / LBP3000 PPD: 70-line bands, 5 mm margins. */
    LBP2900,

    /** LBP3010/3018/3050/3100/3108/3150 PPD: 160-line bands, 4.71 mm margins. */
    LBP3010,
}

/** User-facing paper kind; each [ModelProfile] maps it to its own engine code. */
enum class MediaKind {
    PLAIN,
    THICK,
    THICK_H,
    TRANSPARENCY,
    ENVELOPE,
}

/** Per-page options that map onto the page-parameter block. */
data class PageOptions(
    /** Paper kind; [ModelProfile] supplies the model-specific byte values. */
    val media: MediaKind = MediaKind.PLAIN,
    /** Toner save: 0 off, 1 on. */
    val tonerSave: Int = 0,
    /**
     * Print density 0..15; -1 asks the model profile for its default.
     * The LBP2900 PPD exposes no density control, so a real CUPS job sends
     * 0; the LBP3010 PPD defaults to 7.
     */
    val density: Int = -1,
    /** Wait for the user to reload paper between sides. */
    val manualDuplex: Boolean = false,
) {
    /** 0x11 at 600dpi; 0x81 would signal the 400dpi mode. */
    val mediaAdapt: Int get() = 0x11
}
