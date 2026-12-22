package com.kirin.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.kirin.desktop.ui.KirinDLApp

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "KirinDL",
        state = rememberWindowState(
            width = 1440.dp,
            height = 900.dp,
        ),
    ) {
        KirinDLApp()
    }
}
