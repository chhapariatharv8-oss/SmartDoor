package com.smarthome.doorcontroller

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smarthome.doorcontroller.bluetooth.BluetoothSppClient
import com.smarthome.doorcontroller.bluetooth.BluetoothUnavailableException
import com.smarthome.doorcontroller.bluetooth.BtPermissions
import com.smarthome.doorcontroller.bluetooth.DiscoveryEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class DoorViewModel(app: Application) : AndroidViewModel(app) {

    private companion object {
        const val RESPONSE_TIMEOUT_MS = 6_000L
    }

    private val client = BluetoothSppClient(app)

    private val _ui = MutableStateFlow(DoorUiState())
    val ui: StateFlow<DoorUiState> = _ui.asStateFlow()

    // PIN inputs exist only in memory and are wiped after every operation. They are never stored.
    var pin by mutableStateOf("")
        private set
    var oldPin by mutableStateOf("")
        private set
    var newPin by mutableStateOf("")
        private set
    var confirmPin by mutableStateOf("")
        private set

    private var scanJob: Job? = null
    private var timeoutJob: Job? = null
    private var countdownJob: Job? = null
    private val foundDevices = LinkedHashMap<String, BtDevice>()

    init {
        refreshSystemState()
        viewModelScope.launch { client.state.collect { onConnectionState(it) } }
        viewModelScope.launch { client.lines.collect { onLine(it) } }
        viewModelScope.launch { client.connectionLost.collect { onConnectionLost() } }
    }

    // ------------------------------------------------------------ PIN inputs

    fun onPinChange(value: String) { pin = sanitize(value) }
    fun onOldPinChange(value: String) { oldPin = sanitize(value) }
    fun onNewPinChange(value: String) { newPin = sanitize(value) }
    fun onConfirmPinChange(value: String) { confirmPin = sanitize(value) }

    private fun sanitize(value: String) = value.filter { it in '0'..'9' }.take(Protocol.PIN_LENGTH)

    private fun clearAllPins() {
        pin = ""
        oldPin = ""
        newPin = ""
        confirmPin = ""
    }

    // ----------------------------------------------------------- system state

    fun refreshSystemState() {
        val ctx = getApplication<Application>()
        val canConnect = BtPermissions.hasConnect(ctx)
        _ui.update {
            it.copy(
                bluetoothSupported = client.isSupported,
                bluetoothEnabled = client.isEnabled,
                hasConnectPermission = canConnect,
                hasScanPermission = BtPermissions.hasScan(ctx),
            )
        }
        if (canConnect && client.isSupported && client.isEnabled) refreshDevices()
    }

    // ---------------------------------------------------------------- devices

    private fun refreshDevices() {
        val paired = client.pairedDevices()
        val pairedAddresses = paired.map { it.address }.toSet()
        val others = foundDevices.values.filter { it.address !in pairedAddresses }
        val byHc05First = compareByDescending<BtDevice> { it.isLikelyHc05 }.thenBy { it.name.lowercase() }
        val list = paired.sortedWith(byHc05First) + others.sortedWith(byHc05First)

        _ui.update { st ->
            val keep = st.selectedAddress?.takeIf { a -> list.any { it.address == a && it.paired } }
            val selected = keep ?: list.firstOrNull { it.isLikelyHc05 && it.paired }?.address
            st.copy(devices = list, selectedAddress = selected)
        }
    }

    fun startScan() {
        val st = _ui.value
        if (!st.bluetoothEnabled) {
            _ui.update { it.copy(deviceMessage = UiMessage("Turn Bluetooth on to scan.", MessageKind.ERROR)) }
            return
        }
        if (!st.hasScanPermission) {
            _ui.update {
                it.copy(deviceMessage = UiMessage("Allow the permission request to scan for devices.", MessageKind.ERROR))
            }
            return
        }
        scanJob?.cancel()
        foundDevices.clear()
        _ui.update { it.copy(scanning = true, deviceMessage = null) }
        refreshDevices()

        scanJob = viewModelScope.launch {
            client.discover().collect { event ->
                when (event) {
                    is DiscoveryEvent.Found -> {
                        foundDevices[event.device.address] = event.device
                        refreshDevices()
                    }
                    DiscoveryEvent.BondChanged -> refreshDevices()
                    DiscoveryEvent.Finished -> _ui.update {
                        it.copy(
                            scanning = false,
                            deviceMessage = if (foundDevices.isEmpty()) UiMessage(
                                "Scan finished and nothing new was found. Make sure the HC-05 is powered on. " +
                                    "On Android 11 or older, Location must also be switched on.",
                                MessageKind.INFO,
                            ) else null,
                        )
                    }
                }
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        _ui.update { it.copy(scanning = false) }
    }

    fun onDeviceClicked(device: BtDevice) {
        if (device.paired) {
            _ui.update { it.copy(selectedAddress = device.address) }
        } else {
            val started = client.pair(device.address)
            _ui.update {
                it.copy(
                    deviceMessage = if (started) UiMessage(
                        "Pairing with ${device.name}. When your phone asks for the Bluetooth pairing code, " +
                            "enter the HC-05 code (usually 1234 or 0000).",
                        MessageKind.INFO,
                    ) else UiMessage("Could not start pairing with ${device.name}.", MessageKind.ERROR)
                )
            }
        }
    }

    // ------------------------------------------------------------- connection

    fun connectSelected() {
        val st = _ui.value
        val device = st.devices.firstOrNull { it.address == st.selectedAddress && it.paired }
        if (device == null) {
            _ui.update {
                it.copy(deviceMessage = UiMessage("Select your paired HC-05 from the list first.", MessageKind.ERROR))
            }
            return
        }
        if (!st.hasConnectPermission) {
            _ui.update {
                it.copy(deviceMessage = UiMessage("Bluetooth permission is required to connect.", MessageKind.ERROR))
            }
            return
        }
        if (!st.bluetoothEnabled) {
            _ui.update { it.copy(deviceMessage = UiMessage("Turn Bluetooth on first.", MessageKind.ERROR)) }
            return
        }
        if (st.connection != ConnectionState.DISCONNECTED) return

        stopScan()
        _ui.update {
            it.copy(
                connection = ConnectionState.CONNECTING,
                activeDeviceName = device.name,
                deviceMessage = null,
                dashboardMessage = null,
            )
        }
        viewModelScope.launch {
            client.connect(device.address)
                .onSuccess {
                    _ui.update {
                        it.copy(
                            deviceMessage = UiMessage("Connected to ${device.name}.", MessageKind.SUCCESS),
                            dashboardMessage = UiMessage(
                                "Connected to ${device.name}. Enter your PIN to control the door.",
                                MessageKind.INFO,
                            ),
                        )
                    }
                }
                .onFailure { e ->
                    _ui.update {
                        it.copy(
                            connection = ConnectionState.DISCONNECTED,
                            activeDeviceName = null,
                            deviceMessage = UiMessage(friendlyError(e), MessageKind.ERROR),
                        )
                    }
                }
        }
    }

    fun disconnect() {
        client.disconnect()
        _ui.update {
            it.copy(
                deviceMessage = UiMessage("Disconnected from the door controller.", MessageKind.INFO),
                dashboardMessage = null,
            )
        }
    }

    private fun friendlyError(e: Throwable): String = when (e) {
        is BluetoothUnavailableException -> e.message ?: "Bluetooth is not available."
        is SecurityException -> "Bluetooth permission was denied. Allow it in the app settings and try again."
        is IllegalArgumentException -> "That Bluetooth address is not valid."
        else -> "Could not connect. Check that the HC-05 is powered (LED blinking), within range, " +
            "already paired with this phone, and not connected to another phone."
    }

    private fun onConnectionState(state: ConnectionState) {
        _ui.update { it.copy(connection = state) }
        if (state != ConnectionState.DISCONNECTED) return

        val previouslyPending = _ui.value.pending
        timeoutJob?.cancel()
        stopCountdown()
        clearAllPins()
        _ui.update {
            it.copy(
                door = DoorState.UNKNOWN,
                autoLocked = false,
                pending = PendingAction.NONE,
                activeDeviceName = null,
            )
        }
        if (previouslyPending == PendingAction.CHANGE_PIN) {
            post(
                PendingAction.CHANGE_PIN,
                UiMessage(
                    "The connection dropped before the door controller confirmed. Your PIN may or may not " +
                        "have changed. Reconnect and try your OLD PIN first.",
                    MessageKind.WARNING,
                ),
            )
        }
    }

    private fun onConnectionLost() {
        _ui.update {
            it.copy(
                deviceMessage = UiMessage("Connection to the door controller was lost.", MessageKind.ERROR),
                dashboardMessage = UiMessage(
                    "Bluetooth connection lost. The door still locks by itself. Reconnect to keep controlling it.",
                    MessageKind.ERROR,
                ),
            )
        }
    }

    // --------------------------------------------------------------- commands

    fun unlock() = submitPinCommand(PendingAction.UNLOCK)
    fun lock() = submitPinCommand(PendingAction.LOCK)

    private fun submitPinCommand(action: PendingAction) {
        if (!canSend(action)) return
        val entered = pin
        if (!Protocol.isValidPin(entered)) {
            post(action, UiMessage("Enter your ${Protocol.PIN_LENGTH}-digit PIN first.", MessageKind.ERROR))
            return
        }
        val command = if (action == PendingAction.UNLOCK) Protocol.unlock(entered) else Protocol.lock(entered)
        pin = ""
        transmit(action, command)
    }

    fun changePin() {
        val action = PendingAction.CHANGE_PIN
        if (!canSend(action)) return

        val old = oldPin
        val new = newPin
        val confirm = confirmPin
        val error = when {
            !Protocol.isValidPin(old) -> "Enter your current ${Protocol.PIN_LENGTH}-digit PIN."
            !Protocol.isValidPin(new) -> "The new PIN must be exactly ${Protocol.PIN_LENGTH} digits."
            new != confirm -> "The new PIN and the confirmation do not match."
            new == old -> "The new PIN must be different from the old PIN."
            else -> null
        }
        if (error != null) {
            post(action, UiMessage(error, MessageKind.ERROR))
            return
        }
        val command = Protocol.changePin(old, new)
        oldPin = ""
        newPin = ""
        confirmPin = ""
        transmit(action, command)
    }

    private fun canSend(action: PendingAction): Boolean {
        val st = _ui.value
        return when {
            st.connection != ConnectionState.CONNECTED -> {
                post(
                    action,
                    UiMessage("Not connected. Open the Bluetooth tab and connect to the HC-05 first.", MessageKind.ERROR),
                )
                false
            }
            st.pending != PendingAction.NONE -> {
                post(action, UiMessage("Please wait for the previous command to finish.", MessageKind.INFO))
                false
            }
            else -> true
        }
    }

    /** Sends the already-validated command and waits for the Arduino's reply (never assumes success). */
    private fun transmit(action: PendingAction, command: String) {
        _ui.update { it.copy(pending = action, autoLocked = false) }
        post(action, UiMessage("Waiting for the door controller to confirm…", MessageKind.INFO))

        timeoutJob?.cancel()
        timeoutJob = viewModelScope.launch {
            delay(RESPONSE_TIMEOUT_MS)
            if (_ui.value.pending == action) {
                _ui.update { it.copy(pending = PendingAction.NONE) }
                post(
                    action,
                    UiMessage(
                        "No reply from the door controller. Check the HC-05 and Arduino power, then try again.",
                        MessageKind.ERROR,
                    ),
                )
            }
        }
        viewModelScope.launch {
            client.sendLine(command).onFailure {
                timeoutJob?.cancel()
                _ui.update { it.copy(pending = PendingAction.NONE) }
                post(action, UiMessage("Could not send the command. Check the Bluetooth connection.", MessageKind.ERROR))
            }
        }
    }

    private fun post(action: PendingAction, message: UiMessage?) {
        _ui.update {
            if (action == PendingAction.CHANGE_PIN) it.copy(pinMessage = message)
            else it.copy(dashboardMessage = message)
        }
    }

    private fun resolvePending(action: PendingAction) {
        if (_ui.value.pending == action) {
            timeoutJob?.cancel()
            _ui.update { it.copy(pending = PendingAction.NONE) }
        }
    }

    // ------------------------------------------------------ Arduino responses

    private fun onLine(raw: String) {
        when (raw.trim().uppercase()) {
            Protocol.R_UNLOCKED -> {
                val requested = _ui.value.pending == PendingAction.UNLOCK
                resolvePending(PendingAction.UNLOCK)
                _ui.update { it.copy(door = DoorState.UNLOCKED, autoLocked = false) }
                post(
                    PendingAction.UNLOCK,
                    UiMessage(
                        if (requested) "Door unlocked. It will lock automatically in ${Protocol.AUTO_LOCK_SECONDS} seconds."
                        else "Door unlocked at the keypad. It will lock automatically.",
                        MessageKind.SUCCESS,
                    ),
                )
                startCountdown()
            }

            Protocol.R_LOCKED -> {
                val st = _ui.value
                val requested = st.pending == PendingAction.LOCK
                val automatic = !requested && st.door == DoorState.UNLOCKED
                resolvePending(PendingAction.LOCK)
                stopCountdown()
                _ui.update { it.copy(door = DoorState.LOCKED, autoLocked = automatic) }
                post(
                    PendingAction.LOCK,
                    when {
                        requested -> UiMessage("Door locked.", MessageKind.SUCCESS)
                        automatic -> UiMessage("AUTOMATICALLY LOCKED", MessageKind.INFO)
                        else -> UiMessage("Door is locked.", MessageKind.INFO)
                    },
                )
            }

            Protocol.R_WRONG_PIN -> {
                val action = _ui.value.pending
                if (action == PendingAction.UNLOCK || action == PendingAction.LOCK) {
                    resolvePending(action)
                    val what = if (action == PendingAction.UNLOCK) "unlocked" else "locked"
                    post(action, UiMessage("WRONG PIN. The door was not $what.", MessageKind.ERROR))
                } else {
                    post(
                        PendingAction.UNLOCK,
                        UiMessage("A wrong PIN was entered on the door keypad.", MessageKind.WARNING),
                    )
                }
            }

            Protocol.R_WRONG_OLD_PIN -> {
                if (_ui.value.pending == PendingAction.CHANGE_PIN) {
                    resolvePending(PendingAction.CHANGE_PIN)
                    post(
                        PendingAction.CHANGE_PIN,
                        UiMessage("WRONG OLD PIN. Your PIN was not changed.", MessageKind.ERROR),
                    )
                }
            }

            Protocol.R_PIN_CHANGED -> {
                if (_ui.value.pending == PendingAction.CHANGE_PIN) {
                    resolvePending(PendingAction.CHANGE_PIN)
                    post(
                        PendingAction.CHANGE_PIN,
                        UiMessage(
                            "PIN changed successfully. The door keypad now uses the new PIN too.",
                            MessageKind.SUCCESS,
                        ),
                    )
                }
            }

            Protocol.R_READY -> {
                // The Arduino has just (re)started; it always powers up locked.
                timeoutJob?.cancel()
                stopCountdown()
                _ui.update { it.copy(door = DoorState.LOCKED, autoLocked = false, pending = PendingAction.NONE) }
                post(PendingAction.UNLOCK, UiMessage("Door controller is ready.", MessageKind.INFO))
            }

            else -> Unit // ignore anything we do not recognise
        }
    }

    // ---------------------------------------------------------- countdown UI

    /**
     * Purely a display aid. The Arduino owns the real timer: when this reaches zero the door stays
     * shown as UNLOCKED until the Arduino actually reports DOOR LOCKED.
     */
    private fun startCountdown() {
        countdownJob?.cancel()
        val end = SystemClock.elapsedRealtime() + Protocol.AUTO_LOCK_SECONDS * 1000L
        countdownJob = viewModelScope.launch {
            while (true) {
                val left = end - SystemClock.elapsedRealtime()
                if (left <= 0L) break
                _ui.update { it.copy(countdownMillis = left) }
                delay(100)
            }
            _ui.update { it.copy(countdownMillis = 0L) }
            delay(5_000)
            if (_ui.value.door == DoorState.UNLOCKED) {
                post(
                    PendingAction.UNLOCK,
                    UiMessage(
                        "Waiting for the door controller to confirm the lock. Press LOCK DOOR to check.",
                        MessageKind.WARNING,
                    ),
                )
            }
        }
    }

    private fun stopCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        _ui.update { it.copy(countdownMillis = null) }
    }

    override fun onCleared() {
        scanJob?.cancel()
        client.release()
        super.onCleared()
    }
}
