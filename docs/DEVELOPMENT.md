# Developing TeleDrive

[Overview](../README.md) · [Privacy](../PRIVACY_FIXES.md) · [CI build](https://github.com/mahadi8e/TeleDrive/actions/runs/51330717932)

## Android

Use JDK 25 for the Gradle daemon, JDK 21 for the project toolchain, and Android SDK platform 37.2. The repository includes the Gradle wrapper. Keep personal Telegram credentials out of source files and enter them in the app.

```sh
git clone https://github.com/mahadi8e/TeleDrive.git
cd TeleDrive
./gradlew :android:assembleReview -PsplitAbis=false
```

The test APK appears under `android/build/outputs/apk/review/`. The debug, review and preview variants use separate package suffixes so they can coexist with the signed release. Keep only one instance of automatic backup active for a given folder.

### Build and sign the Android release

Production uses `com.mahadi8e.teledrive`. Keep the same package and signing key for every update. The public [certificate fingerprint](../.github/android-signer.sha256) identifies the signer. The private PKCS12 keystore and its password stay with the maintainer outside GitHub. Keep independent backups in secure locations. The app's backup passphrase serves a different purpose.

1. Increase both `appVersion` and `appVersionCode` in [the version catalog](../gradle/libs.versions.toml). Push to main. The [Android build](../.github/workflows/android-apk.yml) runs on a catalog or workflow change and also supports manual runs on main.
2. Check out the exact commit from the successful build in a clean worktree. Download the **TeleDrive-Android-unsigned** artifact and extract it outside the checkout. Verify `unsigned.apk` with the workflow log and the adjacent checksum. This artifact is for signing only.
3. On a trusted Linux machine, use Android SDK Build Tools, Git, Bash, jq and sha256sum. Keep `apksigner` on PATH or set `APKSIGNER` to its absolute path. Run the [signing script](../scripts/sign-android-release.sh) from the checkout. It prompts for the keystore password and uses the existing signing-key alias `teledrivenew` (kept unchanged for release-signing compatibility).

```sh
scripts/sign-android-release.sh "$BUILD_RUN_ID" "$INPUT_DIR/unsigned.apk" "$PRIVATE_KEYSTORE"
```

The script writes the signed APK and checksum next to the input file. It also produces a public Git binary patch and release manifest under `.github/android-release/`. The patch carries the public APK signing changes. The manifest binds the build run, source commit, version code and both APK hashes.

4. Review those two files and update [the release notes](../.github/android-release/notes.md). Push the manifest, patch and notes together to main. This triggers [publication](../.github/workflows/publish-android.yml). Keep the keystore and password outside the checkout at all times.
5. The workflow obtains the exact unsigned build, applies the public signature patch and checks the hashes, signing certificate, Android package, version and alignment. It verifies the draft assets before publishing. After the release succeeds, check both download links and update the README and setup guide.

### Include the FFmpeg audio decoder

The release workflow runs the [decoder build](../.github/actions/build-ffmpeg-decoder/action.yml) for AC3, EAC3 and DTS. With the extension installed in the local Maven repository, run

```sh
./gradlew :android:assembleRelease -PsplitAbis=false -PwithFfmpegDecoder
```

[TeleDrive 1.8.3 source](https://github.com/mahadi8e/TeleDrive/tree/v1.8.3) · [Signed APK and checksum](https://github.com/mahadi8e/TeleDrive/releases/tag/v1.8.3)

## Code map

| Module | Responsibilities |
| --- | --- |
| [android](../android) | Android entry point, Keystore, MediaStore, background workers and Media3 |
| [shared](../shared) | Storage, encryption, Telegram clients, transfers, sync and database |
| [ui](../ui) | Compose screens, view models, themes and translations |
| [desktop](../desktop) | Desktop shell, platform key storage, scheduling and packaging |

Keep Telegram client types inside the Telegram layer. Add tests alongside changes to backup decisions, recovery or transfers.

## Checks

Run the relevant tasks from the repository root. Connected tests require an emulator or device.

```sh
./gradlew :shared:desktopTest :ui:desktopTest
./gradlew :android:testDebugUnitTest :android:lintDebug
./gradlew :android:connectedDebugAndroidTest
./gradlew :desktop:test
```

## Desktop source

Run `./gradlew :desktop:run` on a supported desktop. The Android preview release includes only the Android installer.

## Desktop packaging

Desktop packaging requires a full JDK with `jpackage`.
Set the JDK path with a `desktopJavaHome` property in your global
`~/.gradle/gradle.properties`. Run the task for your platform.

```bash
./gradlew :desktop:packageMsi           # Windows installer
./gradlew :desktop:packageExe           # Windows installer as .exe
./gradlew :desktop:packageDebUser       # Linux .deb with system dependencies
./gradlew :desktop:packageRpmUser       # Linux .rpm with system dependencies
./gradlew :desktop:packageAppImage      # Linux AppImage for any distro
./gradlew :desktop:packageDmg           # macOS disk image
./gradlew :desktop:createDistributable  # portable app folder
```

`packageDebUser` produces `desktop/build/deb/teledrive_<version>_amd64.deb`. It
embeds a JVM runtime via jlink and declares its Debian dependencies, so end
users only need `sudo apt install ./teledrive_<version>_amd64.deb`. On Linux, the package manager installs libVLC as a dependency.

`packageAppImage` produces
`desktop/build/appimage/TeleDrive-<version>-x86_64.AppImage` from the same app
folder and bundles the libVLC installed on the build machine along with the
libraries its plugins need. It runs
[`desktop/packaging/linux/build-appimage.sh`](../desktop/packaging/linux/build-appimage.sh),
which needs `patchelf`, `desktop-file-utils`, the `libvlc5`, `libvlccore9`,
`vlc-plugin-base` and `vlc-plugin-video-output` packages,
[linuxdeploy](https://github.com/linuxdeploy/linuxdeploy) and
[appimagetool](https://github.com/AppImage/appimagetool). Put the last two on
the `PATH`, or pass `-Plinuxdeploy=/path/to/linuxdeploy` and
`-Pappimagetool=/path/to/appimagetool`. Build on the oldest distro you want to
support, since the bundled libraries set the minimum glibc. The upstream workflow uses Ubuntu 22.04.

## Original project guides

These translations describe the upstream project. Use [this repository’s releases](https://github.com/mahadi8e/TeleDrive/releases) for TeleDrive downloads.

<p><a href="README.id.md">Bahasa Indonesia</a> · <a href="README.de.md">Deutsch</a> · <a href="README.es.md">Español</a> · <a href="README.fr.md">Français</a> · <a href="README.it.md">Italiano</a> · <a href="README.pl.md">Polski</a> · <a href="README.pt-BR.md">Português (Brasil)</a> · <a href="README.vi.md">Tiếng Việt</a> · <a href="README.tr.md">Türkçe</a> · <a href="README.ru.md">Русский</a> · <a href="README.uk.md">Українська</a> · <a href="README.ar.md">العربية</a> · <a href="README.fa.md">فارسی</a> · <a href="README.hi.md">हिन्दी</a> · <a href="README.ja.md">日本語</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.ko.md">한국어</a></p>
