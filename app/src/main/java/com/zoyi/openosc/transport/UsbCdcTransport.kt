package com.zoyi.openosc.transport

import android.content.Context
import android.hardware.usb.UsbManager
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
import kotlinx.coroutines.withContext

/**
 * USB CDC-ACM transport using Android USB Host API + usb-serial-for-android.
 * ZOYI ZT703S / ZT706S uses STMicroelectronics CDC VID=0x0483, PID=0x572A.
 * Matches desktop ScpiClient serial framing: 115200 8N1, DTR=true, 200 ms settle.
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

        fun createProber(): UsbSerialProber {
            val table = ProbeTable()
            table.addProduct(ZOYI_VID, ZOYI_PID, CdcAcmSerialDriver::class.java)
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

    override suspend fun connect(target: TransportTarget) {
        val usbTarget = target as? TransportTarget.Usb
            ?: throw IllegalArgumentException("UsbCdcTransport requires TransportTarget.Usb")

        _state.value = TransportState.Connecting(usbTarget)

        withContext(Dispatchers.IO) {
            try {
                val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
                val driver = createProber().findAllDrivers(usbManager)
                    .firstOrNull { it.device.deviceName == usbTarget.deviceName }
                    ?: throw IllegalStateException("USB device not found: ${usbTarget.deviceName}")

                if (!usbManager.hasPermission(driver.device)) {
                    // Caller / UI must request UsbManager.requestPermission(...) first.
                    throw SecurityException("Missing USB permission for ${usbTarget.deviceName}")
                }

                val connection = usbManager.openDevice(driver.device)
                    ?: throw IllegalStateException("Failed to open USB device")

                val serialPort = driver.ports.firstOrNull()
                    ?: throw IllegalStateException("No CDC-ACM port on device")

                serialPort.open(connection)
                serialPort.setParameters(BAUD_RATE, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
                serialPort.dtr = true
                serialPort.rts = true

                // Match desktop afterDtr() 200 ms settle before announcing link up
                delay(DTR_SETTLE_MS)
                serialPort.purgeHwBuffers(true, true)

                port = serialPort
                ioManager = SerialInputOutputManager(serialPort, this@UsbCdcTransport).also {
                    it.start()
                }
                _state.value = TransportState.Connected(usbTarget)
            } catch (e: Exception) {
                closeInternal()
                _state.value = TransportState.Failed(e.message ?: "USB connect failed")
            }
        }
    }

    override suspend fun write(bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        val p = port ?: return@withContext false
        try {
            p.write(bytes, WRITE_TIMEOUT_MS)
            true
        } catch (e: Exception) {
            _state.value = TransportState.Failed(e.message ?: "USB write error")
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
        _state.value = TransportState.Failed(e.message ?: "USB I/O error")
    }
}
