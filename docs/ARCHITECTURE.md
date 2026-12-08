
## 10. Version 3: the 40+ page crash, and a snappier UI

### The crash

Symptom you reported: PDFs over ~40–45 pages render slowly, then the whole app dies about a second after rendering
finishes, and the copier's print screen flashes and disappears a second later.

**Diagnosis.** The print screen appearing means the job reached the printer, so the crash happens during or just
after upload, not before. That timing, plus the app dying outright rather than showing an error, pointed at an
out-of-memory kill: Android does not politely hand back an `Exception` for that, it throws `OutOfMemoryError`, and the
old code's `catch (e: Exception)` blocks do **not** catch `Error` subtypes — so the process just died. Looking further,
the live print preview (Print tab) could keep re-rendering a full-size sheet in the background while the real job was
also rendering one, doubling the peak memory used at the exact moment a big job was most likely to need all of it.

**What changed:**
1. **`MemoryBudget` (new, in `core/`, unit-tested):** given the phone's actual heap ceiling (`Runtime.maxMemory()`),
   picks the highest safe render resolution from a fixed ladder (300→200→150→120→100 dpi), and downgrades Draft/Standard/High
   automatically for jobs over 60 and 120 pages. Tested against several heap sizes (192 MB typical, 1 GB large-heap) and
   against pathological 1 KB heaps, which must still return a sane value rather than throw.
2. **`android:largeHeap="true"`** in the manifest — Android grants a noticeably bigger heap ceiling to apps that ask for it.
3. **Half-memory rendering for big jobs:** jobs over 40 pages switch to `RGB_565` bitmaps (half the bytes of the default
   `ARGB_8888`) and a smaller "render the whole page, then crop" cap, with a `System.gc()` nudge every 5 sheets.
4. **The preview no longer competes with the real job.** `MainViewModel.print()` now cancels and suppresses the live
   preview for the duration of printing, and only resumes it afterwards.
5. **`catch (e: Exception)` → `catch (t: Throwable)`** in every print/scan/job-action code path in the ViewModel, and inside
   `DocumentPrep.prepare` itself, which now also deletes the half-written output file on any failure. An `OutOfMemoryError`
   now surfaces as "Print failed: Out of memory while preparing this job (48 pages). Try fewer pages per job, lower quality,
   or fewer pages per sheet." instead of killing the app.
6. The job's notes now say when quality or resolution was reduced automatically, so it is visible rather than a silent change.

**What to test on the real phone:** reprint the same 40–45+ page PDF. Expect it to finish (possibly slower, and at a
visibly lower resolution for very large jobs) rather than crash. If it still crashes, send the page count and, if you can,
whether the phone shows a "USB Copier Print keeps stopping" system dialog (that confirms it's still a hard crash) versus
an in-app red error message (that means the catch is working but something else is still wrong) — that distinction tells
me which half of the fix to look at next.

### Snappier UI

The interface now uses spring-based motion throughout instead of static, instant state changes:
- Tabs slide and cross-fade when switching (`AnimatedContent` with a directional slide).
- Buttons and cards compress slightly when pressed and spring back (`pressScale`), rather than only showing the system ripple.
- Filter chips and navigation icons scale up slightly when selected.
- Thumbnails and the print preview show an animated shimmer placeholder while rendering, then cross-fade in, instead of
  popping in abruptly or sitting on a blank box.
- The printer status line, toner bars, copies counter and sheet counter animate between values instead of jump-cutting.
- Optional sections (custom scale %, numbering style, bypass-tray tip, overflow warning) expand/collapse with motion
  instead of appearing and disappearing instantly.

This part could not be compiled in this environment (no access to the Compose Maven repository here), unlike `core/`
and the non-UI Android layer, which are compiled and tested as described in §0. Expect to fix a small compile error or two
on first build; the ViewModel underneath it (state, the crash fix) does compile and is unchanged in shape.
