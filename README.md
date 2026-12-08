# USB Copier Print (Android) – wired printing to a Xerox copier

See `docs/ARCHITECTURE.md` for the design, wireframes, mapping tables, the crash-fix writeup, and the real-printer test checklist.

## Build the APK without installing Android Studio
1. Create a free GitHub repository and upload this whole folder (keep `.github/workflows/build-apk.yml`).
2. Open **Actions → Build APK → Run workflow**. It runs the protocol + editing + memory self-tests, then builds the APK.
3. Download the `app-debug-apk` artifact, copy `app-debug.apk` to the phone, allow "install unknown apps", install over the old version.

## Build locally (needs JDK 17 + Android SDK)
```
./gradlew :core:selfTest        # 117 checks, no phone needed
./gradlew :app:assembleDebug    # APK in app/build/outputs/apk/debug/
```

## Layout
```
core/  pure Kotlin protocol stack (IPP, HTTP-over-USB, eSCL, PWG raster, PJL, crop/layout math, memory budget) + self-tests with a fake Xerox-style printer
app/   Android app: USB host, session, document preparation, Compose UI
docs/  ARCHITECTURE.md, sample-test-page.pdf
```
Status: core logic is tested (117 checks across 3 suites), the non-UI Android layer and the ViewModel compile against the Android 34 SDK; the Compose screens could not be compiled here (no access to the Compose Maven repo from this environment) and nothing has been tried on a real copier yet.
