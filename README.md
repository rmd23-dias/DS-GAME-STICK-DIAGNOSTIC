# DS GAME Stick Diagnostic

**Developed by DS GAME | Created by RMD**

Controller testing and service reports for Android, with planned companion packages for PlayStation 3 and PlayStation 4.

## Project status
- [x] Product requirements documented
- [x] Android application foundation added
- [ ] Test on physical Android devices and controllers
- [ ] Add original DS GAME QRIS image and verify scan readability
- [x] Local test history (up to 20 entries) and PDF export\n- [x] Controller code/name and service inspection/repair notes in reports
- [ ] PS3 and PS4 console packages

## Platforms
- Android APK: USB OTG and Bluetooth HID controller tests, service history, donation screen.
- PS3 PKG: CFW and HEN, subject to SDK/toolchain and hardware validation.
- PS4 PKG: HEN 9.00, 11.00, 13.02, and 13.52, subject to compatible SDK/toolchain and device testing.

## Build
Open in Android Studio and build the app module. Uses Gradle Kotlin DSL and Jetpack Compose.

## Technical notes
- Android input support varies by controller, adapter, Android version, and Bluetooth stack.
- Calibration profiles are app-side references; they do not rewrite controller firmware or guarantee correction in every game.
- Smart Diagnosis suggests likely inspection points; it cannot confirm component or IC failure without physical inspection and measurement.
- QRIS must remain the exact official merchant image. Do not crop, recolor, redraw, or overlay QR modules. Verify with a payment app before release.
- No APK or console PKG is release-ready until built and tested on real hardware.
