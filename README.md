# APKUpdater Revival

APKUpdater Revival finds installed app updates from multiple open sources and installs compatible APKs. The app supports Android 7.0 (API 24) and newer, including Android TV.

## Features

- Update checks from GitHub, GitLab, F-Droid, IzzyOnDroid, Aptoide, and APKPure.
- Optional scheduled checks with update notifications.
- APK, split APK, and XAPK installation, with root installation available for XAPK expansion files.
- Automatic APKUpdater Revival release checks through the project's GitHub Releases.
- Light, dark, and system themes, plus configurable app grids.
- Copyable install error details and device diagnostics.

## Build locally

Open this repository in Android Studio and build the app module. The default app version is **3.0.0** (version code **300**). CI can set a release version with **-PappVersionName=3.0.0 -PappVersionCode=301**.

## Publish an update

The release workflow is in **Actions → APKUpdater Revival - Build & Release**. It runs unit tests and Android lint, builds a signed release APK, checks the package, version, and signature, then uploads the APK to a GitHub Release. Release version codes start above 300 and increase with each workflow run.

Before the first release, configure these repository Actions secrets with one long-lived Android signing key:

- **APKUPDATER_SIGNING_KEYSTORE_BASE64**: the keystore file encoded as base64.
- **APKUPDATER_SIGNING_STORE_PASSWORD**
- **APKUPDATER_SIGNING_KEY_ALIAS**
- **APKUPDATER_SIGNING_KEY_PASSWORD**

Keep the keystore and passwords backed up securely. Every release must use the same signing key or Android will reject updates over existing installations.

The app checks GitHub's public Releases API without an embedded token. The repository and its release assets must be public for in-app update checks to work for everyone. The workflow creates a release when manually dispatched; choose a semantic version, stable or pre-release, and release notes.

For bugs and feature requests, open an [issue](https://github.com/jaidenteli80/apkupdater_revival/issues/new).
**Revived and maintained by JTech2015.**  
For help, contact me on Discord: **jtech2015_48981**.

# APKUpdater

[![Android Build](https://github.com/jaidenteli80/apkupdater_revival/actions/workflows/build.yml/badge.svg)](https://github.com/jaidenteli80/apkupdater_revival/actions/workflows/build.yml)

**APKUpdater Revival** is an open-source tool that simplifies the process of **finding updates** for your installed apps. It provides functionality similar to an app store, but instead of depending on a single source, it aggregates results from **Aptoide**, **F-Droid**, **IzzyOnDroid**, **APKPure**, **GitLab**, **GitHub**, and **Google Play**.

This revival is based on the APKUpdater Revival 3.x codebase, which is a full rewrite using modern technologies like **Jetpack Compose**, **Flow**, and **WorkManager**.

## Features

- **Update sources:** Find updates from **APKMirror**, **Aptoide**, **F-Droid**, **IzzyOnDroid**, **APKPure**, **GitLab**, **GitHub**, and **Google Play**.
- **Search sources:** Find new apps to install from the supported sources.
- Schedule **background update checks** and receive a **notification** when updates are found.
- Supports **Android 5 (API 21) through Android 14 (API 34)**.
- Supports **Android TV**.
- **Material Design 3** with **Dark**, **Light**, and **System** theme support.
- Supports **Material You** on Android 12+.
- **Direct installation** of updates for sources that support it.
- Supports **installs without user interaction** on Android 12+ where permitted.
- **Root installation** of updates.
- No ads. No tracking.

## Translations

Want to help with translations? Open a [Pull Request](https://github.com/jaidenteli80/apkupdater_revival/pulls) or an [Issue](https://github.com/jaidenteli80/apkupdater_revival/issues) with the translated [strings.xml](https://github.com/jaidenteli80/apkupdater_revival/blob/V_1/app/src/main/res/values/strings.xml).

Existing translation credits:

- Albanian by [Jvr2022](https://github.com/Jvr2022)
- Arabic by [Muhammadbahaa2001](https://github.com/Muhammadbahaa2001)
- Burmese by [kyawlinnthant](https://github.com/kyawlinnthant)
- Dutch by [AnonymousWP](https://github.com/AnonymousWP)
- German by [peat80](https://github.com/peat80)
- Hebrew by [electriquo](https://github.com/electriquo)
- Hungarian by [gidano](https://github.com/gidano)
- Indonesian by [HazakuraID](https://github.com/HazakuraID)
- Italian by [NicKoehler](https://github.com/NicKoehler)
- Korean by [Apious](https://github.com/Apious)
- Malay by [HazakuraID](https://github.com/HazakuraID)
- Portuguese by [zekabra](https://github.com/zekabra)
- Romanian by [StormProductionsMusic](https://github.com/StormProductionsMusic)
- Russian by [Xenorant](https://github.com/Xenorant)
- Simplified Chinese by [Nriver](https://github.com/Nriver)
- Traditional Chinese by [abc0922001](https://github.com/abc0922001)
- Turkish by [kyoyacchi](https://github.com/kyoyacchi)
- Japanese by [anonym499](https://github.com/anonym499)

## Feedback and Support

- **Questions and feature requests:** [GitHub Discussions](https://github.com/jaidenteli80/apkupdater_revival/discussions)
- **Bug reports:** [GitHub Issues](https://github.com/jaidenteli80/apkupdater_revival/issues)
- **Pull requests:** [Contribute on GitHub](https://github.com/jaidenteli80/apkupdater_revival/pulls)
- **Help:** Discord — **jtech2015_48981**

**Repository:** [jaidenteli80/apkupdater_revival](https://github.com/jaidenteli80/apkupdater_revival)  
**Original project:** [rumboalla/apkupdater](https://github.com/rumboalla/apkupdater)
