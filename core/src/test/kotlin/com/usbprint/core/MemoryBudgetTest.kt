package com.usbprint.core

private var p2 = 0
private var f2 = 0
private fun c(name: String, cond: Boolean, detail: String = "") { if (cond) { p2++; println("  PASS  $name") } else { f2++; println("  FAIL  $name  $detail") } }

fun main() {
    println("Memory budget")
    val a4 = 210.0 to 297.0
    c("A4 @300dpi ARGB sheet is ~34 MB", MemoryBudget.sheetBytes(a4.first, a4.second, 300, 4) / 1_000_000 in 33..36)
    c("A4 @300dpi RGB_565 sheet is half that", MemoryBudget.sheetBytes(a4.first, a4.second, 300, 2) == MemoryBudget.sheetBytes(a4.first, a4.second, 300, 4) / 2)

    val small = 192L * 1024 * 1024   // a typical default Android heap
    val large = 1024L * 1024 * 1024  // largeHeap on a modern phone
    c("tiny heap forces a lower dpi than the target", MemoryBudget.pickDpi(300, a4.first, a4.second, small) < 300)
    c("large heap allows the full target dpi", MemoryBudget.pickDpi(300, a4.first, a4.second, large) == 300)
    c("never exceeds the requested target", MemoryBudget.pickDpi(150, a4.first, a4.second, large) <= 150)
    c("RGB_565 allows a higher dpi than ARGB on the same heap", MemoryBudget.pickDpi(300, a4.first, a4.second, small, bytesPerPixel = 2) >=
        MemoryBudget.pickDpi(300, a4.first, a4.second, small, bytesPerPixel = 4))
    c("result is always one of the defined steps", listOf(300, 200, 150, 120, 100).contains(MemoryBudget.pickDpi(300, a4.first, a4.second, small)))
    c("extremely tiny heap still returns a value, never throws/crashes", MemoryBudget.pickDpi(300, a4.first, a4.second, 1024) == 100)
    c("more concurrent sheets forces a lower (or equal) dpi", MemoryBudget.pickDpi(300, a4.first, a4.second, small, concurrentSheets = 4) <=
        MemoryBudget.pickDpi(300, a4.first, a4.second, small, concurrentSheets = 1))

    c("short job keeps the requested quality", MemoryBudget.recommendQuality(10, Quality.HIGH) == Quality.HIGH)
    c("61-page job downgrades High to Standard", MemoryBudget.recommendQuality(61, Quality.HIGH) == Quality.STANDARD)
    c("61-page job leaves Standard alone", MemoryBudget.recommendQuality(61, Quality.STANDARD) == Quality.STANDARD)
    c("121-page job forces Draft regardless", MemoryBudget.recommendQuality(121, Quality.HIGH) == Quality.DRAFT)
    c("40 pages is still full quality/memory", !MemoryBudget.useLowMemoryBitmaps(40) && MemoryBudget.useLowMemoryBitmaps(41))

    println("\n$p2 passed, $f2 failed")
    if (f2 > 0) kotlin.system.exitProcess(1)
}
