package com.example.wandremote

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.delay
import com.example.wandremote.navigation.ModeDestination
import com.example.wandremote.navigation.Routes
import com.example.wandremote.network.ConnectionState
import com.example.wandremote.network.companionConnected
import com.example.wandremote.network.isHealthy
import com.example.wandremote.ui.components.ConnectionStatusChip
import com.example.wandremote.ui.screens.calibration.CalibrationScreen
import com.example.wandremote.ui.screens.connect.ConnectScreen
import com.example.wandremote.ui.screens.debug.SensorDebugScreen
import com.example.wandremote.ui.screens.pointer.PointerScreen
import com.example.wandremote.ui.screens.touchpad.TouchpadScreen
import com.example.wandremote.ui.screens.settings.SettingsScreen
import com.example.wandremote.ui.screens.threed.ThreeDScreen
import com.example.wandremote.ui.screens.config.ConfigScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WandRemoteApp() {
    val navController = rememberNavController()
    val vm: WandViewModel = viewModel()

    val connection by vm.connectionState.collectAsState()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val isMode = ModeDestination.entries.any { it.route == route }
    val showBars = route != null && route != Routes.CONNECT
    var menuOpen by remember { mutableStateOf(false) }
    val editingLayout by vm.editingLayout.collectAsState()

    // While a remote screen is open and connected, the phone must not lock in the middle of a presentation.
    val view = LocalView.current
    val keepAwake = isMode && connection !is ConnectionState.Disconnected
    DisposableEffect(keepAwake) {
        view.keepScreenOn = keepAwake
        onDispose { view.keepScreenOn = false }
    }

    // The PC app's 3D viewer always shows the phone: stream the live pose while in the foreground and connected to
    // the PC app. The 3D screen sends its own orientation instead.
    val livePose = connection.companionConnected && route != null && route != Routes.CONNECT && route != Routes.THREE_D
    LifecycleResumeEffect(livePose) {
        vm.setLivePose(livePose)
        onPauseOrDispose { vm.setLivePose(false) }
    }

    // Connection lost while on a remote screen: a double buzz (the banner below says what happened). The short
    // delay skips deliberate disconnects, which leave the remote screens right away and cancel this effect.
    val healthy = connection.isHealthy
    var hadConnection by remember { mutableStateOf(false) }
    LaunchedEffect(healthy, isMode) {
        if (healthy) {
            hadConnection = true
            return@LaunchedEffect
        }
        if (!isMode || !hadConnection) return@LaunchedEffect
        delay(300)
        vm.haptics.pulse(90)
        delay(180)
        vm.haptics.pulse(90)
    }

    val pairing by vm.pendingPairing.collectAsState()
    LaunchedEffect(pairing) {
        val info = pairing ?: return@LaunchedEffect
        vm.consumePairing()
        vm.connect("PC (${info.host})", info.host, info.udpPort)
        navController.navigate(Routes.POINTER) {
            popUpTo(navController.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }

    // A PC connected via Bluetooth (HID mouse, e.g. Windows right after pairing, or the PC app link): jump to the pointer.
    // Not right after the user tapped Disconnect: a Bluetooth link takes a moment to report that it's down.
    val btConnected = connection is ConnectionState.ConnectedBluetooth || connection is ConnectionState.ConnectedLink
    var leftOnPurpose by remember { mutableStateOf(false) }
    LaunchedEffect(btConnected, route) {
        if (!btConnected) leftOnPurpose = false
        if (btConnected && route == Routes.CONNECT && !leftOnPurpose) {
            navController.navigate(Routes.POINTER) {
                popUpTo(Routes.CONNECT) { inclusive = true }
            }
        }
    }

    fun openSecondary(target: String) {
        menuOpen = false
        navController.navigate(target) { launchSingleTop = true }
    }

    fun disconnect() {
        menuOpen = false
        leftOnPurpose = btConnected
        vm.disconnect()
        navController.navigate(Routes.CONNECT) {
            popUpTo(navController.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }

    Scaffold(
        topBar = {
            if (showBars) {
                TopAppBar(
                    title = { Text(Routes.title(route)) },
                    navigationIcon = {
                        if (!isMode) {
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    },
                    actions = {
                        ConnectionStatusChip(connection)
                        // Hidden while editing the layout: leaving the screen would silently drop the edits.
                        if (!editingLayout) {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More")
                            }
                        }
                        DropdownMenu(expanded = menuOpen && !editingLayout, onDismissRequest = { menuOpen = false }) {
                            if (route == Routes.POINTER) {
                                DropdownMenuItem(text = { Text("Edit layout") }, onClick = {
                                    menuOpen = false
                                    vm.setEditingLayout(true)
                                })
                            }
                            DropdownMenuItem(text = { Text("Settings") }, onClick = { openSecondary(Routes.SETTINGS) })
                            DropdownMenuItem(text = { Text("Disconnect") }, onClick = { disconnect() })
                        }
                    },
                )
            }
        },
        bottomBar = {
            // Still shown (but switched off) while editing the Pointer layout: the editor must have exactly the
            // area the Pointer screen has, or every control would change shape when editing ends. Switched off so
            // the editor isn't left half-way through by a tab switch.
            if (isMode) {
                NavigationBar {
                    ModeDestination.entries.forEach { dest ->
                        NavigationBarItem(
                            selected = route == dest.route,
                            enabled = !editingLayout,
                            onClick = {
                                navController.navigate(dest.route) {
                                    // Pointer is the root once connected (Connect is popped), so the tabs never
                                    // pile up on the back stack: Back from any tab leaves the app.
                                    popUpTo(Routes.POINTER) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (isMode && !healthy) {
                ConnectionLostBanner(connection, onReconnect = {
                    navController.navigate(Routes.CONNECT) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                })
            }
            NavHost(
                navController = navController,
                startDestination = Routes.CONNECT,
                modifier = Modifier.weight(1f),
            ) {
                composable(Routes.CONNECT) {
                    ConnectScreen(vm = vm, onConnect = { name, host, port ->
                        vm.connect(name, host, port)
                        navController.navigate(Routes.POINTER) {
                            popUpTo(Routes.CONNECT) { inclusive = true }
                        }
                    })
                }
                composable(Routes.POINTER) { PointerScreen(vm) }
                composable(Routes.TOUCHPAD) { TouchpadScreen(vm) }
                composable(Routes.CONFIG) {
                    ConfigScreen(
                        vm,
                        onOpenCalibration = { navController.navigate(Routes.CALIBRATION) { launchSingleTop = true } },
                        onOpenSensorDebug = { navController.navigate(Routes.DEBUG) { launchSingleTop = true } },
                    )
                }
                composable(Routes.THREE_D) { ThreeDScreen(vm) }
                composable(Routes.CALIBRATION) { CalibrationScreen(vm) }
                composable(Routes.SETTINGS) { SettingsScreen(vm) }
                composable(Routes.DEBUG) { SensorDebugScreen(vm) }
            }
        }
    }
}

/** Shown above the remote screens while the connection is down or the PC stopped answering. */
@Composable
private fun ConnectionLostBanner(state: ConnectionState, onReconnect: () -> Unit) {
    val text = when (state) {
        ConnectionState.Disconnected -> "Not connected."
        is ConnectionState.ConnectedLink -> "The PC app isn't answering over Bluetooth. Is it still running?"
        else -> "The PC isn't answering. Is the PC app running, and are both on the same network?"
    }
    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            if (state == ConnectionState.Disconnected) {
                TextButton(onClick = onReconnect) { Text("Connect") }
            }
        }
    }
}
