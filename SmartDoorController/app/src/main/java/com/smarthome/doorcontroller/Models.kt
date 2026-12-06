package com.smarthome.doorcontroller

enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED }

enum class DoorState { UNKNOWN, LOCKED, UNLOCKED }

/** The command we have sent and are still waiting for the Arduino to confirm. */
enum class PendingAction { NONE, UNLOCK, LOCK, CHANGE_PIN }

enum class MessageKind { SUCCESS, ERROR, INFO, WARNING }

data class UiMessage(val text: String, val kind: MessageKind)

data class BtDevice(val name: String, val address: String, val paired: Boolean) {
    val isLikelyHc05: Boolean
        get() = name.contains("HC-05", ignoreCase = true) || name.contains("HC05", ignoreCase = true)
}

data class DoorUiState(
    // system
    val bluetoothSupported: Boolean = true,
    val bluetoothEnabled: Boolean = true,
    val hasConnectPermission: Boolean = false,
    val hasScanPermission: Boolean = false,

    // connection
    val connection: ConnectionState = ConnectionState.DISCONNECTED,
    val activeDeviceName: String? = null,
    val devices: List<BtDevice> = emptyList(),
    val selectedAddress: String? = null,
    val scanning: Boolean = false,
    val deviceMessage: UiMessage? = null,

    // door
    val door: DoorState = DoorState.UNKNOWN,
    val autoLocked: Boolean = false,
    val pending: PendingAction = PendingAction.NONE,
    val countdownMillis: Long? = null,
    val dashboardMessage: UiMessage? = null,
    val pinMessage: UiMessage? = null,
)
