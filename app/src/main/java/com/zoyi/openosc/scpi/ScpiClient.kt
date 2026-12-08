package com.zoyi.openosc.scpi

import com.zoyi.openosc.transport.ScpiTransport
import com.zoyi.openosc.transport.TransportState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream

/**
 * Kotlin/Coroutines port of core/scpiclient.h & core/scpiclient.cpp.
 *
 * Implements:
 * - Two-lane command scheduling (UI lane always runs ahead of Pump lane)
 * - Coalescing by key (rapid slider/gesture updates collapse to newest value)
 * - Text line replies (`\n`) and IEEE-488.2 definite-length binary blocks (`#<d><len><bytes>\n`)
 * - Traffic log stream ("-> cmd", "<- reply", "! error")
 *
 * TODO: Port full pipelining (depth=8 for pump lane), automatic `SYST:ERR?` follow-up,
 * and `*ESE` resync recovery from `zoyi_gui-main/core/scpiclient.cpp`.
 */
class ScpiClient(
    private val transport: ScpiTransport
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _traffic = MutableSharedFlow<String>(extraBufferCapacity = 128)
    val traffic: Flow<String> = _traffic.asSharedFlow()

    data class Task(
        val cmd: String,
        val wantsReply: Boolean,
        val isRaw: Boolean = false,
        val quiet: Boolean = false,
        val coalesceKey: String? = null,
        val ahead: Boolean = false,
        val rawBytes: ByteArray? = null,
        val result: CompletableDeferred<ScpiReply> = CompletableDeferred()
    )

    sealed class ScpiReply {
        data object Ok : ScpiReply()
        data class Text(val value: String) : ScpiReply()
        data class Raw(val bytes: ByteArray) : ScpiReply()
    }

    private val queueMutex = Mutex()
    private val uiQueue = ArrayDeque<Task>()
    private val pumpQueue = ArrayDeque<Task>()

    private var rxBuffer = ByteArrayOutputStream()
    private var activeTask: Task? = null
    private var rxJob: Job? = null
    private var pumpRunning = false

    fun start() {
        if (rxJob != null) return
        rxJob = scope.launch {
            transport.incomingBytes.collect { chunk ->
                onBytesReceived(chunk)
            }
        }
    }

    fun stop() {
        rxJob?.cancel()
        rxJob = null
        rxBuffer.reset()
        activeTask?.result?.cancel()
        activeTask = null
    }

    suspend fun command(cmd: String, quiet: Boolean = false, coalesceKey: String? = null) {
        submit(cmd, wantsReply = false, isRaw = false, quiet = quiet, coalesceKey = coalesceKey, ahead = true)
    }

    /**
     * Sends a SCPI command followed by an IEEE-488.2 definite-length binary block:
     * `<prefix>#<d><len><payload>\n` without corrupting binary bytes via UTF-8 encoding.
     */
    suspend fun sendBinaryBlockCommand(prefix: String, payload: ByteArray, quiet: Boolean = true) {
        val lenStr = payload.size.toString()
        val header = "$prefix#${lenStr.length}$lenStr".toByteArray(Charsets.US_ASCII)
        val wire = ByteArray(header.size + payload.size + 1)
        System.arraycopy(header, 0, wire, 0, header.size)
        System.arraycopy(payload, 0, wire, header.size, payload.size)
        wire[wire.lastIndex] = '\n'.code.toByte()

        val task = Task(
            cmd = "$prefix#<${payload.size}B>",
            wantsReply = false,
            isRaw = false,
            quiet = quiet,
            ahead = true,
            rawBytes = wire
        )
        queueMutex.withLock {
            uiQueue.addLast(task)
        }
        drainNext()
        task.result.await()
    }

    suspend fun queryText(cmd: String, timeoutMs: Long = 2000L, quiet: Boolean = false, ahead: Boolean = true): String {
        val reply = submitWithTimeout(cmd, wantsReply = true, isRaw = false, quiet = quiet, timeoutMs = timeoutMs, ahead = ahead)
        return (reply as ScpiReply.Text).value
    }

    suspend fun queryRaw(cmd: String, timeoutMs: Long = 5000L, quiet: Boolean = true, ahead: Boolean = false): ByteArray {
        val reply = submitWithTimeout(cmd, wantsReply = true, isRaw = true, quiet = quiet, timeoutMs = timeoutMs, ahead = ahead)
        return (reply as ScpiReply.Raw).bytes
    }

    private suspend fun submitWithTimeout(
        cmd: String,
        wantsReply: Boolean,
        isRaw: Boolean,
        quiet: Boolean,
        timeoutMs: Long,
        ahead: Boolean
    ): ScpiReply {
        val task = Task(cmd, wantsReply, isRaw, quiet, coalesceKey = null, ahead = ahead)
        queueMutex.withLock {
            val targetQ = if (ahead) uiQueue else pumpQueue
            targetQ.addLast(task)
        }
        drainNext()
        return try {
            withTimeout(timeoutMs) {
                task.result.await()
            }
        } catch (e: Throwable) {
            queueMutex.withLock {
                uiQueue.remove(task)
                pumpQueue.remove(task)
                if (activeTask === task) {
                    activeTask = null
                    pumpRunning = false
                    rxBuffer.reset()
                    if (!task.quiet) _traffic.tryEmit("! timeout: ${task.cmd}")
                }
            }
            task.result.cancel()
            drainNext()
            throw e
        }
    }

    suspend fun submit(
        cmd: String,
        wantsReply: Boolean,
        isRaw: Boolean,
        quiet: Boolean,
        coalesceKey: String? = null,
        ahead: Boolean = false
    ): ScpiReply {
        val task = Task(cmd, wantsReply, isRaw, quiet, coalesceKey, ahead)
        queueMutex.withLock {
            val targetQ = if (ahead) uiQueue else pumpQueue
            if (coalesceKey != null) {
                targetQ.removeAll { it.coalesceKey == coalesceKey }
            }
            targetQ.addLast(task)
        }
        drainNext()
        return task.result.await()
    }

    private fun drainNext() {
        scope.launch {
            val next: Task? = queueMutex.withLock {
                if (activeTask != null || pumpRunning) return@withLock null
                if (transport.state.value !is TransportState.Connected) return@withLock null
                val picked = uiQueue.removeFirstOrNull() ?: pumpQueue.removeFirstOrNull()
                if (picked != null) {
                    activeTask = picked
                    pumpRunning = true
                }
                picked
            }

            if (next != null) {
                if (!next.quiet) _traffic.tryEmit("-> ${next.cmd}")
                val wire = next.rawBytes ?: (next.cmd + "\n").toByteArray(Charsets.UTF_8)
                val ok = transport.write(wire)
                if (!ok) {
                    finishActive(Result.failure(IllegalStateException("Write failed for ${next.cmd}")))
                    return@launch
                }
                if (!next.wantsReply) {
                    finishActive(Result.success(ScpiReply.Ok))
                }
            }
        }
    }

    private suspend fun onBytesReceived(chunk: ByteArray) {
        queueMutex.withLock {
            rxBuffer.write(chunk)
            val task = activeTask ?: return
            val bytes = rxBuffer.toByteArray()

            if (task.isRaw) {
                val parsed = tryParseDefiniteBlock(bytes) ?: return
                val (payload, consumed) = parsed
                val remaining = bytes.copyOfRange(consumed, bytes.size)
                rxBuffer.reset()
                rxBuffer.write(remaining)
                if (!task.quiet) _traffic.tryEmit("<- [${payload.size} bytes]")
                activeTask = null
                pumpRunning = false
                task.result.complete(ScpiReply.Raw(payload))
            } else {
                val nlIndex = bytes.indexOf('\n'.code.toByte())
                if (nlIndex < 0) return
                val line = String(bytes, 0, nlIndex, Charsets.UTF_8).trimEnd('\r')
                val remaining = bytes.copyOfRange(nlIndex + 1, bytes.size)
                rxBuffer.reset()
                rxBuffer.write(remaining)
                if (!task.quiet) _traffic.tryEmit("<- $line")
                activeTask = null
                pumpRunning = false
                task.result.complete(ScpiReply.Text(line))
            }
        }
        drainNext()
    }

    private fun finishActive(result: Result<ScpiReply>) {
        scope.launch {
            queueMutex.withLock {
                val t = activeTask
                activeTask = null
                pumpRunning = false
                t?.let {
                    result.fold(
                        onSuccess = { r -> it.result.complete(r) },
                        onFailure = { e -> it.result.completeExceptionally(e) }
                    )
                }
            }
            drainNext()
        }
    }

    /**
     * Parses IEEE-488.2 definite-length block: `#<d><length digits><payload><LF>`.
     * Returns Pair(payload, totalBytesConsumed) or null if incomplete.
     */
    private fun tryParseDefiniteBlock(data: ByteArray): Pair<ByteArray, Int>? {
        var searchFrom = 0
        while (searchFrom < data.size) {
            var hashIdx = -1
            for (i in searchFrom until data.size) {
                if (data[i] == '#'.code.toByte()) {
                    hashIdx = i
                    break
                }
            }
            if (hashIdx < 0 || hashIdx + 2 >= data.size) return null

            val dChar = data[hashIdx + 1].toInt().toChar()
            if (dChar !in '1'..'9') {
                searchFrom = hashIdx + 1
                continue
            }
            val digits = dChar - '0'
            val headerEnd = hashIdx + 2 + digits
            if (headerEnd > data.size) return null

            val lenStr = String(data, hashIdx + 2, digits, Charsets.US_ASCII)
            val payloadLen = if (lenStr.all { it.isDigit() }) lenStr.toIntOrNull() else null
            if (payloadLen == null || payloadLen <= 0 || payloadLen > 4_000_000) {
                searchFrom = hashIdx + 1
                continue
            }
            val totalEnd = headerEnd + payloadLen
            if (totalEnd > data.size) return null
            val consumed = if (totalEnd < data.size && data[totalEnd] == '\n'.code.toByte()) totalEnd + 1 else totalEnd
            return data.copyOfRange(headerEnd, totalEnd) to consumed
        }
        return null
    }
}
