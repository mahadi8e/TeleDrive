<p align="center">
  <img src=".github/readme/cover.svg" width="100%" alt="TeleDrive · Back up your Android folders to a private channel in your Telegram account">
</p>

<p align="center">
  <a href="https://github.com/mahadi8e/TeleDrive/releases/download/v1.8.18/TeleDrive-1.8.18-universal.apk"><img src=".github/readme/download.svg" width="310" alt="Download the signed universal Android APK"></a>
</p>

<p align="center">
  <strong>v1.8.18</strong> · Android 8+ · Signed APK
</p>

<p align="center">
  <a href="https://github.com/mahadi8e/TeleDrive/releases/download/v1.8.18/TeleDrive-1.8.18-universal.apk" title="Download the APK"><img src=".github/readme/link-download.svg" alt="Download" width="28%" height="40"></a><a href="PRIVACY_FIXES.md" title="Setup and privacy guide"><img src=".github/readme/link-guide.svg" alt="Guide" width="20%" height="40"></a><a href="https://github.com/mahadi8e/TeleDrive/releases/tag/v1.8.18" title="Release notes"><img src=".github/readme/link-release.svg" alt="Release" width="25%" height="40"></a><a href="https://github.com/mahadi8e/TeleDrive/releases/download/v1.8.18/TeleDrive-1.8.18-universal.apk.sha256" title="Download the SHA-256 checksum"><img src=".github/readme/link-checksum.svg" alt="SHA-256" width="26%" height="40"></a>
</p>

Back up Android folders to your own private Telegram channel. Browse photos and files together, restore individual items, or schedule backups while your phone charges on an unmetered connection.

<p align="center">
  <a href="website/assets/screens/1-900.webp"><img src="website/assets/screens/1-480.webp" width="23%" alt="Home and backup status"></a>
  <a href="website/assets/screens/2-900.webp"><img src="website/assets/screens/2-480.webp" width="23%" alt="Files and folders"></a>
  <a href="website/assets/screens/3-900.webp"><img src="website/assets/screens/3-480.webp" width="23%" alt="Photo and video gallery"></a>
  <a href="website/assets/screens/4-900.webp"><img src="website/assets/screens/4-480.webp" width="23%" alt="Backup and security settings"></a>
</p>

## Install or update

**New here?** [Download the APK](https://github.com/mahadi8e/TeleDrive/releases/download/v1.8.18/TeleDrive-1.8.18-universal.apk) and open it on Android. One file covers ARM64, ARMv7, x86 and x86_64. You can download it without a GitHub account.

**Using 1.8.3 or later?** Open the next signed APK and choose **Update**. Android keeps the app and its data. The built-in update check uses [TeleDrive releases](https://github.com/mahadi8e/TeleDrive/releases). Starting with 1.8.5, Android checks promptly when the app is opened. Starting with 1.8.9, download future updates in the app, then tap Install when the download is ready. Starting with 1.8.10, update checks use lightweight public JSON feeds to avoid the anonymous GitHub API rate limit.

> [!IMPORTANT]
> **Moving from a 1.8.1 or 1.8.2 review build?** Those builds used temporary signing keys. Save your local files, pending uploads and recovery passphrase. Verify your backups before removing the review build once. Then install the signed APK and sign in again. [Migration guide](PRIVACY_FIXES.md#moving-from-a-test-build)

## Your first backup

1. Get your **API ID** and **API hash** from [Telegram’s API development tools](https://my.telegram.org/apps). Enter them in TeleDrive and sign in.
2. Choose a private channel you own, with no other members or linked discussion group.
3. Check **Settings → Security → Encryption → Encrypt uploads**. New drives start with the switch off. To encrypt new uploads, enable it and save the recovery passphrase separately. Restore the key first for an existing encrypted drive.
4. Upload one small file. Download it again and open it before enabling automatic backups.

## What you control

| Setting | What it does |
| --- | --- |
| Uploads | With encryption off, Telegram can read new files, names and previews. Turning it on protects future uploads. [How the switch works](docs/BACKUPS.md#protect-your-files) |
| Hidden Files | Use separate device authentication with the Hidden Files Lock setting. The Files menu remains available when the Home shortcut is hidden. Authorization stays active while navigating inside Hidden Files until the selected auto-lock interval expires. Choose any whole minute from 10 to 60 (default 10 minutes) under Security. Leaving or backgrounding the app locks it again. This controls access, not encryption. |
| Date Taken | Sort photos and videos by supported capture metadata; use upload time when unavailable. Legacy remote files are not downloaded solely for sorting. |
| Appearance | Choose one of six coordinated palettes under Appearance → Display. AMOLED Black stays neutral without forcing other color selections into Monochrome. |
| Scheduling | Choose folders, set network and charging rules, and enable automatic backup, then add instant backup if needed. Manual uploads work with automatic backup off. |
| Local data | Browse the local index while offline. File names and paths are stored in the app’s local database. Keep a separate copy of important originals. |

[Recovery](docs/BACKUPS.md) · [Setup and privacy](PRIVACY_FIXES.md)

<details>
<summary><strong>Verify the download</strong></summary>

The [Android build and file-format regression tests](https://github.com/mahadi8e/TeleDrive/actions/runs/53137860943) passed using [the v1.8.18 source](https://github.com/mahadi8e/TeleDrive/tree/v1.8.18). The [publishing workflow](https://github.com/mahadi8e/TeleDrive/actions/workflows/publish-android.yml) verifies the signer, package `com.mahadi8e.teledrive` and version code `33`.

Download the [checksum](https://github.com/mahadi8e/TeleDrive/releases/download/v1.8.18/TeleDrive-1.8.18-universal.apk.sha256) into the same folder as the APK. On Linux, run

```sh
sha256sum -c TeleDrive-1.8.18-universal.apk.sha256
```

The expected SHA-256 is

```text
f4d16497e12578c60a966341cc1dbc17bdc77412e1c97b83210c47f10655081a
```

The Android signing certificate has this SHA-256 fingerprint

```text
74c355b1af820994322dbdbd482b30cef7afa3e1b2caa7bc3beb40b699a6bb9e
```

</details>

## Project

[Build](docs/DEVELOPMENT.md) · [File format support](docs/FORMAT_SUPPORT.md) · [Bugs](https://github.com/mahadi8e/TeleDrive/issues/new?template=bug_report.yml) · [Feature requests](https://github.com/mahadi8e/TeleDrive/issues/new?template=feature_request.yml) · [Telegram announcements](https://t.me/nothing_by_me)

Please keep API credentials, sign-in codes, passphrases and personal files out of public issues.

TeleDrive builds on [TeleDrive by Mahmud0808](https://github.com/Mahmud0808/TeleDrive). This repository publishes the Android edition with changes to upload consent, channel checks and backup controls. It also includes the desktop source. The project is independent of Telegram.

[Apache 2.0](LICENSE) · [TDLib](https://github.com/tdlib/td) · [Wrapper](https://github.com/tdlibx/td)

TDLib uses BSL-1.0. Its Android wrapper uses Apache-2.0.
