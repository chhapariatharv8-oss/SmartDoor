package com.smarthome.doorcontroller.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smarthome.doorcontroller.BtDevice
import com.smarthome.doorcontroller.ConnectionState
import com.smarthome.doorcontroller.DoorState
import com.smarthome.doorcontroller.DoorUiState
import com.smarthome.doorcontroller.MessageKind
import com.smarthome.doorcontroller.PendingAction
import com.smarthome.doorcontroller.Protocol
import com.smarthome.doorcontroller.UiMessage

// =============================================================== Dashboard

@Composable
fun DashboardScreen(
    state: DoorUiState,
    pin: String,
    onPinChange: (String) -> Unit,
    onUnlock: () -> Unit,
    onLock: () -> Unit,
    onOpenBluetooth: () -> Unit,
) {
    val connected = state.connection == ConnectionState.CONNECTED
    val busy = state.pending != PendingAction.NONE

    ScreenColumn {
        BrandHeader()

        // ---- Bluetooth status
        SmartCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when (state.connection) {
                        ConnectionState.CONNECTED -> Icons.Rounded.BluetoothConnected
                        ConnectionState.CONNECTING -> Icons.Rounded.BluetoothSearching
                        ConnectionState.DISCONNECTED -> Icons.Rounded.BluetoothDisabled
                    },
                    contentDescription = null,
                    tint = SmartColors.Cyan,
                    modifier = Modifier.size(28.dp),
                )
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("Bluetooth", style = MaterialTheme.typography.labelLarge, color = SmartColors.TextMuted)
                    Text(
                        text = state.activeDeviceName ?: "No device connected",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = SmartColors.TextPrimary,
                    )
                }
                when (state.connection) {
                    ConnectionState.CONNECTED -> StatusPill("CONNECTED", SmartColors.Green)
                    ConnectionState.CONNECTING -> StatusPill("CONNECTING", SmartColors.Amber, pulsing = true)
                    ConnectionState.DISCONNECTED -> StatusPill("DISCONNECTED", SmartColors.Red)
                }
            }
            if (!connected && state.connection != ConnectionState.CONNECTING) {
                TextButton(onClick = onOpenBluetooth, modifier = Modifier.padding(top = 4.dp)) {
                    Text("Connect to HC-05  →", color = SmartColors.Cyan, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // ---- Door status
        SmartCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "DOOR STATUS",
                    style = MaterialTheme.typography.labelLarge,
                    color = SmartColors.TextMuted,
                    letterSpacing = 2.sp,
                )
                Spacer(Modifier.size(12.dp))
                StatusOrb(door = state.door, countdownMillis = state.countdownMillis)
                Spacer(Modifier.size(12.dp))

                val doorColor by animateColorAsState(
                    when (state.door) {
                        DoorState.LOCKED -> SmartColors.Green
                        DoorState.UNLOCKED -> SmartColors.Amber
                        DoorState.UNKNOWN -> SmartColors.TextMuted
                    },
                    label = "doorLabelColor",
                )
                AnimatedContent(
                    targetState = state.door,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "doorLabel",
                ) { door ->
                    Text(
                        text = when (door) {
                            DoorState.LOCKED -> "LOCKED"
                            DoorState.UNLOCKED -> "UNLOCKED"
                            DoorState.UNKNOWN -> "UNKNOWN"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 3.sp,
                        color = doorColor,
                    )
                }
                Text(
                    text = doorSubtitle(state),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SmartColors.TextMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        // ---- Controls
        SmartCard {
            Text(
                "Door Control",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = SmartColors.TextPrimary,
            )
            Spacer(Modifier.size(12.dp))
            PinField(
                label = "Enter ${Protocol.PIN_LENGTH}-digit PIN",
                value = pin,
                onValueChange = onPinChange,
                enabled = !busy,
                imeAction = ImeAction.Done,
            )
            Spacer(Modifier.size(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppButton(
                    text = "UNLOCK DOOR",
                    icon = Icons.Rounded.LockOpen,
                    onClick = onUnlock,
                    modifier = Modifier.weight(1f),
                    enabled = connected && !busy,
                    loading = state.pending == PendingAction.UNLOCK,
                )
                AppButton(
                    text = "LOCK DOOR",
                    icon = Icons.Rounded.Lock,
                    onClick = onLock,
                    modifier = Modifier.weight(1f),
                    enabled = connected && !busy,
                    filled = false,
                    color = SmartColors.Cyan,
                    loading = state.pending == PendingAction.LOCK,
                )
            }
            if (!connected) {
                Text(
                    "Connect to the door controller to enable these buttons.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SmartColors.TextMuted,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            Spacer(Modifier.size(if (state.dashboardMessage != null) 14.dp else 0.dp))
            MessageBanner(state.dashboardMessage)
        }
    }
}

@Composable
private fun BrandHeader() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(SmartColors.Blue, SmartColors.Cyan))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Home, contentDescription = null, tint = SmartColors.Navy900, modifier = Modifier.size(30.dp))
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text(
                "SMART HOME",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 3.sp,
                color = SmartColors.TextPrimary,
            )
            Text(
                "SMART DOOR CONTROLLER",
                style = MaterialTheme.typography.labelMedium,
                letterSpacing = 1.5.sp,
                color = SmartColors.Cyan,
            )
        }
    }
}

private fun doorSubtitle(state: DoorUiState): String = when (state.door) {
    DoorState.LOCKED ->
        if (state.autoLocked) "AUTOMATICALLY LOCKED" else "The door is secured"
    DoorState.UNLOCKED -> {
        val ms = state.countdownMillis
        when {
            ms == null -> "Waiting for the door controller…"
            ms > 0 -> "Locks automatically in ${((ms + 999) / 1000)} s"
            else -> "Waiting for the door controller to lock…"
        }
    }
    DoorState.UNKNOWN ->
        if (state.connection == ConnectionState.CONNECTED) "Status appears after the first door response"
        else "Connect to the HC-05 to see the door status"
}

// ================================================================ Bluetooth

@Composable
fun DevicesScreen(
    state: DoorUiState,
    onGrantPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onScan: () -> Unit,
    onStopScan: () -> Unit,
    onDeviceClick: (BtDevice) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    ScreenColumn {
        ScreenHeader("Bluetooth", "Connect to the HC-05 module on your Arduino")

        when {
            !state.bluetoothSupported -> MessageBanner(
                UiMessage("This phone does not support Bluetooth, so it cannot control the door.", MessageKind.ERROR)
            )

            !state.hasConnectPermission -> SmartCard {
                Icon(Icons.Rounded.Shield, null, tint = SmartColors.Cyan, modifier = Modifier.size(32.dp))
                Spacer(Modifier.size(10.dp))
                Text(
                    "Permission needed",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SmartColors.TextPrimary,
                )
                Text(
                    "Allow “Nearby devices” so the app can find and talk to your HC-05. " +
                        "It is only used to connect to the door controller.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SmartColors.TextMuted,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                AppButton("GRANT PERMISSION", Icons.Rounded.CheckCircle, onGrantPermission, Modifier.fillMaxWidth())
                Spacer(Modifier.size(8.dp))
                AppButton(
                    "OPEN APP SETTINGS", Icons.Rounded.Settings, onOpenSettings, Modifier.fillMaxWidth(),
                    filled = false, color = SmartColors.TextMuted,
                )
            }

            !state.bluetoothEnabled -> SmartCard {
                Icon(Icons.Rounded.BluetoothDisabled, null, tint = SmartColors.Amber, modifier = Modifier.size(32.dp))
                Spacer(Modifier.size(10.dp))
                Text(
                    "Bluetooth is off",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SmartColors.TextPrimary,
                )
                Text(
                    "Turn Bluetooth on to connect to the door controller.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SmartColors.TextMuted,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                AppButton("TURN ON BLUETOOTH", Icons.Rounded.Bluetooth, onEnableBluetooth, Modifier.fillMaxWidth())
            }

            else -> {
                ConnectionControlCard(state, onConnect, onDisconnect)
                DeviceListCard(state, onScan, onStopScan, onDeviceClick)
            }
        }

        MessageBanner(state.deviceMessage)
    }
}

@Composable
private fun ConnectionControlCard(state: DoorUiState, onConnect: () -> Unit, onDisconnect: () -> Unit) {
    val selected = state.devices.firstOrNull { it.address == state.selectedAddress }
    SmartCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Selected device", style = MaterialTheme.typography.labelLarge, color = SmartColors.TextMuted)
                Text(
                    text = state.activeDeviceName ?: selected?.name ?: "None selected",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SmartColors.TextPrimary,
                )
            }
            when (state.connection) {
                ConnectionState.CONNECTED -> StatusPill("CONNECTED", SmartColors.Green)
                ConnectionState.CONNECTING -> StatusPill("CONNECTING", SmartColors.Amber, pulsing = true)
                ConnectionState.DISCONNECTED -> StatusPill("DISCONNECTED", SmartColors.Red)
            }
        }
        Spacer(Modifier.size(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppButton(
                text = "CONNECT",
                icon = Icons.Rounded.Link,
                onClick = onConnect,
                modifier = Modifier.weight(1f),
                enabled = selected != null && state.connection == ConnectionState.DISCONNECTED,
                loading = state.connection == ConnectionState.CONNECTING,
            )
            AppButton(
                text = "DISCONNECT",
                icon = Icons.Rounded.LinkOff,
                onClick = onDisconnect,
                modifier = Modifier.weight(1f),
                enabled = state.connection == ConnectionState.CONNECTED,
                filled = false,
                color = SmartColors.Red,
            )
        }
    }
}

@Composable
private fun DeviceListCard(
    state: DoorUiState,
    onScan: () -> Unit,
    onStopScan: () -> Unit,
    onDeviceClick: (BtDevice) -> Unit,
) {
    SmartCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Devices",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = SmartColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = if (state.scanning) onStopScan else onScan) {
                Icon(
                    if (state.scanning) Icons.Rounded.Refresh else Icons.Rounded.Search,
                    contentDescription = null,
                    tint = SmartColors.Cyan,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (state.scanning) "STOP" else "SCAN", color = SmartColors.Cyan, fontWeight = FontWeight.Bold)
            }
        }
        if (state.scanning) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                color = SmartColors.Cyan,
                trackColor = SmartColors.Navy600,
            )
        }
        if (state.devices.isEmpty()) {
            Text(
                "No devices yet. Press SCAN, or pair the HC-05 in your phone’s Bluetooth settings first " +
                    "(pairing code is usually 1234 or 0000).",
                style = MaterialTheme.typography.bodyMedium,
                color = SmartColors.TextMuted,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.devices.forEach { device ->
                    DeviceRow(
                        device = device,
                        selected = device.address == state.selectedAddress,
                        onClick = { onDeviceClick(device) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(device: BtDevice, selected: Boolean, onClick: () -> Unit) {
    val borderColor by animateColorAsState(
        if (selected) SmartColors.Blue else SmartColors.Outline,
        label = "rowBorder",
    )
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) SmartColors.Navy600 else SmartColors.Navy800)
            .border(1.5.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (device.paired) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
            contentDescription = null,
            tint = if (device.paired) SmartColors.Cyan else SmartColors.TextMuted,
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                device.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = SmartColors.TextPrimary,
            )
            Text(device.address, style = MaterialTheme.typography.bodySmall, color = SmartColors.TextMuted)
            if (!device.paired) {
                Text("Not paired · tap to pair", style = MaterialTheme.typography.bodySmall, color = SmartColors.Amber)
            }
        }
        if (device.isLikelyHc05) {
            Text(
                "HC-05",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = SmartColors.Navy900,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(SmartColors.Cyan)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        if (selected) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = SmartColors.Blue)
        }
    }
}

// =========================================================== Change password

@Composable
fun ChangePinScreen(
    state: DoorUiState,
    oldPin: String,
    newPin: String,
    confirmPin: String,
    onOldPinChange: (String) -> Unit,
    onNewPinChange: (String) -> Unit,
    onConfirmPinChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val connected = state.connection == ConnectionState.CONNECTED
    val busy = state.pending != PendingAction.NONE
    val mismatch = confirmPin.length == Protocol.PIN_LENGTH && newPin.length == Protocol.PIN_LENGTH && confirmPin != newPin

    ScreenColumn {
        ScreenHeader("Change Password", "Set a new PIN for the app and the door keypad")

        SmartCard {
            PinField("Old PIN", oldPin, onOldPinChange, enabled = !busy)
            Spacer(Modifier.size(12.dp))
            PinField("New PIN", newPin, onNewPinChange, enabled = !busy)
            Spacer(Modifier.size(12.dp))
            PinField(
                label = "Confirm new PIN",
                value = confirmPin,
                onValueChange = onConfirmPinChange,
                enabled = !busy,
                imeAction = ImeAction.Done,
                error = if (mismatch) "PINs do not match" else null,
            )
            Spacer(Modifier.size(16.dp))
            AppButton(
                text = "CHANGE PASSWORD",
                icon = Icons.Rounded.VpnKey,
                onClick = onSubmit,
                modifier = Modifier.fillMaxWidth(),
                enabled = connected && !busy,
                loading = state.pending == PendingAction.CHANGE_PIN,
            )
            if (!connected) {
                Text(
                    "Connect to the door controller to change the PIN.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SmartColors.TextMuted,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            Spacer(Modifier.size(if (state.pinMessage != null) 14.dp else 0.dp))
            MessageBanner(state.pinMessage)
        }

        SmartCard {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.Shield, null, tint = SmartColors.Cyan, modifier = Modifier.size(22.dp))
                Text(
                    "The door controller checks your old PIN and saves the new one in its own memory " +
                        "(EEPROM), so it survives a restart. Only someone who knows the current PIN can change it, " +
                        "and the app shows success only after the controller confirms.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SmartColors.TextMuted,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
    }
}
