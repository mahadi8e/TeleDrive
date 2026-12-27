[**Download the universal Android APK**](https://github.com/mahadi8e/TeleDriveNew/releases/download/v1.8.7/TeleDrive-1.8.7-universal.apk) · [Setup guide](https://github.com/mahadi8e/TeleDriveNew/blob/main/PRIVACY_FIXES.md) · [SHA-256](https://github.com/mahadi8e/TeleDriveNew/releases/download/v1.8.7/TeleDrive-1.8.7-universal.apk.sha256)

One signed APK for Android 8.0 and later, including ARM64, ARMv7, x86 and x86_64.

### What's new

- **AMOLED Black color switching:** the black preset retains its neutral black surfaces without changing the saved global Color style. Other color swatches display their actual colors again; choosing Blue, Teal, Green or another color restores its colored theme, including from a previously stuck Monochrome setting. Monochrome remains available as an explicit Color style on other colors.

### Included from 1.8.6

- **Date Taken sorting:** Files and Gallery use a photo's original EXIF capture time or a supported video's creation metadata. If capture time is unavailable, use its upload time. Existing stored dates are preserved where distinguishable; legacy local originals can be checked when opened or selected, without downloading the entire remote library.
- **Hidden Files auto-lock:** in Settings → Security, choose any whole minute between 10 and 60 with a slider (default 10 minutes). When that interval expires, private content is hidden and the device lock is requested again, even while a folder or file preview is open. Leaving Hidden Files or backgrounding the app also locks it. This is separate from App Lock and respects the device's configured fingerprint, PIN, pattern or password; an unsecured device still opens directly.
- Both features reuse existing app components with no new library dependencies or periodic background polling. Hidden Files Lock controls access within the app and does not independently encrypt files.

### Updating

Production versions 1.8.3–1.8.6 use the same signing certificate. Install this APK over the existing production app using Android's **Update** option; do not uninstall the working app. Keep a separate backup of important local files and recovery information.

The old 1.8.1 and 1.8.2 review APKs use different signatures. Save local files, unfinished uploads and the recovery passphrase, and verify backup recovery before removing a review build. The separate TeleDrive Preview may remain installed.

### Verification

- Package `com.mahadi8e.teledrive` · version code `22`
- Signing certificate SHA-256 `74c355b1af820994322dbdbd482b30cef7afa3e1b2caa7bc3beb40b699a6bb9e`
- [AMOLED palette regression tests and Android preview](https://github.com/mahadi8e/TeleDriveNew/actions/runs/52070153442) · [1.8.6 combined tests](https://github.com/mahadi8e/TeleDriveNew/actions/runs/52062914840) · [Release build](https://github.com/mahadi8e/TeleDriveNew/actions/runs/52071418227)
