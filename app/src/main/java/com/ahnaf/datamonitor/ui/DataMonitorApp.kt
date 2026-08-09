package com.ahnaf.datamonitor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalContext
import android.app.Activity
import com.ahnaf.datamonitor.widget.WidgetRefreshScheduler
import com.ahnaf.datamonitor.ui.packages.PackagesScreen
import com.ahnaf.datamonitor.ui.dashboard.DashboardScreen
import com.ahnaf.datamonitor.ui.history.HistoryScreen
import com.ahnaf.datamonitor.ui.setup.SetupScreen

private enum class Destination(val label: String, val shortLabel: String) {
    DASHBOARD("Dashboard", "D"),
    CONNECTIONS("Packages", "P"),
    HISTORY("History", "H"),
    SETTINGS("Settings", "S"),
}

@Composable
fun DataMonitorApp(viewModel: DataMonitorViewModel = viewModel()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val requestedDestination = (context as? Activity)?.intent?.getStringExtra("destination")
    var destination by remember(requestedDestination) {
        mutableStateOf(
            when (requestedDestination) {
                "connections" -> Destination.CONNECTIONS
                "history" -> Destination.HISTORY
                "settings" -> Destination.SETTINGS
                else -> Destination.DASHBOARD
            },
        )
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val message by viewModel.message.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner) {
        WidgetRefreshScheduler.schedule(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshUsage()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                Destination.entries.forEach { item ->
                    NavigationBarItem(
                        selected = destination == item,
                        onClick = { destination = item },
                        icon = { Text(item.shortLabel) },
                        label = { Text(item.label) },
                    )
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            when (destination) {
                Destination.DASHBOARD -> DashboardScreen(
                    viewModel = viewModel,
                    onOpenSettings = { destination = Destination.SETTINGS },
                )
                Destination.CONNECTIONS -> PackagesScreen(viewModel)
                Destination.HISTORY -> HistoryScreen(viewModel)
                Destination.SETTINGS -> SetupScreen()
            }
        }
    }
}
