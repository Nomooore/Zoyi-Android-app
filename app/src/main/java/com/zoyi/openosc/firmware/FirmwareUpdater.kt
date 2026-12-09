package com.zoyi.openosc.firmware

import com.zoyi.openosc.scpi.ScpiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32

data class FirmwareRelease(
    val version: String,
    val tagName: String,
    val notes: String,
    val assetName: String?,
    val downloadUrl: String?
)

sealed class FirmwareCheckState {
    data object Idle : FirmwareCheckState()
    data object Checking : FirmwareCheckState()
    data class UpdateAvailable(val currentFw: String, val release: FirmwareRelease) : FirmwareCheckState()
    data class UpToDate(val currentFw: String, val latestFw: String) : FirmwareCheckState()
    data class Error(val reason: String) : FirmwareCheckState()
}

sealed class FirmwareUploadState {
    data object Idle : FirmwareUploadState()
    data object Downloading : FirmwareUploadState()
    data class Uploading(val progress: Float, val sentBytes: Int, val totalBytes: Int) : FirmwareUploadState()
    data class Success(val message: String) : FirmwareUploadState()
    data class Failed(val reason: String) : FirmwareUploadState()
}

/**
 * Checks `bve/OpenOSC` GitHub Releases for newer firmware and uploads firmware images
 * over USB OTG using OpenOSC's `MMEM:UPL:DATA` / `MMEM:UPL:END?` SCPI commands.
 */
object FirmwareUpdater {

    private const val LATEST_RELEASE_API = "https://api.github.com/repos/bve/OpenOSC/releases/latest"
    private const val RELEASES_LIST_API = "https://api.github.com/repos/bve/OpenOSC/releases?per_page=1"
    private const val CHUNK_SIZE = 512 // OpenOSC StageBytes limit in src/scpi/upload.cpp

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun checkLatestRelease(model: String): Result<FirmwareRelease> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(LATEST_RELEASE_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ZoyiOpenOscAndroid")
                .build()

            val json: JSONObject = httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string() ?: error("Empty response")
                    JSONObject(body)
                } else if (resp.code == 404) {
                    val listReq = Request.Builder()
                        .url(RELEASES_LIST_API)
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "ZoyiOpenOscAndroid")
                        .build()
                    httpClient.newCall(listReq).execute().use { listResp ->
                        if (!listResp.isSuccessful) error("HTTP ${listResp.code}")
                        val arrBody = listResp.body?.string() ?: error("Empty response")
                        val arr = org.json.JSONArray(arrBody)
                        if (arr.length() == 0) error("Brak wydań OpenOSC")
                        arr.getJSONObject(0)
                    }
                } else {
                    error("HTTP ${resp.code}")
                }
            }
            val tag = json.optString("tag_name", "").trim()
            val cleanVer = tag.removePrefix("v").removePrefix("V")
            val notes = json.optString("body", "").take(600)
            val assets = json.optJSONArray("assets")

                var bestName: String? = null
                var bestUrl: String? = null
                val modelKey = model.trim().lowercase()

                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        val name = a.optString("name", "")
                        val url = a.optString("browser_download_url", "")
                        val lower = name.lowercase()
                        val isFw = lower.endsWith(".osc") || lower.endsWith(".bin") ||
                            lower.endsWith(".fw") || lower.endsWith(".uf2")
                        if (isFw) {
                            if (modelKey.isNotEmpty() && lower.contains(modelKey) && lower.endsWith(".osc")) {
                                bestName = name
                                bestUrl = url
                                break
                            }
                            if (modelKey.isNotEmpty() && lower.contains(modelKey) && bestUrl == null) {
                                bestName = name
                                bestUrl = url
                            } else if (bestUrl == null) {
                                bestName = name
                                bestUrl = url
                            }
                        }
                    }
                }

            FirmwareRelease(
                version = cleanVer,
                tagName = tag,
                notes = notes,
                assetName = bestName,
                downloadUrl = bestUrl
            )
        }
    }

    fun isNewerVersion(currentFw: String, latestFw: String): Boolean {
        val cur = currentFw.removePrefix("v").removePrefix("V").split('.', '-', '_')
            .mapNotNull { it.toIntOrNull() }
        val lat = latestFw.removePrefix("v").removePrefix("V").split('.', '-', '_')
            .mapNotNull { it.toIntOrNull() }
        if (cur.isEmpty() || lat.isEmpty()) return false
        val len = maxOf(cur.size, lat.size)
        for (i in 0 until len) {
            val c = cur.getOrElse(i) { 0 }
            val l = lat.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }

    suspend fun downloadAsset(url: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "ZoyiOpenOscAndroid")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                resp.body?.bytes() ?: error("Empty asset")
            }
        }
    }

    private fun sanitizeUploadName(fileName: String): String {
        val base = fileName.substringAfterLast('/').substringAfterLast('\\').trim()
        val dot = base.lastIndexOf('.')
        val ext = if (dot >= 0) base.substring(dot).uppercase() else ".OSC"
        val validExt = if (ext == ".OSC" || ext == ".BIN") ext else ".OSC"
        val stemRaw = if (dot >= 0) base.substring(0, dot) else base
        val cleanStem = stemRaw.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "openosc_fw" }
        // OpenOSC UploadNameBytes = 48 (47 chars + NUL)
        val maxStem = (47 - validExt.length).coerceAtLeast(1)
        return cleanStem.take(maxStem) + validExt
    }

    /**
     * Uploads firmware in 512-byte chunks via `MMEM:UPL:DATA "<name>",<offset>,#...`,
     * paces writes with `*OPC?` to avoid FatFs `-200` stage contention,
     * verifies size + CRC32 via `MMEM:UPL:END?`, and starts `SYST:REC:INST` if supported.
     * NOTE: OpenOSC refuses MMEM:UPL over Wi-Fi/BLE (-203); must be called over USB OTG.
     */
    suspend fun uploadFirmwareOverUsb(
        client: ScpiClient,
        fileName: String,
        data: ByteArray,
        onProgress: (Float, Int, Int) -> Unit
    ): Result<String> = runCatching {
        require(data.isNotEmpty()) { "Plik firmware jest pusty" }
        val safeName = sanitizeUploadName(fileName)

        // Drain any stale SCPI errors before starting
        runCatching { client.queryText("SYST:ERR?", timeoutMs = 1000L, quiet = true) }

        // OpenOSC SCPI_DESKTOP.md: probe SYST:REC:INST? before sending the first block.
        // Firmware older than 0.22.21 does not implement MMEM:UPL and replies NAN.
        val recCaps = runCatching { client.queryText("SYST:REC:INST?", timeoutMs = 2000L, quiet = false).trim() }.getOrDefault("")
        if (recCaps.isBlank() || recCaps.equals("NAN", ignoreCase = true) || !recCaps.contains(',')) {
            error(
                "Zainstalowany firmware miernika nie obsługuje jeszcze wgrywania przez SCPI USB (wymagane OpenOSC ≥ 0.22.21). " +
                    "Zaktualizuj miernik jednorazowo przez Recovery (przytrzymaj F2 przy włączaniu i skopiuj plik .OSC do /openosc/UPDATE/) — kolejne wersje wgrasz już stąd 1 kliknięciem."
            )
        }

        var offset = 0
        var chunkIdx = 0
        while (offset < data.size) {
            val end = (offset + CHUNK_SIZE).coerceAtMost(data.size)
            val chunk = data.copyOfRange(offset, end)
            client.sendBinaryBlockCommand(
                prefix = "MMEM:UPL:DATA \"$safeName\",$offset,",
                payload = chunk,
                quiet = true
            )
            // Synchronize with STM32 FatFs stage so the next block never collides (-200 / -222)
            client.queryText("*OPC?", timeoutMs = 4000L, quiet = true)

            if (chunkIdx == 0) {
                val err0 = runCatching { client.queryText("SYST:ERR?", timeoutMs = 1500L, quiet = true) }.getOrDefault("")
                if (err0.isNotBlank() && !err0.startsWith("0")) {
                    error("Miernik odrzucił start wgrywania ($safeName): $err0")
                }
            }

            offset = end
            chunkIdx++
            onProgress(offset.toFloat() / data.size.toFloat(), offset, data.size)
        }

        val endReply = client.queryText("MMEM:UPL:END?", timeoutMs = 15_000L, quiet = false).trim()
        val parts = endReply.split(',')
        val remoteBytes = parts.getOrNull(0)?.trim()?.toIntOrNull()
        val remoteCrc = parts.getOrNull(1)?.trim()?.toLongOrNull()

        if (remoteBytes == null || remoteCrc == null) {
            val scpiErr = runCatching { client.queryText("SYST:ERR?", timeoutMs = 1500L, quiet = false) }.getOrDefault("")
            error("Miernik odrzucił obraz ($endReply${if (scpiErr.isNotBlank()) " • $scpiErr" else ""})")
        }

        val localCrc = CRC32().apply { update(data) }.value
        if (remoteBytes != data.size || remoteCrc != localCrc) {
            error("Niezgodna suma kontrolna CRC32 lub rozmiar ($remoteBytes/$remoteCrc vs ${data.size}/$localCrc)")
        }

        if (recCaps == "1,1") {
            runCatching { client.command("SYST:REC:INST \"$safeName\"", quiet = false) }
            "Wgrano $safeName (${data.size} B, CRC32 OK). Miernik restartuje się do Recovery i instaluje aktualizację!"
        } else {
            "Wgrano $safeName (${data.size} B, CRC32 OK). Uruchom instalację z menu Recovery miernika."
        }
    }
}
