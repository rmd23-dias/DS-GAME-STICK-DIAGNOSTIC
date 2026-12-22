# PS3 native input prototype

This folder now contains a first native PS3 controller-input implementation for DS GAME Stick Diagnostic, using the PSL1GHT `libpad` API.

## Build

Install the ps3dev toolchain and PSL1GHT SDK, then set `PSL1GHT` to the SDK installation path. From this directory:

```sh
make clean
make
make pkg
```

The package target follows the PSL1GHT sample Makefile convention. A successful build still needs package metadata inspection and installation/runtime validation on both HEN and CFW.

## Implemented in source

- Initializes PSL1GHT `libpad` and polls all seven controller ports.
- Detects controller connect/disconnect and clears transient diagnostic state on disconnect.
- Reads digital controls and both analog sticks from fresh controller reports.
- Reports pressure-sensitive values and capability flags when exposed by the controller/API.
- Collects left-stick neutral observations only from fresh reports and only while digital buttons are released; stale cached values are not counted as new samples.
- Offers a bounded vibration test: hold L1 + R1 + CROSS; motor output stops automatically after approximately 0.75 seconds and does not retrigger until the combo is released.

## Known limitations — not release-ready

- Current output is diagnostic text to the PSL1GHT stdout/TTY channel, not the final HDMI dashboard.
- The drift result is an observation from available neutral reports, not a calibrated hardware diagnosis. A dedicated on-screen neutral test and more robust sampling UX are still needed.
- The current vibration trigger is a development shortcut and must be replaced with a visible, deliberate on-screen test control before public release.
- Wireless DualShock 3 behavior depends on console pairing/firmware and must be tested on real hardware.
- HEN and CFW compatibility is not claimed until the exact PKG is installed and run on both.
- No PKG or SELF is included in this source commit. The current environment did not have `ppu-gcc` or a configured `PSL1GHT` installation, so a native build could not be run here.
