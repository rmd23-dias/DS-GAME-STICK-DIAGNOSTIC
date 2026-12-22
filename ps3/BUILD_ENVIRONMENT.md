# PS3 Build Environment

This project targets a native PS3 homebrew application. Android and PS4 build systems are not interchangeable with this target.

## Recommended SDK

Use the maintained `ps3dev` environment with the `ps3toolchain` and `PSL1GHT` SDK:

- Full development environment: https://github.com/ps3dev/ps3dev
- Toolchain: https://github.com/ps3dev/ps3toolchain
- PSL1GHT SDK: https://github.com/ps3dev/PSL1GHT

The PSL1GHT project documents PPU/SPU compilers, libraries, sample builds, and package targets. A working PS3 toolchain must be installed before compiling an application.

## Environment variables

Typical environment configuration (adjust the installation path to the host machine):

```sh
export PS3DEV=/usr/local/ps3dev
export PSL1GHT=$PS3DEV
export PATH="$PATH:$PS3DEV/bin:$PS3DEV/ppu/bin:$PS3DEV/spu/bin"
```

Install the host build dependencies listed by the ps3toolchain project before building the toolchain.

## Application build contract

Once the PS3 application source and Makefile are implemented:

1. Build the executable and SELF using the configured PPU toolchain.
2. Build the installable package using the project's package target (commonly `make pkg` when defined by its Makefile).
3. Inspect package metadata and confirm the expected application title/content ID.
4. Preserve the build log and artifact checksum for release verification.

Do not assume that every PSL1GHT sample or Makefile has a package target; the application Makefile must define the correct packaging rules and metadata.

## Console validation matrix

The same release candidate must be checked independently on:

| Console environment | Install | Launch | USB controller | Bluetooth controller | Reconnect | Analog | Vibration |
|---|---|---|---|---|---|---|---|
| CFW | Pending | Pending | Pending | Pending | Pending | Pending | Pending |
| HEN | Pending | Pending | Pending | Pending | Pending | Pending | Pending |

Record the exact PS3 model, firmware version, HEN/CFW version, controller model, and test result for each run.

## Current status

This document records the intended build environment and validation process only. It does not mean the PS3 application source, executable, SELF, or PKG has been built. No console compatibility is claimed until physical installation and runtime tests pass on both CFW and HEN.
