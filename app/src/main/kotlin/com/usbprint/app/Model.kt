package com.usbprint.app

import com.usbprint.core.*
import java.io.File

class Source(val file: File, val isPdf: Boolean, val name: String, val baseRotation: Int = 0)

data class PageEntry(
    val id: String,
    val source: Source,
    val pageIndex: Int,
    val label: String,
    val crop: CropRect? = null,
    val rotation: Int = 0,
    val scalePercent: Int = 100
) {
    val totalRotation get() = Geometry.normalizeRotation(source.baseRotation + rotation)
    val isEdited get() = crop != null || rotation != 0 || scalePercent != 100
}

data class JobSettings(
    val print: PrintOptions = PrintOptions(),
    val numbering: NumberStyle? = null,
    val densityPercent: Int = 100,
    val sharpenPercent: Int = 0,      // 0 = off, up to 100 = strong edge sharpening
    val documentMode: Boolean = false, // auto contrast + sharpen, for scanned documents / ID cards
    val rangeText: String = ""
) {
    fun select(entries: List<PageEntry>): List<PageEntry> {
        val ranges = PageRanges.parse(rangeText)
        if (ranges.isEmpty()) return entries
        val out = entries.filterIndexed { i, _ -> ranges.any { (i + 1) in it } }
        require(out.isNotEmpty()) { "The page range selects no pages (the list has ${entries.size})" }
        return out
    }
}

/** A fixed physical placement for one page on its own sheet, used by presets like "ID card". */
data class PagePlacement(val widthMm: Double, val heightMm: Double, val xMm: Double, val yMm: Double, val rotationDeg: Int = 0)

enum class LayoutPreset(val label: String, val placement: ((paperWmm: Double, paperHmm: Double) -> PagePlacement)?) {
    NONE("Automatic layout", null),
    ID_CARD("ID card (actual size, top-left)", { _, _ -> PagePlacement(85.6, 54.0, 6.0, 6.0) }),
    ID_CARD_CENTER("ID card (actual size, centred)", { w, h -> PagePlacement(85.6, 54.0, (w - 85.6) / 2, (h - 54.0) / 2) })
}
