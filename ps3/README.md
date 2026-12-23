# DS GAME Stick Diagnostic — PlayStation 3

**DS GAME | Created by RMD**

Separate native PS3 homebrew target. Android APK and PS4 targets are not modified.

## Dashboard implementation
- Native HDMI output through PSL1GHT RSX with automatic supported video resolution selection.
- DS GAME dark dashboard with live controller-port status and a selectable active port.
- Live digital button states, left/right analog coordinates, pressure values, and controller connection state.
- Neutral left-stick sampling with a cautious drift observation label.
- Bounded vibration test: hold L1 + R1 + CROSS; motor output automatically stops after approximately 0.75 seconds.
- Port selection uses left/right on the first connected controller; controller input remains polled separately from the display loop.

## Build
The GitHub Actions workflow builds a native SELF and installable PKG using the PSL1GHT toolchain. Output artifact is attached to the successful Actions run.

## Validation status
- [x] Dedicated PS3 development branch.
- [x] Native DualShock input polling prototype.
- [x] RSX HDMI dashboard source and debug-font renderer integrated.
- [x] CI build workflow configured.
- [ ] Confirm latest dashboard source compiles and package artifact is produced.
- [ ] Inspect package metadata, content ID and SELF.
- [ ] Install and launch on physical PS3 CFW.
- [ ] Install and launch on physical PS3 HEN.
- [ ] Validate wired and Bluetooth controllers, reconnect, analog sweep, drift sampling and vibration stop.

## Important
The dashboard implementation is now in the source tree, but it is not release-ready until the new CI build succeeds and the PKG is installed and exercised on physical hardware. No CFW/HEN compatibility claim is made before those tests. Drift is an observation, not hardware calibration or a definitive diagnosis.
