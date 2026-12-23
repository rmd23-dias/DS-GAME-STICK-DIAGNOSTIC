# PS3 native dashboard implementation

## Rendering
- Uses PSL1GHT RSX video output and double-buffered framebuffers.
- Uses the PSL1GHT sample debug-font renderer and its shader sources for on-screen text.
- Chooses an available supported output mode (1080p, 720p, 480p or 576p according to console availability).
- Dashboard refresh target is approximately 60 frames per second.

## Input and diagnostics
- Initializes PSL1GHT libpad and polls all seven controller ports.
- Detects connect/disconnect and clears stale state on disconnect.
- Shows live digital controls, both analog stick coordinates and pressure values.
- Uses left/right D-pad edge input on the first connected controller to select which port is displayed.
- Drift observation uses fresh neutral reports only; it is explicitly not a calibrated diagnosis.
- Vibration test is bounded and auto-stops after approximately 0.75 seconds.

## Build
From this directory, with the PSL1GHT toolchain configured:
```sh
make clean
make
make pkg
```

The GitHub Actions workflow performs the same build with a prebuilt PSL1GHT toolchain and uploads the resulting PKG artifact.

## Current limitations
- The screen uses a lightweight debug-font renderer. It is a functional first dashboard pass, not a polished commercial UI with custom vector panels or graphical analog gauges.
- The exact artifact must be checked on actual hardware. CI success confirms compilation and package generation, not PS3 installation or runtime compatibility.
- Test CFW and HEN separately, with both wired and Bluetooth DualShock controllers.
