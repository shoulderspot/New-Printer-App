package com.usbprint.core

/**
 * Picks a safe render resolution and quality for a job, given how much heap the phone actually has.
 * Pure arithmetic so it can be unit-tested without a device: see MemoryBudgetTest.
 */
object MemoryBudget {
    private val DPI_STEPS = listOf(300, 200, 150, 120, 100)

    /** Bytes one rendered sheet needs at [dpi], for a paper of [paperWmm] x [paperHmm], at [bytesPerPixel] (2 = RGB_565, 4 = ARGB_8888). */
    fun sheetBytes(paperWmm: Double, paperHmm: Double, dpi: Int, bytesPerPixel: Int): Long {
        val w = Math.round(paperWmm / 25.4 * dpi)
        val h = Math.round(paperHmm / 25.4 * dpi)
        return w * h * bytesPerPixel.toLong()
    }

    /**
     * Highest dpi (from [DPI_STEPS], capped at [targetDpi]) whose sheet, counting [concurrentSheets] of them in
     * memory at once (the sheet being drawn plus any intermediate full-page render), fits in [fractionOfHeap] of
     * [maxHeapBytes]. Never returns above [targetDpi] and never below the smallest step.
     */
    fun pickDpi(targetDpi: Int, paperWmm: Double, paperHmm: Double, maxHeapBytes: Long, bytesPerPixel: Int = 4,
                concurrentSheets: Int = 2, fractionOfHeap: Double = 0.30): Int {
        val budget = (maxHeapBytes * fractionOfHeap).toLong()
        for (dpi in DPI_STEPS) {
            if (dpi > targetDpi) continue
            if (sheetBytes(paperWmm, paperHmm, dpi, bytesPerPixel) * concurrentSheets <= budget) return dpi
        }
        return DPI_STEPS.last()
    }

    /** Quality is downgraded on its own for very large jobs: more pages means more total rendering and more chances to run low on memory. */
    fun recommendQuality(pageCount: Int, requested: Quality): Quality = when {
        pageCount > 120 -> Quality.DRAFT
        pageCount > 60 && requested == Quality.HIGH -> Quality.STANDARD
        else -> requested
    }

    /** Whether a job this size should render in half-memory RGB_565 instead of ARGB_8888 (no print bitmap needs transparency). */
    fun useLowMemoryBitmaps(pageCount: Int): Boolean = pageCount > 40
}
