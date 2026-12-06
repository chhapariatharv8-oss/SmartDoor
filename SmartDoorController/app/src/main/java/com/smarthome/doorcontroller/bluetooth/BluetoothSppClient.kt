package com.smarthome.doorcontroller.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.content.ContextCompat
import com.smarthome.doorcontroller.BtDevice
import com.smarthome.doorcontroller.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/** Thrown for problems we can describe in plain language (Bluetooth off, no Bluetooth hardware...). */
class BluetoothUnavailableException(message: String) : IOException(message)

sealed interface DiscoveryEvent {
    data class Found(val device: BtDevice) : DiscoveryEvent
    data object BondChanged : DiscoveryEvent
    data object Finished : DiscoveryEvent
}

/**
 * Bluetooth Classic (RFCOMM / Serial Port Profile) client for an HC-05 module.
 * Lines are newline-terminated ASCII, as sent by the Arduino sketch (9600 baud on the HC-05 side).
 *
 * Callers must hold the permissions in [BtPermissions] before calling into this class.
 */
@SuppressLint("MissingPermission")
class BluetoothSppClient(context: Context) {

    companion object {
        /** The standard Serial Port Profile UUID used by the HC-05. */
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private val appContext = context.applicationContext
    private val adapter: BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()

    @Volatile
    private var socket: BluetoothSocket? = null
    private var readJob: Job? = null

    private val _state = MutableStateFlow(ConnectionState.DISCONNECTED)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _lines = MutableSharedFlow<String>(extraBufferCapacity = 64)

    /** Every complete line received from the Arduino. */
    val lines: SharedFlow<String> = _lines.asSharedFlow()

    private val _lost = MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    /** Emits when the link drops without the user asking for it. */
    val connectionLost: SharedFlow<Unit> = _lost.asSharedFlow()

    val isSupported: Boolean get() = adapter != null
    val isEnabled: Boolean get() = adapter?.isEnabled == true

    // ---------------------------------------------------------------- devices

    fun pairedDevices(): List<BtDevice> = try {
        adapter?.bondedDevices.orEmpty().map { it.toBtDevice(paired = true) }
    } catch (e: SecurityException) {
        emptyList()
    }

    /** Starts the system pairing dialog. Returns false if pairing could not be started. */
    fun pair(address: String): Boolean = try {
        adapter?.getRemoteDevice(address)?.createBond() == true
    } catch (e: Exception) {
        false
    }

    /** Scans for nearby devices until cancelled. Also reports pairing (bond) changes. */
    fun discover(): Flow<DiscoveryEvent> = callbackFlow {
        val bt = adapter
        if (bt == null) {
            close()
            return@callbackFlow
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device = intent.bluetoothDevice() ?: return
                        val paired = device.bondState == BluetoothDevice.BOND_BONDED
                        trySend(DiscoveryEvent.Found(device.toBtDevice(paired)))
                    }
                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> trySend(DiscoveryEvent.BondChanged)
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> trySend(DiscoveryEvent.Finished)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        if (bt.isDiscovering) bt.cancelDiscovery()
        if (!bt.startDiscovery()) trySend(DiscoveryEvent.Finished)

        awaitClose {
            runCatching { appContext.unregisterReceiver(receiver) }
            runCatching { bt.cancelDiscovery() }
        }
    }

    // ------------------------------------------------------------- connection

    suspend fun connect(address: String): Result<Unit> = withContext(Dispatchers.IO) {
        val bt = adapter
            ?: return@withContext Result.failure<Unit>(
                BluetoothUnavailableException("This phone does not support Bluetooth.")
            )
        if (!bt.isEnabled) {
            return@withContext Result.failure<Unit>(BluetoothUnavailableException("Bluetooth is turned off."))
        }

        disconnect()
        _state.value = ConnectionState.CONNECTING

        var created: BluetoothSocket? = null
        try {
            val device = bt.getRemoteDevice(address)
            bt.cancelDiscovery() // discovery slows down / breaks connecting
            val s = device.createRfcommSocketToServiceRecord(SPP_UUID)
            created = s
            socket = s
            s.connect() // blocks until connected or failed
            _state.value = ConnectionState.CONNECTED
            startReader(s)
            Result.success(Unit)
        } catch (e: Exception) {
            runCatching { created?.close() }
            if (socket === created) socket = null
            _state.value = ConnectionState.DISCONNECTED
            Result.failure<Unit>(e)
        }
    }

    fun disconnect() {
        readJob?.cancel()
        readJob = null
        val s = socket
        socket = null
        runCatching { s?.close() }
        _state.value = ConnectionState.DISCONNECTED
    }

    /** Sends [text] followed by a newline. Fails (and reports the drop) if the link is gone. */
    suspend fun sendLine(text: String): Result<Unit> = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val s = socket
            if (s == null || _state.value != ConnectionState.CONNECTED) {
                Result.failure<Unit>(IOException("Not connected."))
            } else {
                try {
                    s.outputStream.write((text + "\n").toByteArray(Charsets.US_ASCII))
                    s.outputStream.flush()
                    Result.success(Unit)
                } catch (e: IOException) {
                    handleLoss(s)
                    Result.failure<Unit>(e)
                }
            }
        }
    }

    fun release() {
        disconnect()
        scope.cancel()
    }

    // --------------------------------------------------------------- internals

    private fun startReader(s: BluetoothSocket) {
        readJob?.cancel()
        readJob = scope.launch {
            val input = s.inputStream
            val buffer = ByteArray(256)
            val line = StringBuilder()
            try {
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) throw IOException("Stream closed")
                    for (i in 0 until n) {
                        val c = (buffer[i].toInt() and 0xFF).toChar()
                        when (c) {
                            '\n' -> {
                                val text = line.toString().trim()
                                line.setLength(0)
                                if (text.isNotEmpty()) _lines.emit(text)
                            }
                            '\r' -> Unit
                            else -> if (line.length < 128) line.append(c)
                        }
                    }
                }
            } catch (e: IOException) {
                handleLoss(s)
            }
        }
    }

    /** Called when reading or writing fails. Does nothing if the user disconnected on purpose. */
    private suspend fun handleLoss(s: BluetoothSocket) {
        if (socket !== s) return
        socket = null
        runCatching { s.close() }
        _state.value = ConnectionState.DISCONNECTED
        _lost.emit(Unit)
    }

    private fun BluetoothDevice.toBtDevice(paired: Boolean) =
        BtDevice(name = name ?: "Unknown device", address = address, paired = paired)

    @Suppress("DEPRECATION")
    private fun Intent.bluetoothDevice(): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= 33) {
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
}
