# TeleDrive 1.8.3 · Setup and privacy guide

[Download](https://github.com/mahadi8e/TeleDriveNew/releases/download/v1.8.3/TeleDrive-1.8.3-universal.apk) · [Release](https://github.com/mahadi8e/TeleDriveNew/releases/tag/v1.8.3) · [Home](README.md)

The 107.5 MB universal APK works on Android 8.0 or later. One download covers ARM64, ARMv7, x86 and x86_64. You can download it without a GitHub account.

## Moving from a test build

**Already on a signed release starting with 1.8.3?** Install the next signed APK over the existing app and choose **Update**. The Android app looks for releases in [TeleDrive](https://github.com/mahadi8e/TeleDrive/releases).

**Using a 1.8.1 or 1.8.2 review APK?** Those test builds share the production package name but use different test signatures. Android requires a one-time reinstall.

1. Keep a separate copy of local files, offline files and pending uploads outside the app. Resolve any failed transfers. Check that you can download and open an uploaded file.
2. Keep access to your Telegram account and your own API credentials. If you have encrypted files, verify your recovery passphrase and key backup while the old app is available. If you are unsure you can restore your data, keep the old app installed.
3. After verification, remove the old review build and install the signed APK. Sign in again, select the same private channel and restore the encryption key when needed.
4. Check that your files open before enabling automatic backup. Review folder permissions, network rules and the encryption switch on each drive.

**TeleDrive Preview** uses its own package and can remain installed during the transition. Use only one installation for automatic backups of the same folders.

## Install and sign in

1. Open the downloaded APK and install it. Look for **TeleDrive** on your phone.
2. Get your own **API ID** and **API hash** from [Telegram’s API development tools](https://my.telegram.org/apps). Enter them in TeleDrive and sign in to Telegram.
3. Keep login codes, API credentials, QR codes, recovery passphrases and private files out of public issues and screenshots.

## Back up your first file

1. **Choose a channel.** Use a private Telegram channel that you own. Uploads stop if the channel has other members or a linked discussion group. Create a separate drive if needed.
2. **Check Encrypt uploads.** Go to **Settings → Security → Encryption**. A new drive starts with **Encrypt uploads** off. Telegram can read files, names and previews sent while it is off.
3. **Protect new files.** To use encryption, turn the switch on and save your recovery passphrase separately. For an existing encrypted drive, restore the original key. If the switch is on and the key is missing, uploads stop. Changing the switch leaves earlier files as they are.
4. **Choose folders and network rules.** Enable automatic backup if you want a schedule. Instant backup requires a separate opt-in. With automatic backup off, you can still use **Backup now** or upload files manually.
5. **Test recovery.** Upload one small file, download it and open it. Keep a separate copy of important originals and your recovery passphrase.

[Backup and recovery details](docs/BACKUPS.md)

## How the backup checks work

- **Encryption.** TeleDrive checks the drive’s settings before sending files, file parts, previews, captions, copies, folders or indexes. Encrypted drives no longer publish a new plaintext index.
- **Destination.** Queued work must match the backup folder, session and destination. The Telegram client checks channel ownership, privacy and membership. If a check fails, the upload pauses instead of switching channels.
- **File replacement.** Scanning a changed file leaves the previous backup in place. Before replacing it, the app checks the size and a sample from the start of the uploaded parts. If verification is incomplete, the app keeps the previous copy.
- **Stopping backups.** Turning off automatic backup stops unfinished automatic jobs. Data that Telegram already received may remain there. Manual transfers, sync and maintenance can still run.
- **Background work.** The app checks charging, low battery, network and folder conditions. Android determines whether a connection counts as unmetered.
- **Sign-in and logs.** Android keeps the sign-in QR link inside the app. You can scan it from a device already signed in to Telegram. The app masks sensitive screens, login codes and the API hash. New debug log files omit raw messages and stack traces.
- **Storage.** The app retains Room schema 30 and the migration from 29 to 30. It also preserves download-folder exclusions, caption changes and checks for incomplete file parts.

## Verification and limits

The backup code review identified Telegram as the upload destination. The app separately contacts GitHub for update checks, which you can disable in Settings. These checks used synthetic files and simulated Telegram responses. Live network traffic, real Telegram accounts and phone battery use have not been tested.

The 1.8.2 upload changes passed 413 shared and database tests, 18 selected Android module tests and 2 onboarding tests. Some checks used substitutes for generated resources. The 1.8.3 update check was tested with sample release responses.

## Published build

[Android 1.8.3](https://github.com/mahadi8e/TeleDriveNew/actions/runs/51330717932) keeps package `com.mahadi8e.teledrive` and uses version code `18`. The [release checks](https://github.com/mahadi8e/TeleDriveNew/actions/runs/51339383053) verify the APK against a dedicated signing certificate. Keep the installer and checksum together when verifying a download.

[Source](https://github.com/mahadi8e/TeleDriveNew/tree/v1.8.3) · [SHA-256](https://github.com/mahadi8e/TeleDriveNew/releases/download/v1.8.3/TeleDrive-1.8.3-universal.apk.sha256) · [Build](docs/DEVELOPMENT.md)
