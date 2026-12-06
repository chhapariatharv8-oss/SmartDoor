package com.smarthome.doorcontroller.ui

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smarthome.doorcontroller.DoorViewModel
import com.smarthome.doorcontroller.bluetooth.BtPermissions

private const val TAB_DASHBOARD = 0
private const val TAB_BLUETOOTH = 1
private const val TAB_PIN = 2

private data class TabItem(val label: String, val icon: ImageVector)

private val tabs = listOf(
    TabItem("Dashboard", Icons.Rounded.Home),
    TabItem("Bluetooth", Icons.Rounded.Bluetooth),
    TabItem("Change PIN", Icons.Rounded.VpnKey),
)

@Composable
fun SmartDoorApp(vm: DoorViewModel) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(TAB_DASHBOARD) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { vm.refreshSystemState() }

    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { vm.refreshSystemState() }

    // Ask for the Bluetooth permissions the first time the app opens.
    LaunchedEffect(Unit) {
        if (!BtPermissions.hasAll(context)) permissionLauncher.launch(BtPermissions.all)
    }
    // Pick up changes made in system settings (Bluetooth toggled, permission granted...).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshSystemState() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SmartColors.Navy900, SmartColors.Navy800)))
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                NavigationBar(containerColor = SmartColors.Navy700, tonalElevation = 0.dp) {
                    tabs.forEachIndexed { index, item ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.White,
                                selectedTextColor = SmartColors.Cyan,
                                indicatorColor = SmartColors.Blue,
                                unselectedIconColor = SmartColors.TextMuted,
                                unselectedTextColor = SmartColors.TextMuted,
                            ),
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding)) {
                Crossfade(targetState = tab, label = "tabs") { current ->
                    when (current) {
                        TAB_DASHBOARD -> DashboardScreen(
                            state = state,
                            pin = vm.pin,
                            onPinChange = vm::onPinChange,
                            onUnlock = vm::unlock,
                            onLock = vm::lock,
                            onOpenBluetooth = { tab = TAB_BLUETOOTH },
                        )

                        TAB_BLUETOOTH -> DevicesScreen(
                            state = state,
                            onGrantPermission = { permissionLauncher.launch(BtPermissions.all) },
                            onOpenSettings = {
                                context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                        .setData(Uri.fromParts("package", context.packageName, null))
                                )
                            },
                            onEnableBluetooth = {
                                if (state.hasConnectPermission) {
                                    enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                } else {
                                    permissionLauncher.launch(BtPermissions.all)
                                }
                            },
                            onScan = vm::startScan,
                            onStopScan = vm::stopScan,
                            onDeviceClick = vm::onDeviceClicked,
                            onConnect = vm::connectSelected,
                            onDisconnect = vm::disconnect,
                        )

                        else -> ChangePinScreen(
                            state = state,
                            oldPin = vm.oldPin,
                            newPin = vm.newPin,
                            confirmPin = vm.confirmPin,
                            onOldPinChange = vm::onOldPinChange,
                            onNewPinChange = vm::onNewPinChange,
                            onConfirmPinChange = vm::onConfirmPinChange,
                            onSubmit = vm::changePin,
                        )
                    }
                }
            }
        }
    }
}
