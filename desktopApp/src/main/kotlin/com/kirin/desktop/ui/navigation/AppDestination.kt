package com.kirin.desktop.ui.navigation

enum class AppDestination(
    val title: String,
    val description: String,
) {
    DASHBOARD(
        title = "Dashboard",
        description = "Overview of the desktop downloader.",
    ),
    DOWNLOADS(
        title = "Downloads",
        description = "Queue and active download tasks.",
    ),
    HISTORY(
        title = "History",
        description = "Completed and failed download records.",
    ),
    SETTINGS(
        title = "Settings",
        description = "Application, engine and storage preferences.",
    ),
}
