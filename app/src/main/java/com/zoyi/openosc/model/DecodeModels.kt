package com.zoyi.openosc.model

/**
 * OpenOSC Protocol Decoder models & CSV parser.
 * Matches `OpenOSC-main/src/scpi/decode.cpp`, `decode_settings.cpp`, and `decode/csv_export.cpp`.
 */
enum class DecodeProtocol(val scpiName: String, val label: String) {
    OFF("OFF", "OFF"),
    UART("UART", "UART"),
    RS232("RS232", "RS-232"),
    RS485("RS485", "RS-485"),
    I2C("I2C", "I2C"),
    SPI("SPI", "SPI"),
    LIN("LIN", "LIN"),
    CAN("CAN", "CAN"),
    MODBUS("MODBUS", "Modbus"),
    ONEWIRE("ONEWIRE", "1-Wire"),
    DMX512("DMX512", "DMX512"),
    WS2812("WS2812", "WS2812"),
    IR("IR", "IR"),
    MDIO("MDIO", "MDIO")
}

data class DecodeEvent(
    val index: Int,
    val time: String,
    val type: String,
    val dataHex: String,
    val ascii: String = "",
    val info: String = ""
)

data class DecodeState(
    val enabled: Boolean = false,
    val protocol: DecodeProtocol = DecodeProtocol.UART,
    val baudRate: Int = 115200,
    val sourceCh: Int = 0, // 0 = CHAN1, 1 = CHAN2
    val thresholdMv: Int = 1500,
    val eventsCount: Int = 0,
    val lastRevision: Long = -1L,
    val status: String = "IDLE",
    val events: List<DecodeEvent> = emptyList()
)

object DecodeCsvParser {
    /**
     * Parses `DEC:DATA?` CSV payload from OpenOSC.
     * Skips comment/header lines (`#` or column header) and extracts time, type, data, and ASCII.
     */
    fun parseCsv(raw: ByteArray): List<DecodeEvent> {
        if (raw.isEmpty()) return emptyList()
        val text = String(raw, Charsets.UTF_8)
        val lines = text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()

        if (lines.isEmpty()) return emptyList()

        val events = mutableListOf<DecodeEvent>()
        var idx = 1
        for ((lineNo, line) in lines.withIndex()) {
            // Skip CSV header row if it starts with non-numeric/header keywords
            if (lineNo == 0 && (line.startsWith("Time", ignoreCase = true) ||
                    line.startsWith("Index", ignoreCase = true) ||
                    line.startsWith("Start", ignoreCase = true))) {
                continue
            }
            val cols = line.split(',')
            if (cols.size < 2) continue

            val time = cols.getOrNull(0)?.trim().orEmpty()
            val type = cols.getOrNull(1)?.trim().orEmpty()
            val data = cols.getOrNull(2)?.trim().orEmpty()
            val info = if (cols.size > 3) cols.drop(3).joinToString(" ").trim() else ""

            val ascii = tryDecodeHexAscii(data)
            events += DecodeEvent(
                index = idx++,
                time = time,
                type = type,
                dataHex = data,
                ascii = ascii,
                info = info
            )
            if (events.size >= 500) break
        }
        return events
    }

    private fun tryDecodeHexAscii(hexStr: String): String {
        val clean = hexStr.removePrefix("0x").removePrefix("0X").trim()
        val byteVal = clean.toIntOrNull(16) ?: return ""
        return if (byteVal in 0x20..0x7E) "'${byteVal.toChar()}'" else ""
    }

    fun parseTimeSeconds(timeStr: String): Double? {
        val s = timeStr.trim().replace(',', '.')
        if (s.isEmpty()) return null
        return when {
            s.endsWith("ns", ignoreCase = true) -> s.dropLast(2).trim().toDoubleOrNull()?.times(1e-9)
            s.endsWith("us", ignoreCase = true) || s.endsWith("µs", ignoreCase = true) ->
                s.dropLast(2).trim().toDoubleOrNull()?.times(1e-6)
            s.endsWith("ms", ignoreCase = true) -> s.dropLast(2).trim().toDoubleOrNull()?.times(1e-3)
            s.endsWith("s", ignoreCase = true) -> s.dropLast(1).trim().toDoubleOrNull()
            else -> s.toDoubleOrNull()
        }
    }
}
