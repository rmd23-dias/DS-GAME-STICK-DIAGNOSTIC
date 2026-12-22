# DS GAME Stick Diagnostic — PlayStation 3

**DS GAME | Created by RMD**

This is a separate PS3 homebrew target. It does not modify the Android APK or the PS4 target.

## Release target
- Output: installable `.pkg` for PS3.
- Initial compatibility target: PS3 CFW and HEN, after console-side validation.
- UI: 720p-friendly dark dashboard with DS GAME neon blue/red accents.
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
- Use PS3 homebrew SDK headers/libraries and the matching package toolchain; verify the exact toolchain before implementation/build.
- Keep input polling separate from rendering. Clamp UI refresh to a stable frame rate and avoid disk/log writes in the polling loop.
- Handle disconnect/reconnect and controller replacement without stale button/axis state.
- Never claim analog calibration changes controller firmware; the app only measures/displays values.
- Build and test on actual CFW and HEN consoles before calling a PKG release-ready.

## Build status
- [x] Dedicated PS3 development branch created.
- [ ] Confirm available PS3 SDK/toolchain and build environment.
- [ ] Implement controller input layer.
- [ ] Implement dashboard and diagnostic screens.
- [ ] Produce PKG and validate package metadata/signature/install path.
- [ ] Test DualShock 3 wired and wireless on CFW.
- [ ] Test DualShock 3 wired and wireless on HEN.
- [ ] Validate reconnect, simultaneous input, analog sweep, drift observation and vibration stop.

## Important
A PKG must not be advertised as built or tested until the artifact exists and installation/runtime checks have passed on hardware.
