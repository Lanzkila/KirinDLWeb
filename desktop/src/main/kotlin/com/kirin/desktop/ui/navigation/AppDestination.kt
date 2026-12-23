package com.kirin.desktop.ui.navigation

enum class AppDestination(
    val title: String,
    val description: String,
) {
    DASHBOARD("Home", "Start a download and see recent activity."),
    DOWNLOADS("Downloads", "Active tasks and their current progress."),
    HISTORY("History", "Completed, failed and cancelled downloads."),
    KIRIN_SEARCH("Kirin Search", "Discover media on YouTube and Bilibili."),
    GLOBAL_FEED("Global Feed", "Browse and manage saved channels, playlists and galleries."),
    COOKIE_PROFILES("Cookie Profiles", "Import and manage Netscape cookie profiles for yt-dlp."),
    BATCH_IMPORT("Batch URL Import", "Paste multiple links and add them to the download queue."),
    VIDEO_INFO("Video Information", "Fetch, save and export YouTube video metadata."),
    COMMENT_DOWNLOAD("Comment Download", "Fetch, preview and export YouTube comments."),
    THUMBNAILS("Thumbnails", "Preview and save YouTube video thumbnails."),
    CONVERTER("Media Converter", "Convert local video and audio with FFmpeg."),
    MANGA_CONVERTER("Manga Converter", "Convert ZIP / CBZ manga archives into CBZ, ZIP or PDF."),
    GALLERY_DL("Gallery-DL", "Download image galleries and media collections."),
    MANAGED_PYTHON("Python Runtime", "Install and maintain KirinDL’s private Python runtime for Gallery-DL."),
    TOOLS("More Tools", "Additional KirinDL tools being ported."),
    SETTINGS("Settings", "Output folder, engine and network configuration."),
    APPEARANCE("Appearance", "Choose desktop theme mode and accent color."),
    LANGUAGE("Language & Locale", "Choose locale-sensitive date and number formatting."),
    SECURITY("Security", "Manage the optional local PIN app lock."),
    TROUBLESHOOTING("Troubleshooting", "Copy privacy-filtered diagnostics and open issue trackers."),
    ABOUT("About", "Version, source repositories, licenses and engine links."),
}
