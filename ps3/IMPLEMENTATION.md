# PS3 native input prototype

This folder contains the first native PS3 controller-input implementation for DS GAME Stick Diagnostic.

## Build

Install the ps3dev toolchain and PSL1GHT SDK, then set `PSL1GHT` to the SDK installation path. From this directory:

```sh
make clean
make
make pkg
```

The package target follows the PSL1GHT sample Makefile convention. A successful build still needs package metadata inspection and installation/runtime validation on both HEN and CFW.

## Implemented in this prototype

- Initializes PSL1GHT `libpad` and polls all seven controller ports.
- Detects controller connect/disconnect and clears stale state on disconnect.
- Reads digital controls and both analog sticks.
- Reports pressure/vibration capability flags when the PS3 API exposes them.
- Collects neutral-period left-stick samples and reports an observation only; it is not a calibrated hardware diagnosis.
- Offers a bounded vibration test: hold L1 + R1 + CROSS; motor output is stopped automatically.

## Known limitations — not release-ready

- Current output is diagnostic text to the PSL1GHT stdout/TTY channel, not the final HDMI dashboard.
- The drift observation currently samples the last known analog position; it is meaningful only when the controller reports updated values and must be refined with a dedicated neutral sampling workflow.
- Wireless DualShock 3 behavior depends on console pairing/firmware and must be tested on real hardware.
- HEN and CFW compatibility is not claimed until the exact PKG is installed and run on both.
- No PKG or SELF is included in this source commit.
