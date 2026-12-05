# DS GAME PS4 HEN Controller Tester

**Developed by DS GAME | Created by RMD**

A dedicated PS4 HEN homebrew companion for testing DualShock 4 controllers. This project is maintained separately from the Android APK so the existing Android app remains frozen while the PS4 build is developed.

## Locked product scope
- Tes Tombol
- Tes Analog (same diagnostic intent as Android: X/Y, live position, drift, deadzone display, range/radius and 360° sweep)
- Tes L2/R2
- Tes Touchpad
- Tes Getaran

No reports, PDF, history, calibration, donation, or QRIS.

## Design
Follow DESIGN-SPEC.md and the approved second DS GAME mockup. Keep the DS GAME logo, gamepad icon, product name, and “Developed by DS GAME | Created by RMD” credit.

## Status
- [x] PS4 project isolated on its own branch
- [x] Product scope and visual reference documented
- [ ] Native PS4 input/rendering implementation
- [ ] Build OpenOrbis PKG in CI
- [ ] Verify on PS4 HEN hardware and each target firmware

**Important:** A PKG is not available yet. It will only be shared after a successful package build; HEN installation and hardware behavior must still be tested on a real console.
