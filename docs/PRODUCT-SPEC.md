# Product specification

## Identity
- Product: DS GAME STICK DIAGNOSTIC
- Credit: Developed by DS GAME | Created by RMD
- Visual direction: futuristic gaming interface, blue / purple / red neon accents
- Branding: DS GAME logo and application icon

## Controller coverage
- DualShock 3 and DualShock 4 where host platform and connection protocol expose input data
- USB and Bluetooth connectivity
- Target up to four simultaneous controllers where platform APIs and hardware permit

## Tests
- Buttons and connection status
- Left/right analog axes, circularity, range, center stability, drift, and configurable deadzone
- L2/R2 analog trigger values when exposed by controller and host
- DS4 touchpad input when exposed by platform
- Vibration, gyro, and accelerometer where supported
- Separate saved test profile for each controller

## Calibration
- Center, range, and deadzone adjustment
- Automatic and manual flows
- Profiles are app-side references. Do not claim global game correction unless a platform-specific input layer is implemented and validated.

## Smart Diagnosis
Show symptoms and likely inspection points, never definitive component failure:
- Analog drift: potentiometer, contamination, wear, mechanical centering
- Intermittent analog: potentiometer, PCB track, connector, solder
- Buttons: membrane, carbon contact, flex, connector
- Trigger: trigger potentiometer or mechanical return
- Touchpad: flex cable, connector, touchpad module
- Vibration: motor, wiring, driver circuit
- Charging: USB port, battery, charging circuit
- Disconnect: cable/port, battery, Bluetooth pairing or radio path

Software cannot identify a failed resistor, capacitor, IC, or board trace with certainty. Board-level diagnosis requires physical inspection and measurement.

## Reports
- Controller identifier/name, controller type, date, connection type
- Per-test values and pass/warning/fail states
- Before/after service comparison
- Repair notes and replaced components
- Local history, PDF export, USB and local-network backup planned

## Donations
- Optional menu named Donasi
- Merchant display name: DS GAME
- QRIS image must be the official merchant asset, unchanged
- Donations are voluntary; no feature is paywalled
- Show QRIS only after validating scan readability with a payment app

## Platforms
- Android APK: first implementation target
- PS3 PKG: CFW and HEN, requires suitable homebrew SDK/toolchain and real-console validation
- PS4 PKG: HEN 9.00, 11.00, 13.02, 13.52, each build/runtime combination requires compatible toolchain and real-console validation
