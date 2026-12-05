# DS GAME — PS4 HEN Controller Tester

**Product name:** DS GAME PS4 HEN Controller Tester  
**Brand credit:** Developed by DS GAME | Created by RMD  
**Target:** PS4 homebrew package (PKG), intended for HEN environments.

This is a separate PS4 project. The Android application and its build pipeline remain unchanged.

## Locked visual direction

Follow the approved second mockup as closely as practical:
- Dark navy / black background with electric-blue and cyan neon edges.
- DS GAME gamepad logo and the exact product name in the header.
- Matching application icon (512×512 icon0 asset) and in-app logo.
- Rounded rectangular test panels, consistent iconography and typography.
- Compact dashboard: Tes Tombol, Tes Analog, Tes L2/R2, Tes Touchpad, Tes Getaran.
- Branding footer: “DS GAME — Play • Test • Enjoy”.
- Credit: “Developed by DS GAME | Created by RMD”.

The mockup is the visual reference, not a claim that the final runtime already matches pixel-for-pixel. Layout will be tuned against a real PS4 display.

## Scope — only controller tests

1. **Tes Tombol:** live state for Cross, Circle, Square, Triangle, D-pad, L1/R1, L2/R2, L3/R3, Options, and touchpad click.
2. **Tes Analog:** independent left/right stick pads; live dot position; numeric X/Y; raw center stability; drift indicator; deadzone display; max radius/range; 36-sector 360° sweep coverage.
3. **Tes L2/R2:** live analog percentage and bar where the controller API exposes analog trigger values; otherwise clearly show digital pressed/released.
4. **Tes Touchpad:** touch contact, finger count, coordinates, and click state only where reported by the controller/API.
5. **Tes Getaran:** explicit user-triggered short vibration test with stop/timeout.

## Explicit exclusions

No PDF, report, report history, service notes, donation/QRIS, calibration, saved calibration profiles, or unrelated settings.

## Input and diagnostic rules

- Use PS4 controller input via OpenOrbis libScePad (scePadOpen, scePadRead, scePadClose) and verify API behavior on hardware.
- The OpenOrbis Pad data definitions expose button bits, 8-bit stick axes, analog L2/R2, touchpad contacts, orientation, acceleration and angular velocity. Runtime support still requires real-console validation.
- Normalize stick axes to a documented -1.0…+1.0 range. Keep raw and deadzone-adjusted values separate so drift remains visible.
- Drift thresholds must be labelled as an initial software indication, not a definitive hardware diagnosis. Do not silently auto-center or calibrate.
- Deadzone is displayed for interpretation only; no calibration flow and no persistent profile.
- Mark 360° sectors only when actual stick input enters the sector. Do not simulate completion.
- Unsupported or unavailable controller fields must show “Tidak didukung / tidak terbaca”, never fabricated values.
- Vibration must only run after the user selects the test.

## Build and release gates

- Build with OpenOrbis PS4 Toolchain and package with its GP4/PKG tooling.
- Produce an installable PKG artifact only after CI build succeeds.
- Test installation, controller input, UI scaling, touchpad, triggers, and vibration on a physical PS4 HEN console.
- Firmware compatibility (9.00, 11.00, 13.02, 13.52) is a test matrix, not a guarantee until each environment is verified.
