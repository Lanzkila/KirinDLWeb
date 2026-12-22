# KirinDL Desktop

KirinDL Desktop is the Windows implementation of KirinDL, adapted from the Android application in the Lanzkila/KirinDL repository. Android source and Android release workflows remain isolated in that repository.

## Port status

The current desktop port includes:

- Material 3 desktop shell with Home, Downloads, History, Thumbnails, More Tools and Settings.
- URL inspection through a native yt-dlp process.
- Media metadata and available-format parsing.
- Video and audio download queue with progress, cancellation, retry and history.
- FFmpeg detection and optional audio extraction / video merging.
- YouTube thumbnail preview and export as JPG, PNG or WebP (WebP requires FFmpeg with libwebp).
- Persistent desktop settings and download history.

The remaining Android modules are being ported separately. Gallery-DL, Kirin Search, batch import, video information, comment tools, media converter, advanced cookies and formats, update UI and additional settings are not yet implemented in Desktop. The More Tools page marks these items as pending rather than presenting them as working features.

## Requirements

- Windows 10/11 x64
- JDK 21
- Gradle 9.8.1
- yt-dlp.exe (required for media downloads and optional video metadata)
- ffmpeg.exe (recommended for best-quality video merging, audio conversion and WebP thumbnails)

Place executables in runtime/tools/ or configure their paths in Settings. The binaries are intentionally not committed to this source repository.

## Build and run

Run the desktop app:

    gradle :desktopApp:run

Run tests and create the Windows application image:

    gradle :desktopApp:test :desktopApp:check :desktopApp:createDistributable

Create Windows installers:

    gradle :desktopApp:packageExe :desktopApp:packageMsi

## Data locations

- Settings and history: %LOCALAPPDATA%\KirinDL
- Default downloads folder: %USERPROFILE%\Downloads\KirinDL
- Thumbnails: %USERPROFILE%\Downloads\KirinDL\Thumbnails

## Licensing

KirinDL Desktop is distributed under GPL-3.0. Original KirinDL/SealPlus/Seal attribution and notices are retained. Third-party engine licenses remain separate.