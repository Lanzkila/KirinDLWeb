package com.kirin.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kirin.desktop.ui.components.Sidebar
import com.kirin.desktop.ui.navigation.AppDestination
import com.kirin.desktop.ui.screens.DashboardScreen
import com.kirin.desktop.ui.screens.PlaceholderScreen
import com.kirin.desktop.ui.theme.KirinTheme

@Composable
fun KirinDLApp() {
    var selectedDestination by remember {
        mutableStateOf(AppDestination.DASHBOARD)
    }

    KirinTheme {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            Sidebar(
                selectedDestination = selectedDestination,
                onDestinationSelected = { selectedDestination = it },
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(32.dp),
            ) {
                when (selectedDestination) {
                    AppDestination.DASHBOARD -> DashboardScreen()
                    else -> PlaceholderScreen(destination = selectedDestination)
                }
            }
        }
    }
}
