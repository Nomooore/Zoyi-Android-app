package com.zoyi.openosc.scpi

import com.zoyi.openosc.model.DeviceCaps
import com.zoyi.openosc.model.DeviceState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Skeleton for FramePump (port of core/framepump.h & core/framepump.cpp).
 *
 * Responsibilities:
 * 1. Probe capabilities via `SYST:CAP?` on connect -> populate DeviceCaps.
 * 2. Poll `SYST:MODE?` and switch between Scope / DMM / Gen views.
 * 3. In Scope mode:
 *    - Fetch `WAV:FRAM?` (USB) or `WAV:VIEW?` (Wi-Fi/BLE, <=400 pts)
 *    - Fetch `WAV:ENV?` (overview strip) and `WAV:MEAS?` (bottom measurements)
 *    - Round-robin poll DeviceState (channel, trigger, telemetry) between frames.
 */
class FramePump(
    private val client: ScpiClient
) {
    private val _caps = MutableStateFlow(DeviceCaps())
    val caps: StateFlow<DeviceCaps> = _caps.asStateFlow()

    private val _deviceState = MutableStateFlow(DeviceState())
    val deviceState: StateFlow<DeviceState> = _deviceState.asStateFlow()

    suspend fun probeCapabilities() {
        val answer = runCatching { client.queryText("SYST:CAP?") }.getOrDefault("")
        _caps.value = DeviceCaps.parse(answer)
    }
}
