# DS GAME PS4 HEN Controller Tester

**Developed by DS GAME | Created by RMD**

Dedicated PS4 homebrew controller tester. The Android application is intentionally untouched; this work stays on `ps4-hen-controller-tester`.

## Locked scope
- Button test
- Independent left/right analog test with live dot, raw X/Y, deadzone visualization and center drift indication
- L2/R2 analog percentage when exposed by the controller
- Touchpad capability information
- Short user-triggered vibration test

No reports, PDF, history, calibration, donation, QRIS or unrelated settings.

## First native implementation committed
- SDL2-based interface and controller event loop.
- Five compact pages, button indicators, dual stick visualization and trigger bars.
- Vibration is only triggered by the user and is time-limited.
- Touchpad details are explicitly not fabricated; touch coordinates/contact count are not yet implemented in this first pass.
- The current stick test uses SDL controller axes.

## Packaging
The GitHub Actions workflow stages the official OpenOrbis SDL2 sample package files:
- `sce_module/libc.prx`
- `sce_module/libSceFios2.prx`
- `sce_sys/about/right.prx`

The package build must pass `PkgTool.Core pkg_validate --verbose` before the PKG artifact is uploaded.

## Not yet verified
A successful CI build is not proof of runtime compatibility. The PKG must still be installed and launched on a real PS4 HEN console. Firmware targets 9.00, 11.00, 13.02 and 13.52 remain an unverified test matrix.
