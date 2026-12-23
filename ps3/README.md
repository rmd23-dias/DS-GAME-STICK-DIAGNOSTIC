# DS GAME Stick Diagnostic — PlayStation 3

**DS GAME | Created by RMD**

This is a separate PS3 homebrew target. It does not modify the Android APK or the PS4 target.

## Release target
- Output: installable `.pkg` for PS3.
- Initial compatibility target: PS3 CFW and HEN, after console-side validation.
- UI target: dark 720p dashboard with DS GAME neon blue/red accents.
- Input target: standard DualShock 3 via the PS3 controller APIs.

## Initial feature scope
1. Detect controller connection and show connection state.
2. Show live state for Cross, Circle, Square, Triangle, D-pad, L1/R1, L2/R2, L3/R3, Start and Select.
3. Show both analog sticks with live position and neutral-center indication.
4. Show pressure-sensitive button values where exposed by the controller/API.
5. Provide a controlled vibration test with an obvious stop action.
6. Show a basic stick drift observation (neutral samples over time); label it as an observation, not a hardware diagnosis.
7. Show clear unsupported/unavailable states rather than fabricated readings.

## Engineering constraints
- Do not reuse Android input code as if it were compatible with PS3.
- Use PS3 homebrew SDK headers/libraries and the matching package toolchain.
- Keep input polling separate from rendering. Clamp UI refresh to a stable frame rate and avoid disk/log writes in the polling loop.
- Handle disconnect/reconnect and controller replacement without stale button/axis state.
- Never claim analog calibration changes controller firmware; the app only measures/displays values.
- Build and test on actual CFW and HEN consoles before calling a PKG release-ready.

## Build status
- [x] Dedicated PS3 development branch created.
- [x] Native controller input polling prototype added.
- [x] CI toolchain setup added.
- [x] Initial CI build produced a PS3 PKG artifact (first workflow run).
- [x] Fixed malformed dependency-install commands in the CI workflow; awaiting verification run.
- [ ] Implement final HDMI dashboard and diagnostic screens.
- [ ] Inspect final PKG metadata, content and launch path.
- [ ] Test DualShock 3 wired and wireless on CFW.
- [ ] Test DualShock 3 wired and wireless on HEN.
- [ ] Validate reconnect, simultaneous input, analog sweep, drift observation and vibration stop.

## Important
The first CI artifact is a development prototype, not a final release. The current UI writes diagnostic text to stdout/TTY rather than presenting the planned HDMI dashboard. The PKG has not yet been validated by installing and running it on a physical PS3. Do not advertise it as release-ready until package inspection and console tests pass.

## Current implementation note
The initial native input prototype is in `ps3/source/main.c` with a PSL1GHT Makefile. It polls pad ports, reads digital/analog/pressure data, tracks fresh neutral reports for a cautious drift observation, and has a bounded development vibration trigger. CFW and HEN remain unverified until physical console tests pass.
