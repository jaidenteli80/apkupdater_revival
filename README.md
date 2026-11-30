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
