# KirinDL Desktop

KirinDL Desktop is the Windows edition derived from [Lanzkila/KirinDL](https://github.com/Lanzkila/KirinDL). Android source and Android release workflows remain isolated in that repository.

## Origin and attribution

**Fork lineage:** [Seal](https://github.com/JunkFood02/Seal) → [SealPlus](https://github.com/MaheshTechnicals/Sealplus) → [KirinDL](https://github.com/Lanzkila/KirinDL) → KirinDL Desktop.

This desktop edition continues the KirinDL fork lineage. Original upstream copyright notices, licenses and attribution are retained. Windows-specific code and desktop adaptations are maintained in this repository. See [LICENSE](LICENSE) and the respective upstream projects for their notices.

## Current desktop modules

- Material 3 desktop shell: Home, Downloads, History, Kirin Search, Global Feed, Cookie Profiles, Batch URL Import, Video Information, Comment Download, Subtitle Downloader, Playlist / Channel Extractor, Thumbnails, Media Converter, Manga Converter, Custom Commands, Command Templates, Gallery-DL, More Tools and Settings.
- Kirin Search discovery for YouTube and Bilibili, including Video / Original audio filters, relevance / latest / views sorting, paginated results, recent searches and favourites.
- Global Feed saves and browses YouTube channels/playlists, YT Music collections, Bilibili spaces/collections and gallery sources. It includes pin/order controls, a 30-minute fresh cache and seven-day stale-cache recovery.
- Cookie Profiles imports and validates Netscape jars, stores each profile separately, supports activation/rename/export/delete, and injects the active jar into yt-dlp metadata, search, comments and collection requests. Cookie values are not encrypted; the files are stored as plaintext under the current Windows user profile.
- Search results can be queued as video or audio without changing the normal downloader execution and format selection logic. Direct video URLs are handed back to Home for normal format inspection.
- Batch URL Import extracts unique HTTP(S) links from pasted text, previews the detected links and queues them as video or audio.
- Video Information fetches YouTube metadata, automatically saves local snapshots, supports review/deletion and exports TXT or JSON.
- Comment Download retrieves YouTube comments and replies through yt-dlp, automatically stores non-empty sets, supports top/newest retrieval, reply-only filtering, pagination, and TXT/CSV/JSON export. Retrieval is bounded by a 64 MiB JSON response and a four-minute timeout.
- Subtitle Downloader detects manual and automatic subtitle languages, supports language patterns and Original/SRT/VTT/ASS/LRC output, and downloads subtitle tracks without the video.
- Playlist / Channel Extractor retrieves up to 50 flat entries, supports selection, TXT/JSON/M3U export, copying links and queueing selected items as video or audio.
- yt-dlp URL inspection, media metadata and available-format parsing.
- Video quality profiles: Video Best, Video Balanced (1080p/H.264/MP4), Video Small (720p/H.264/MP4), Manual/current, plus three saved custom profile slots.
- Audio profiles: Original, Balanced (M4A/192 Kbps), HQ (M4A/320 Kbps), Data Saver (Opus/96 Kbps) and Lossless (FLAC). Custom profile choices are snapshotted on download tasks so retries retain the same profile even after a custom slot is overwritten.
- Video/audio download queue with progress, cancellation, retry and persistent history.
- Advanced yt-dlp download options for manual/automatic subtitles, subtitle language patterns and embedding, SponsorBlock categories, thumbnail saving/embedding, metadata/chapter embedding, multi-audio streams, MKV remux, chapter splitting, download archive and portable filenames.
- Bilibili downloads have bounded backup-stream recovery through a Kirin yt-dlp extractor plugin. The plugin is installed atomically under the Windows user data directory and does not alter formats, cookies or downloader choices.
- Extractor Health remembers the last yt-dlp extractor for each host and explains when a previously working extractor is no longer available upstream.
- Instagram Reel and Live URLs route to yt-dlp; ambiguous /p/ posts are inspected and accepted only when they expose a video stream. Photo/profile/story routes display a clear message while the Gallery-DL fallback remains deferred.
- Download queue retries transient network failures up to three times with bounded delay. Cancellation, storage/format errors and already-exhausted Bilibili recovery are never retried.
- Thumbnail preview and export as JPG, PNG or WebP.
- Media Inspector reads local media metadata and audio/video/subtitle tracks with FFprobe.
- Metadata Editor writes title, artist, album, date and genre to a separate stream-copied output; audio cover art can be replaced without re-encoding.
- Chapter / Clip Maker reads embedded chapters, splits chapter files or creates a manual clip using FFmpeg stream-copy.
- Local media conversion using FFmpeg with Android-derived presets, codecs, containers, trim, bitrate, resolution, FPS, metadata and subtitle controls.
- Manga Converter supports ZIP → CBZ, CBZ → ZIP, ZIP → PDF and CBZ → PDF with natural page sorting, junk-file removal and optional ComicInfo.xml.
- Custom Commands runs saved yt-dlp option templates against multiple URLs, with built-in presets, live task output, progress, cancellation, retry and task logs.
- Gallery-DL Codeberg updater, isolated Python venv, URL inspection, extractor diagnostics, config, cookies, cache, export filters, history and sandboxed downloads.

The existing Manga Converter and Gallery-DL code is preserved but deferred from the current porting phase. Video and yt-dlp parity is the active priority; those modules will be resumed afterward.

## Requirements

- Windows 10/11 x64
- JDK 21
- Gradle 9.8.1
- Python 3.9+ (for Gallery-DL; selected Python is only used to create KirinDL's private venv)
- yt-dlp.exe (for media downloads, Kirin Search, Video Information and Comment Download)
- ffmpeg.exe (for downloads requiring merge, audio profile conversion, subtitle embedding/conversion, SponsorBlock post-processing, MKV/chapter processing, thumbnail embedding and media tools)
- ffprobe.exe (required for Media Inspector and embedded chapter reading; optional converter percentage progress)

Place yt-dlp.exe and ffmpeg.exe in runtime/tools/ or configure their paths in Settings. Gallery-DL source is fetched from Codeberg when installed; its Python bridge dependencies are installed only inside the private venv. No Python packages are installed globally. Cookie profile files use the Netscape format and are stored as plaintext under the current Windows user profile; protect the Windows account and never share exported cookie files.

## Build and run

    gradle :desktop:run

    gradle :desktop:test :desktop:check :desktop:createDistributable

    gradle :desktop:packageExe :desktop:packageMsi

## Data locations

- Settings, downloads and history: %LOCALAPPDATA%\\KirinDL
- Kirin Search history and UI state: %LOCALAPPDATA%\\KirinDL\\kirin-search
- Saved Video Information: %LOCALAPPDATA%\\KirinDL\\video-information.json
- Saved Comment Sets: %LOCALAPPDATA%\\KirinDL\\comment-sets.json
- Downloads: %USERPROFILE%\\Downloads\\KirinDL
- Thumbnails: %USERPROFILE%\\Downloads\\KirinDL\\Thumbnails
- Converted media: %USERPROFILE%\\Downloads\\KirinDL\\Media Converter
- Media utility outputs: %USERPROFILE%\\Downloads\\KirinDL\\Metadata Editor and %USERPROFILE%\\Downloads\\KirinDL\\Clips
- Manga output: %USERPROFILE%\\Downloads\\KirinDL\\Manga Converter
- Command templates: %LOCALAPPDATA%\\KirinDL\\commands\\templates.json
- Playlist exports can be copied from the extractor screen or saved from the clipboard.
- Gallery-DL engine, config, cookies and cache: %LOCALAPPDATA%\\KirinDL

## Licensing

KirinDL Desktop is distributed under GPL-3.0. Original KirinDL/SealPlus/Seal attribution and notices are retained. Third-party engine licenses remain separate.
