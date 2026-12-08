package com.zoyi.openosc.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/**
 * Native Bluetooth LE GATT transport for OpenOSC ESP32-C3 / ESP32-S3 Companion.
 * Verified against `OpenOSC-main/src/esp32/ble_scpi.py`:
 * - Nordic UART Service (NUS):
 *   - Service: 6e400001-b5a3-f393-e0a9-e50e24dcca9e (also advertised in ScanRecord)
 *   - RX (Write with response): 6e400002-b5a3-f393-e0a9-e50e24dcca9e
 *   - TX (Notify): 6e400003-b5a3-f393-e0a9-e50e24dcca9e
 */
class BleGattTransport(
    private val context: Context
) : ScpiTransport {

    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        val RX_CHAR_UUID: UUID = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
        val TX_CHAR_UUID: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    private val _state = MutableStateFlow<TransportState>(TransportState.Disconnected)
    override val state: StateFlow<TransportState> = _state.asStateFlow()

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 128)
    override val incomingBytes: Flow<ByteArray> = _incoming.asSharedFlow()

    override val isWireless: Boolean = true

    private var gatt: BluetoothGatt? = null
    private var rxChar: BluetoothGattCharacteristic? = null
    private var maxPayloadBytes: Int = 20

    private val writeMutex = Mutex()
    private var writeCompletion: CompletableDeferred<Boolean>? = null

    /**
     * Scans for BLE devices advertising the OpenOSC UART Service UUID.
     * Requires BLUETOOTH_SCAN permission on Android 12+.
     */
    @SuppressLint("MissingPermission")
    suspend fun scanOpenOscDevices(durationMs: Long = 4000L): List<TransportTarget.Ble> {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val scanner = btManager.adapter?.bluetoothLeScanner ?: return emptyList()

        val found = LinkedHashMap<String, TransportTarget.Ble>()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val dev = result.device ?: return
                val name = result.scanRecord?.deviceName ?: dev.name
                found[dev.address] = TransportTarget.Ble(address = dev.address, name = name)
            }
        }

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        scanner.startScan(listOf(filter), settings, callback)
        try {
            delay(durationMs)
        } finally {
            scanner.stopScan(callback)
        }
        return found.values.toList()
    }

    @SuppressLint("MissingPermission")
    override suspend fun connect(target: TransportTarget) {
        val bleTarget = target as? TransportTarget.Ble
            ?: throw IllegalArgumentException("BleGattTransport requires TransportTarget.Ble")

        disconnect()
        _state.value = TransportState.Connecting(bleTarget)
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter? = btManager.adapter
        val device = adapter?.getRemoteDevice(bleTarget.address)
        if (device == null) {
            _state.value = TransportState.Failed("Bluetooth device not found: ${bleTarget.address}")
            return
        }

        gatt = device.connectGatt(context, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    gatt.requestMtu(247)
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    writeCompletion?.complete(false)
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        _state.value = TransportState.Failed("Rozłączono BLE (status=$status)")
                    } else {
                        _state.value = TransportState.Disconnected
                    }
                }
            }

            override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    maxPayloadBytes = (mtu - 3).coerceAtLeast(20)
                }
                gatt.discoverServices()
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    _state.value = TransportState.Failed("BLE discoverServices failed (status=$status)")
                    return
                }
                val service = gatt.getService(SERVICE_UUID)
                rxChar = service?.getCharacteristic(RX_CHAR_UUID)
                val txChar = service?.getCharacteristic(TX_CHAR_UUID)
                if (rxChar == null || txChar == null) {
                    _state.value = TransportState.Failed("OpenOSC BLE GATT service/characteristics not found")
                    return
                }
                gatt.setCharacteristicNotification(txChar, true)
                val cccd = txChar.getDescriptor(CCCD_UUID)
                if (cccd != null) {
                    val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                            android.bluetooth.BluetoothStatusCodes.SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        gatt.writeDescriptor(cccd)
                    }
                    if (!started) {
                        _state.value = TransportState.Connected(bleTarget)
                    }
                } else {
                    _state.value = TransportState.Connected(bleTarget)
                }
            }

            override fun onDescriptorWrite(
                gatt: BluetoothGatt,
                descriptor: BluetoothGattDescriptor,
                status: Int
            ) {
                if (descriptor.uuid == CCCD_UUID) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        _state.value = TransportState.Connected(bleTarget)
                    } else {
                        _state.value = TransportState.Failed("BLE CCCD write failed (status=$status)")
                    }
                }
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                writeCompletion?.complete(status == BluetoothGatt.GATT_SUCCESS)
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                if (characteristic.uuid == TX_CHAR_UUID) {
                    @Suppress("DEPRECATION")
                    characteristic.value?.let { _incoming.tryEmit(it) }
                }
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                if (characteristic.uuid == TX_CHAR_UUID) {
                    _incoming.tryEmit(value)
                }
            }
        })
    }

    @SuppressLint("MissingPermission")
    override suspend fun write(bytes: ByteArray): Boolean = writeMutex.withLock {
        val g = gatt ?: return@withLock false
        val ch = rxChar ?: return@withLock false

        var offset = 0
        while (offset < bytes.size) {
            val end = (offset + maxPayloadBytes).coerceAtMost(bytes.size)
            val chunk = bytes.copyOfRange(offset, end)
            val deferred = CompletableDeferred<Boolean>()
            writeCompletion = deferred

            val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(ch, chunk, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
                    android.bluetooth.BluetoothStatusCodes.SUCCESS
            } else {
                ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                @Suppress("DEPRECATION")
                ch.value = chunk
                @Suppress("DEPRECATION")
                g.writeCharacteristic(ch)
            }

            if (!started) {
                writeCompletion = null
                return@withLock false
            }

            val ok = withTimeoutOrNull(3000L) { deferred.await() } ?: false
            writeCompletion = null
            if (!ok) return@withLock false

            offset = end
        }
        true
    }

    @SuppressLint("MissingPermission")
    override suspend fun disconnect() {
        writeCompletion?.complete(false)
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        rxChar = null
        _state.value = TransportState.Disconnected
    }
}
