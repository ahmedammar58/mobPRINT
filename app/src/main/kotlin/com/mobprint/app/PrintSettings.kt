package com.mobprint.app

import dev.jenil.capt.PageGeometry
import dev.jenil.capt.PageOptions
import dev.jenil.capt.MediaKind

/** How a PDF page is placed on the sheet. */
enum class ScaleMode(val label: String) {
    /** Scale to fill the printable area, preserving aspect ratio. */
    FIT("Fit to page"),

    /** Render at true size; anything past the printable area is clipped. */
    ACTUAL("Actual size"),
    ;

    override fun toString() = label
}

/** Paper the printer is loaded with; the engine profile picks the bytes. */
enum class Media(val label: String, val kind: MediaKind) {
    PLAIN("Plain paper", MediaKind.PLAIN),
    THICK("Thick paper", MediaKind.THICK),
    THICK_H("Thick paper H", MediaKind.THICK_H),
    ENVELOPE("Envelope", MediaKind.ENVELOPE),
    ;

    override fun toString() = label
}

/**
 * Everything the user can change before pressing Print.
 *
 * Deliberately small: the printer has very few knobs that actually do
 * anything. Density is left at each engine profile's PPD default; the
 * settings here cover what the printer meaningfully supports.
 */
data class PrintSettings(
    val paperSize: String = "A4",
    val copies: Int = 1,
    val tonerSave: Boolean = false,
    val scaleMode: ScaleMode = ScaleMode.FIT,
    val media: Media = Media.PLAIN,
    /** Blank means every page. Otherwise "1-3,5,8-" style. */
    val pageRange: String = "",
) {
    val geometry: PageGeometry get() = PageGeometry.byName(paperSize)

    val pageOptions: PageOptions
        get() = PageOptions(
            media = media.kind,
            tonerSave = if (tonerSave) 1 else 0,
        )

    fun summary(): String = buildString {
        append(paperSize)
        append(", ").append(scaleMode.label.lowercase())
        if (copies > 1) append(", ").append(copies).append(" copies")
        if (tonerSave) append(", toner save")
        if (media != Media.PLAIN) append(", ").append(media.label.lowercase())
        if (pageRange.isNotBlank()) append(", pages ").append(pageRange)
    }
}
