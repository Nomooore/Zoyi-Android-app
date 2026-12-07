package com.zoyi.openosc.model

/**
 * Port of core/devicestate.h from zoyi_gui-main.
 * Represents the live configuration, trigger, telemetry, and capabilities
 * of a ZOYI ZT703S / ZT706S meter running OpenOSC firmware.
 */
data class ChannelState(
    val disp: Boolean = false,
    val scal: Double = 0.0,     // V/div (probe factor included)
    val offs: Double = 0.0,     // V (CHAN:OFFS, +-4 div in 1/20 div steps)
    val ac: Boolean = false,    // coupling AC (else DC; firmware has no GND)
    val prob: Double = 1.0,     // probe factor
    val knownMask: Int = 0
)

enum class TriggerSweep(val code: Int, val scpiName: String) {
    AUTO(0, "AUTO"),
    NORM(1, "NORM"),
    SING(2, "SING")
}

enum class TriggerMode(val code: Int, val scpiName: String) {
    EDGE(0, "EDGE"),
    PULS(1, "PULS"),
    RUNT(2, "RUNT"),
    SLOP(3, "SLOP"),
    VID(4, "VID")
}

data class TriggerState(
    val source: Int = 1,        // 1 = CHAN1, 2 = CHAN2
    val rising: Boolean = true, // POS vs NEG
    val level: Double = 0.0,    // V (NaN when uncalibrated)
    val sweep: TriggerSweep = TriggerSweep.AUTO,
    val nrej: Boolean = false,
    val mode: TriggerMode = TriggerMode.EDGE,
    val knownMask: Int = 0
)

data class Telemetry(
    val srat: Double = 0.0,     // ACQ:SRAT?, Hz
    val mdep: Int = 0,          // ACQ:MDEP?, points
    val coreHz: Double = 0.0,   // SYST:PERF? field 2; USB data needs 200 MHz
    val roll: Boolean = true,   // ACQ:ROLL?
    val fcnt: Double = 0.0,     // MEAS:FCNT? Hz
    val fqual: Int = -1,        // MEAS:FCNT:QUAL? index
    val swap: Boolean = false,  // DISP:SWAP?
    val knownMask: Int = 0
)

data class DeviceState(
    val ch1: ChannelState = ChannelState(),
    val ch2: ChannelState = ChannelState(),
    val trig: TriggerState = TriggerState(),
    val tele: Telemetry = Telemetry()
)

data class DeviceCaps(
    val poin: Boolean = false,
    val stall: Boolean = false,
    val boot: Boolean = false,
    val cap: Boolean = false,
    val model: String = "",
    val fw: String = "",
    val data: List<String> = emptyList(),
    val cal: List<String> = emptyList(),
    val spec: Boolean = false,
    val bode: Boolean = false,
    val bodeCtl: Boolean = false,
    val peak: Boolean = false,
    val frame: Boolean = false,
    val view: Boolean = false,
    val env: Boolean = false,
    val meas: Boolean = false,
    val done: Boolean = false
) {
    companion object {
        /** Parses SYST:CAP? response: "MODEL=ZT703S,FW=0.22.10,DATA=WAVE;ENV;MEAS,CAL=ZERO;GAIN" */
        fun parse(answer: String): DeviceCaps {
            val trimmed = answer.trim()
            if (!trimmed.contains('=')) return DeviceCaps(done = true)

            var model = ""
            var fw = ""
            var data = emptyList<String>()
            var cal = emptyList<String>()

            for (field in trimmed.split(',')) {
                val eq = field.indexOf('=')
                if (eq <= 0) continue
                val key = field.substring(0, eq)
                val value = field.substring(eq + 1)
                when (key) {
                    "MODEL" -> model = value
                    "FW" -> fw = value
                    "DATA" -> data = value.split(';').filter { it.isNotEmpty() }
                    "CAL" -> cal = value.split(';').filter { it.isNotEmpty() }
                }
            }

            val hasWave = "WAVE" in data
            return DeviceCaps(
                cap = true,
                model = model,
                fw = fw,
                data = data,
                cal = cal,
                spec = "SPEC" in data,
                bode = "BODE" in data,
                bodeCtl = "BODECTL" in data,
                view = "VIEW" in data,
                frame = hasWave,
                poin = hasWave,
                peak = hasWave,
                env = "ENV" in data,
                meas = "MEAS" in data,
                done = true
            )
        }
    }
}

enum class MeterMode(val scpiName: String) {
    SCOPE("SCOP"),
    DMM("DMM"),
    GENERATOR("GEN")
}
