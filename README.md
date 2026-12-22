# KirinDL Desktop

**Desktop-only KirinDL implementation.** This repository is reserved for the Windows desktop application and its desktop runtime.

The Android application remains in [Lanzkila/KirinDL](https://github.com/Lanzkila/KirinDL). This repository is independent: its build, packaging, runtime layout and release workflow must not change the Android project.

## Current scope

- Windows 10/11 x64 is the first build target.
- Kotlin/JVM and Compose Multiplatform Desktop.
- Material 3 desktop interface.
- Native Windows packaging through the Compose Gradle plugin and jpackage.
- Separate runtime adapters for yt-dlp, gallery-dl, FFmpeg and aria2.
- Local configuration, download history, queue and logs.

The repository has been reset to a desktop-only foundation. The current UI is a scaffold; downloader engines and Android feature parity have **not** been implemented yet.

## Requirements

- JDK 21
- Gradle 9.8.1
- Windows 10/11 x64 for native Windows packaging

Kotlin 2.5.0 is configured with Gradle 9.8.1, which is within the documented fully supported Gradle range for that Kotlin release.

## Build and run

From the repository root:

```powershell
gradle :desktopApp:run
```

Run tests and create a distributable application image:

```powershell
gradle :desktopApp:test :desktopApp:createDistributable
```

Create Windows installers on a Windows runner:

```powershell
gradle :desktopApp:packageExe :desktopApp:packageMsi
```

The generated package output is placed under `desktopApp/build/compose/binaries/`.

## Project layout

```text
.
├── .github/workflows/       # Desktop CI
├── assets/                  # Desktop branding and icons
├── config/                  # Default application configuration
├── desktopApp/              # Compose Desktop application
├── docs/                    # Architecture and development notes
├── engine/                  # Downloader engine adapters
├── gradle/                  # Version catalog
├── packaging/windows/       # Windows installer configuration
├── runtime/                 # Desktop runtime support
├── scripts/windows/         # Windows developer scripts
├── tests/                   # Cross-module test resources
└── roadmap.txt              # Desktop implementation roadmap
```

## Engine policy

Third-party executables are not committed to the source tree. Their versions, download sources, checksums, extraction and lifecycle will be managed explicitly by the desktop runtime. Do not download or execute an engine binary without validating its source and checksum.

## Licensing and attribution

KirinDL Desktop is distributed under GPL-3.0. The Android project lineage and upstream notices must be retained when porting or adapting existing KirinDL/SealPlus/Seal code. Third-party engines retain their own licenses.

See [LICENSE](LICENSE).
