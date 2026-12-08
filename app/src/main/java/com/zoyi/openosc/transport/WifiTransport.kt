package com.zoyi.openosc.transport

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

/**
 * Wi-Fi transport supporting:
 * - WebSocket: ws://<host>:5026/scpi (recommended for OpenOSC ESP32-C3 STA mode)
 * - Raw TCP: tcp://<host>:5025
 *
 * Automatically binds sockets to the active TRANSPORT_WIFI network when available,
 * ensuring AP mode (192.168.4.1 without internet) works even when mobile data (5G/LTE) is on.
 */
class WifiTransport(
    private val context: Context? = null
) : ScpiTransport {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<TransportState>(TransportState.Disconnected)
    override val state: StateFlow<TransportState> = _state.asStateFlow()

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    override val incomingBytes: Flow<ByteArray> = _incoming.asSharedFlow()

    override val isWireless: Boolean = true

    private var wsClient: OkHttpClient? = null
    private var webSocket: WebSocket? = null
    private var tcpSocket: Socket? = null
    private var tcpOut: OutputStream? = null
    private var tcpReadJob: Job? = null

    private fun resolveWifiSocketFactory(): SocketFactory {
        val ctx = context ?: return SocketFactory.getDefault()
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return SocketFactory.getDefault()
        @Suppress("DEPRECATION")
        for (net in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(net) ?: continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                return net.socketFactory
            }
        }
        return SocketFactory.getDefault()
    }

    override suspend fun connect(target: TransportTarget) {
        disconnect()
        _state.value = TransportState.Connecting(target)

        when (target) {
            is TransportTarget.WebSocket -> connectWebSocket(target)
            is TransportTarget.Tcp -> connectTcp(target)
            else -> _state.value = TransportState.Failed("Unsupported target for WifiTransport")
        }
    }

    private fun connectWebSocket(target: TransportTarget.WebSocket) {
        val factory = resolveWifiSocketFactory()
        val client = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .pingInterval(5, TimeUnit.SECONDS)
            .socketFactory(factory)
            .build()
        wsClient = client

        val request = Request.Builder().url(target.url).build()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _state.value = TransportState.Connected(target)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                _incoming.tryEmit(text.toByteArray(Charsets.UTF_8))
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                _incoming.tryEmit(bytes.toByteArray())
            }

            override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                ws.close(1000, null)
                if (this@WifiTransport.webSocket === ws) {
                    this@WifiTransport.webSocket = null
                }
                _state.value = TransportState.Disconnected
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (this@WifiTransport.webSocket === ws) {
                    this@WifiTransport.webSocket = null
                }
                _state.value = TransportState.Failed(t.message ?: "WebSocket failure")
            }
        })
    }

    private suspend fun connectTcp(target: TransportTarget.Tcp) = withContext(Dispatchers.IO) {
        try {
            val factory = resolveWifiSocketFactory()
            val sock = factory.createSocket()
            sock.tcpNoDelay = true
            sock.connect(InetSocketAddress(target.host, target.port), 5000)
            tcpSocket = sock
            tcpOut = sock.getOutputStream()
            _state.value = TransportState.Connected(target)

            val input: InputStream = sock.getInputStream()
            tcpReadJob = scope.launch {
                val buf = ByteArray(4096)
                try {
                    while (isActive) {
                        val read = input.read(buf)
                        if (read < 0) {
                            _state.value = TransportState.Disconnected
                            break
                        }
                        if (read > 0) {
                            _incoming.tryEmit(buf.copyOf(read))
                        }
                    }
                } catch (e: Exception) {
                    if (_state.value !is TransportState.Disconnected) {
                        _state.value = TransportState.Failed(e.message ?: "TCP read error")
                    }
                }
            }
        } catch (e: Exception) {
            _state.value = TransportState.Failed(e.message ?: "TCP connect failed")
        }
    }

    override suspend fun write(bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        webSocket?.let { ws ->
            return@withContext ws.send(bytes.toByteString())
        }
        tcpOut?.let { out ->
            return@withContext try {
                out.write(bytes)
                out.flush()
                true
            } catch (e: Exception) {
                _state.value = TransportState.Failed(e.message ?: "TCP write error")
                false
            }
        }
        false
    }

    override suspend fun disconnect() {
        webSocket?.close(1000, "Disconnect")
        webSocket = null
        wsClient?.let { client ->
            runCatching { client.dispatcher.executorService.shutdown() }
            runCatching { client.connectionPool.evictAll() }
        }
        wsClient = null
        tcpReadJob?.cancel()
        tcpReadJob = null
        withContext(Dispatchers.IO) {
            try {
                tcpSocket?.close()
            } catch (_: Exception) {
            }
        }
        tcpSocket = null
        tcpOut = null
        _state.value = TransportState.Disconnected
    }
}
