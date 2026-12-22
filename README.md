# KirinDL Desktop

KirinDL Desktop is the Windows implementation of KirinDL, adapted from the Android application in the Lanzkila/KirinDL repository. Android source and Android release workflows remain isolated in that repository.

## Current desktop modules

- Material 3 desktop shell: Home, Downloads, History, Thumbnails, Media Converter, More Tools and Settings.
- yt-dlp URL inspection, media metadata and available-format parsing.
- Video/audio download queue with progress, cancellation, retry and persistent history.
- Thumbnail preview and export as JPG, PNG or WebP.
- Local media conversion using FFmpeg with Android-derived presets, codecs, containers, trim, bitrate, resolution, FPS, metadata and subtitle controls.
- Persistent desktop and converter settings.

Gallery-DL, Kirin Search, batch URL import, video information, comment tools, cookie profiles, update UI and other advanced settings are still pending. These are listed as pending in More Tools instead of appearing as working features.

## Requirements

- Windows 10/11 x64
- JDK 21
- Gradle 9.8.1
- yt-dlp.exe (for downloads)
- ffmpeg.exe (for downloads requiring merge, audio conversion, WebP thumbnails and media conversion)
- ffprobe.exe (optional; enables conversion percentage progress)

Place the executables in runtime/tools/ or configure their paths in Settings. The binaries are not committed to this source repository.

## Build and run

    gradle :desktopApp:run

    gradle :desktopApp:test :desktopApp:check :desktopApp:createDistributable

    gradle :desktopApp:packageExe :desktopApp:packageMsi

## Data locations

- Settings and history: %LOCALAPPDATA%\KirinDL
- Downloads: %USERPROFILE%\Downloads\KirinDL
- Thumbnails: %USERPROFILE%\Downloads\KirinDL\Thumbnails
- Converted media: %USERPROFILE%\Downloads\KirinDL\Media Converter

## Licensing

KirinDL Desktop is distributed under GPL-3.0. Original KirinDL/SealPlus/Seal attribution and notices are retained. Third-party engine licenses remain separate.
