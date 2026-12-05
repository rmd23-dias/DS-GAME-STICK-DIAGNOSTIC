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
- SDL2-based 1280x720 interface and controller event loop.
- Five compact pages, button indicators, dual stick visualization and trigger bars.
- Vibration is only triggered by the user and is time-limited.
- Touchpad details are explicitly not fabricated; this first pass does not yet read touch coordinates/contact count.
- The current stick test uses SDL controller axes. Raw center/drift values are displayed separately from deadzone-adjusted dot position.

## Build prerequisites
Install OpenOrbis PS4 Toolchain and its SDL2 port, then set `OO_PS4_TOOLCHAIN` to the toolchain root. Run `make` from this directory. The upstream OpenOrbis SDL2 sample links SDL2 and `libScePad`; package creation also requires valid `sce_sys/icon0.png`, `param.sfo` and `eboot.bin`.

## Not yet verified
This is source code, not a released PKG. It has not yet been compiled with the OpenOrbis SDK or tested on a PS4/HEN console. Firmware targets 9.00, 11.00, 13.02 and 13.52 remain an unverified test matrix.
