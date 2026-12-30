[**Download the universal Android APK**](https://github.com/mahadi8e/TeleDrive/releases/download/v1.8.9/TeleDrive-1.8.9-universal.apk) · [SHA-256](https://github.com/mahadi8e/TeleDrive/releases/download/v1.8.9/TeleDrive-1.8.9-universal.apk.sha256)

One signed APK for Android 8+ (ARM64, ARMv7, x86 and x86_64).

### What's new
- Cumulative backup progress: completed files continue counting toward the total data and percentage during an active batch.
- In-app updates: a single Download / Downloading / Install action, with background download and saved progress.
- Update downloads are verified against the release checksum, package, version and signing certificate before installation.
- Added transfer and update regression tests.

### Updating
Install over your existing signed production app (1.8.3 or newer); do not uninstall. Android may require permission to install apps from TeleDrive. The new in-app updater supports future releases; install this version manually if your current version lacks it.

### Verification
- Package `com.mahadi8e.teledrive` · version code `24`
- Signing certificate SHA-256 `74c355b1af820994322dbdbd482b30cef7afa3e1b2caa7bc3beb40b699a6bb9e`
- [Android build and regression tests](https://github.com/mahadi8e/TeleDrive/actions/runs/52815361417)
- APK SHA-256 `8b024fc2bf9d41c831b1d50e4975ecc6f29af4e3fd5dd58bda03ae2674086e33`
- Background download and installation have not yet been smoke-tested on a physical device.
