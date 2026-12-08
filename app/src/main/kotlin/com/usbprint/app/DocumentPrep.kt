package com.usbprint.app

import android.content.Context
import android.graphics.Bitmap
import com.usbprint.core.*
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/**
 * Turns the page list into the bytes the printer receives.
 * An untouched PDF is passed straight through (vector quality). Anything edited, merged, numbered or scaled is
 * rendered here. For large jobs, resolution and bitmap format are chosen by [MemoryBudget] from the phone's actual
 * heap limit, so a 40+ page job degrades gracefully instead of running out of memory.
 */
class DocumentPrep(private val ctx: Context) {
    class Prepared(val file: File, val mime: String, val sheets: Int, val options: PrintOptions, val notes: List<String>)

    private val cache = File(ctx.cacheDir, "print").apply { mkdirs() }

    fun prepare(all: List<PageEntry>, js: JobSettings, caps: PrinterCaps, progress: (done: Int, total: Int) -> Unit = { _, _ -> }): Prepared {
        val entries = js.select(all)
        if (entries.isEmpty()) throw IOException("There are no pages to print")
        val o = js.print
        val out = File(cache, "job.out")
        try {
            PageLoader().use { loader ->
                val first = entries[0].source
                val untouched = first.isPdf && entries.all { it.source === first && !it.isEdited } &&
                    entries.map { it.pageIndex } == (0 until loader.pageCount(first.file)).toList() &&
                    js.numbering == null && js.densityPercent == 100 && o.scaling != ScalingChoice.CUSTOM &&
                    (o.numberUp <= 1 || o.numberUp in caps.numberUp) && caps.acceptsPdf
                if (untouched) return Prepared(first.file, "application/pdf", entries.size, o, emptyList())

                val toPdf = caps.acceptsPdf
                if (!toPdf && !caps.acceptsPwgRaster) throw IOException("This printer accepts neither PDF nor PWG raster over IPP; the PCL/PostScript fallback is not implemented yet.")
                val paper = o.paper ?: MediaSize.named("iso_a4_210x297mm")!!
                val pw = paper.widthHundredthMm / 100.0; val ph = paper.heightHundredthMm / 100.0

                // --- memory-safe resolution / quality, based on the phone's real heap and this job's size
                val maxHeap = Runtime.getRuntime().maxMemory()
                val lowMem = MemoryBudget.useLowMemoryBitmaps(entries.size)
                val bpp = if (lowMem) 2 else 4
                val config = if (lowMem) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
                val quality = MemoryBudget.recommendQuality(entries.size, o.quality)
                val targetDpi = if (quality == Quality.DRAFT) 150 else 300
                val dpi = if (!toPdf && caps.rasterResolutions.isNotEmpty())
                    caps.rasterResolutions.map { it.first }.filter { it <= 300 }.minByOrNull { Math.abs(it - targetDpi) } ?: caps.rasterResolutions.minOf { it.first }
                else MemoryBudget.pickDpi(targetDpi, pw, ph, maxHeap, bytesPerPixel = bpp)
                loader.maxFullPagePx = if (lowMem) 2200 else 4096

                val n = if (o.numberUp in setOf(1, 2, 4, 6, 9, 16)) o.numberUp else 1
                val grayOut = o.color != ColorChoice.FULL_COLOR
                val rs = RenderSettings(o.scaling, o.customScalePercent, n, grayOut, js.densityPercent, js.numbering, config)
                val renderer = SheetRenderer(loader)
                val groups = entries.chunked(n)
                val gray8 = grayOut && (caps.rasterTypes.isEmpty() || "sgray_8" in caps.rasterTypes)
                val threshold = o.color == ColorChoice.BLACK_WHITE && "bi-level" !in caps.colorModes
                val jpegQuality = if (quality == Quality.HIGH) 92 else if (quality == Quality.DRAFT) 72 else 85

                BufferedOutputStream(out.outputStream(), 1 shl 16).use { os ->
                    val pdf = if (toPdf) JpegPdfWriter(os) else null
                    if (!toPdf) PwgRaster.start(os)
                    var number = 1
                    groups.forEachIndexed { gi, group ->
                        progress(gi, groups.size)
                        val sheet = renderer.render(group, number, entries.size, pw, ph, dpi, rs)
                        number += group.size
                        val bmp = sheet.bitmap
                        try {
                            if (pdf != null) {
                                val jb = ByteArrayOutputStream()
                                bmp.compress(Bitmap.CompressFormat.JPEG, jpegQuality, jb)
                                pdf.addPage(bmp.width * 72.0 / dpi, bmp.height * 72.0 / dpi, jb.toByteArray(), bmp.width, bmp.height)
                            } else {
                                val spec = PwgRaster.PageSpec(bmp.width, bmp.height, dpi, dpi, gray8, duplex = o.sides != Sides.ONE_SIDED, tumble = o.sides == Sides.SHORT_EDGE, totalPages = groups.size)
                                val px = IntArray(bmp.width)
                                PwgRaster.writePage(os, spec) { y -> bmp.getPixels(px, 0, bmp.width, 0, y, bmp.width, 1); toRow(px, gray8, threshold) }
                            }
                        } finally { bmp.recycle() }
                        if (lowMem && gi % 5 == 4) System.gc() // give the native heap a chance to reclaim before the next large sheet
                    }
                    pdf?.finish()
                    progress(groups.size, groups.size)
                }
                val notes = arrayListOf("Rendered on the phone at $dpi dpi" + if (n > 1) ", $n pages per sheet" else "")
                if (lowMem) notes += "This is a large job (${entries.size} pages): resolution and memory use were reduced automatically to print reliably."
                if (quality != o.quality) notes += "Quality automatically reduced to ${quality.name.lowercase()} for this large job"
                val sent = o.copy(numberUp = 1, pageRanges = emptyList(), scaling = ScalingChoice.ACTUAL, customScalePercent = 100, paper = paper, quality = quality)
                return Prepared(out, if (toPdf) "application/pdf" else "image/pwg-raster", groups.size, sent, notes)
            }
        } catch (t: Throwable) {
            out.delete()
            if (t is OutOfMemoryError) throw IOException("Out of memory while preparing this job (${entries.size} pages). Try fewer pages per job, lower quality, or fewer pages per sheet.", t)
            throw t
        }
    }

    private fun toRow(px: IntArray, gray: Boolean, threshold: Boolean): ByteArray {
        if (gray) return ByteArray(px.size) { i ->
            val c = px[i]
            val g = (android.graphics.Color.red(c) * 299 + android.graphics.Color.green(c) * 587 + android.graphics.Color.blue(c) * 114) / 1000
            (if (threshold) (if (g < 128) 0 else 255) else g).toByte()
        }
        val out = ByteArray(px.size * 3)
        for (i in px.indices) { val c = px[i]; out[i * 3] = android.graphics.Color.red(c).toByte(); out[i * 3 + 1] = android.graphics.Color.green(c).toByte(); out[i * 3 + 2] = android.graphics.Color.blue(c).toByte() }
        return out
    }
}
