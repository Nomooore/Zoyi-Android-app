package com.zoyi.openosc.transport

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

sealed class TransportTarget {
    abstract val label: String
    abstract val isWireless: Boolean

    data class Usb(
        val deviceName: String,
        val vendorId: Int,
        val productId: Int
    ) : TransportTarget() {
        override val label: String = "USB ($deviceName)"
        override val isWireless: Boolean = false
    }

    data class WebSocket(
        val host: String,
        val port: Int = 5026,
        val path: String = "/scpi"
    ) : TransportTarget() {
        val url: String = "ws://$host:$port$path"
        override val label: String = url
        override val isWireless: Boolean = true
    }

    data class Tcp(
        val host: String,
        val port: Int = 5025
    ) : TransportTarget() {
        override val label: String = "tcp://$host:$port"
        override val isWireless: Boolean = true
    }

    data class Ble(
        val address: String,
        val name: String?
    ) : TransportTarget() {
        override val label: String = name?.let { "BLE $it ($address)" } ?: "BLE $address"
        override val isWireless: Boolean = true
    }
}

sealed class TransportState {
    data object Disconnected : TransportState()
    data class Connecting(val target: TransportTarget) : TransportState()
    data class Connected(val target: TransportTarget) : TransportState()
    data class Failed(val reason: String) : TransportState()
}

/**
 * Unified byte-stream transport abstraction for USB CDC-ACM, Wi-Fi (WebSocket / Raw TCP),
 * and Bluetooth LE GATT.
 */
interface ScpiTransport {
    val state: StateFlow<TransportState>
    val incomingBytes: Flow<ByteArray>
    val isWireless: Boolean

    suspend fun connect(target: TransportTarget)
    suspend fun write(bytes: ByteArray): Boolean
    suspend fun disconnect()
}
