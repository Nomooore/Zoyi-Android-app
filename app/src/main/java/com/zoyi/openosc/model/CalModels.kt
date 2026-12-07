package com.zoyi.openosc.model

enum class CalKind(val scpi: String, val label: String) {
    ZERO_HARD("ZERO", "Zero sprzętowe (PWM)"),
    ZERO_SOFT("ZERO", "Zero programowe (Soft)"),
    GAIN("GAIN", "Kalibracja wzmocnienia (Gain)"),
    INTERLEAVE("INT", "Kalibracja przeplotu (Interleave)")
}

data class CalWizardState(
    val active: Boolean = false,
    val kind: CalKind = CalKind.ZERO_HARD,
    val meterState: String = "IDLE",     // IDLE, RUN, WAIT, RETRY, REVIEW
    val result: String = "",             // COMPLETE, MEASURED, SHADOWED, INPUT, NOTQUIET, CLIPPED
    val progressPct: Int = 0,
    val detailText: String = "",
    val gainChannel: Int = 1,
    val gainVdivIndex: Int = 6,          // 1.0 V/div default
    val gainProbe: Double = 1.0,
    val gainRefVolts: Double = 3.3,
    val errorText: String? = null
) {
    companion object {
        val GAIN_MV_RANGES = listOf(10, 20, 50, 100, 200, 500, 1000, 2000, 5000, 10000)
    }
}

data class MeterScreenshotState(
    val loading: Boolean = false,
    val pngBytes: ByteArray? = null,
    val error: String? = null
)
