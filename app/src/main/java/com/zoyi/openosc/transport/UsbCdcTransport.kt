package com.zoyi.openosc.transport

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import com.hoho.android.usbserial.driver.CdcAcmSerialDriver
import com.hoho.android.usbserial.driver.ProbeTable
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.hoho.android.usbserial.util.SerialInputOutputManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * USB CDC-ACM transport using Android USB Host API + usb-serial-for-android.
 * ZOYI ZT703S / ZT706S uses STMicroelectronics CDC VID=0x0483, PID=0x572A.
 * Automatically requests USB Host permission when needed.
 */
class UsbCdcTransport(
    private val context: Context
) : ScpiTransport, SerialInputOutputManager.Listener {

    companion object {
        const val ZOYI_VID = 0x0483
        const val ZOYI_PID = 0x572A
        private const val BAUD_RATE = 115200
        private const val WRITE_TIMEOUT_MS = 1000
        private const val DTR_SETTLE_MS = 200L
        private const val ACTION_USB_PERMISSION = "com.zoyi.openosc.USB_PERMISSION"

        fun createProber(): UsbSerialProber {
            val table = ProbeTable()
            table.addProduct(ZOYI_VID, ZOYI_PID, CdcAcmSerialDriver::class.java)
            table.addProduct(ZOYI_VID, 0x5740, CdcAcmSerialDriver::class.java)
            return UsbSerialProber(table)
        }
    }

    private val _state = MutableStateFlow<TransportState>(TransportState.Disconnected)
    override val state: StateFlow<TransportState> = _state.asStateFlow()

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    override val incomingBytes: Flow<ByteArray> = _incoming.asSharedFlow()

    override val isWireless: Boolean = false

    private var port: UsbSerialPort? = null
    private var ioManager: SerialInputOutputManager? = null

    fun discoverZoyiDevices(): List<TransportTarget.Usb> {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        return createProber().findAllDrivers(usbManager).map { driver ->
            val dev = driver.device
            TransportTarget.Usb(
                deviceName = dev.deviceName,
                vendorId = dev.vendorId,
                productId = dev.productId
            )
        }
    }

    private suspend fun requestUsbPermission(usbManager: UsbManager, device: UsbDevice): Boolean {
        if (usbManager.hasPermission(device)) return true

        val granted = withTimeoutOrNull(30_000L) {
            suspendCancellableCoroutine { cont ->
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(ctx: Context?, intent: Intent?) {
                        if (intent?.action == ACTION_USB_PERMISSION) {
                            try {
                                context.unregisterReceiver(this)
                            } catch (_: Exception) {
                            }
                            val ok = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                            if (cont.isActive) cont.resume(ok)
                        }
                    }
                }

                val filter = IntentFilter(ACTION_USB_PERMISSION)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    // System UsbManager sends the permission broadcast from system_server
                    context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    @Suppress("UnspecifiedRegisterReceiverFlag")
                    context.registerReceiver(receiver, filter)
                }

                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    device.deviceId,
                    Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
                    flags
                )

                cont.invokeOnCancellation {
                    try {
                        context.unregisterReceiver(receiver)
                    } catch (_: Exception) {
                    }
                }

                usbManager.requestPermission(device, pi)
            }
        }
        return granted == true
    }

    override suspend fun connect(target: TransportTarget) {
        val usbTarget = target as? TransportTarget.Usb
            ?: throw IllegalArgumentException("UsbCdcTransport requires TransportTarget.Usb")

        _state.value = TransportState.Connecting(usbTarget)

        withContext(Dispatchers.IO) {
            try {
                val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
                val driver = createProber().findAllDrivers(usbManager)
                    .firstOrNull { it.device.deviceName == usbTarget.deviceName }
                    ?: throw IllegalStateException("Nie znaleziono urządzenia USB: ${usbTarget.deviceName}")

                if (!usbManager.hasPermission(driver.device)) {
                    val granted = requestUsbPermission(usbManager, driver.device)
                    if (!granted) {
                        throw SecurityException("Brak zgody USB dla ${usbTarget.deviceName}")
                    }
                }

                val connection = usbManager.openDevice(driver.device)
                    ?: throw IllegalStateException("Nie udało się otworzyć urządzenia USB")

                val serialPort = driver.ports.firstOrNull()
                    ?: throw IllegalStateException("Brak portu CDC-ACM w urządzeniu")

                serialPort.open(connection)
                serialPort.setParameters(BAUD_RATE, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
                runCatching { serialPort.dtr = true }
                runCatching { serialPort.rts = true }

                // Match desktop afterDtr() 200 ms settle before announcing link up
                delay(DTR_SETTLE_MS)
                runCatching { serialPort.purgeHwBuffers(true, true) }

                port = serialPort
                ioManager = SerialInputOutputManager(serialPort, this@UsbCdcTransport).also {
                    it.start()
                }
                _state.value = TransportState.Connected(usbTarget)
            } catch (e: Exception) {
                closeInternal()
                _state.value = TransportState.Failed(e.message ?: "Błąd połączenia USB")
            }
        }
    }

    override suspend fun write(bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        val p = port ?: return@withContext false
        try {
            p.write(bytes, WRITE_TIMEOUT_MS)
            true
        } catch (e: Exception) {
            _state.value = TransportState.Failed(e.message ?: "Błąd zapisu USB")
            false
        }
    }

    override suspend fun disconnect() {
        withContext(Dispatchers.IO) {
            closeInternal()
            _state.value = TransportState.Disconnected
        }
    }

    private fun closeInternal() {
        ioManager?.listener = null
        ioManager?.stop()
        ioManager = null
        try {
            port?.close()
        } catch (_: Exception) {
        }
        port = null
    }

    override fun onNewData(data: ByteArray) {
        _incoming.tryEmit(data)
    }

    override fun onRunError(e: Exception) {
        closeInternal()
        _state.value = TransportState.Failed(e.message ?: "Błąd odczytu USB")
    }
}
