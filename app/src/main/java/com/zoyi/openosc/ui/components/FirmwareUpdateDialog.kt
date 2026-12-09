package com.zoyi.openosc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zoyi.openosc.firmware.FirmwareCheckState
import com.zoyi.openosc.firmware.FirmwareUploadState
import com.zoyi.openosc.model.DeviceCaps
import com.zoyi.openosc.transport.TransportState
import com.zoyi.openosc.ui.theme.ZoyiColors

@Composable
fun FirmwareUpdateDialog(
    caps: DeviceCaps,
    transportState: TransportState,
    checkState: FirmwareCheckState,
    uploadState: FirmwareUploadState,
    onCheckUpdates: () -> Unit,
    onDownloadAndFlash: () -> Unit,
    onPickLocalFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val isUsbConnected = transportState is TransportState.Connected && !transportState.target.isWireless
    val isUploading = uploadState is FirmwareUploadState.Downloading || uploadState is FirmwareUploadState.Uploading

    Dialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(18.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Firmware OpenOSC",
                    color = ZoyiColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                if (!isUploading) {
                    Text(
                        text = "✕",
                        color = ZoyiColors.TextMuted,
                        fontSize = 16.sp,
                        modifier = Modifier.clickable(onClick = onDismiss)
                    )
                }
            }

            // Current meter info card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ZoyiColors.AmoledBg)
                    .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Model: ${caps.model.ifBlank { "Nieznany (połącz z miernikiem)" }}",
                    color = ZoyiColors.Ch1Yellow,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Text(
                    text = "Wersja w mierniku: ${caps.fw.ifBlank { "--" }}",
                    color = ZoyiColors.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
                Text(
                    text = when {
                        transportState !is TransportState.Connected -> "Połączenie: Brak (tryb offline)"
                        isUsbConnected -> "Połączenie: USB OTG (wgrywanie obsługiwane)"
                        else -> "Połączenie: Wi-Fi / BLE (OpenOSC blokuje wgrywanie bez kabla USB)"
                    },
                    color = if (isUsbConnected) ZoyiColors.RunGreen else ZoyiColors.TextMuted,
                    fontSize = 11.sp
                )
            }

            // Check status
            when (checkState) {
                is FirmwareCheckState.Idle -> {
                    Text("Sprawdź najnowszą wersję OpenOSC na GitHubie (bve/OpenOSC).", color = ZoyiColors.TextMuted, fontSize = 12.sp)
                }
                is FirmwareCheckState.Checking -> {
                    Text("Sprawdzanie dostępnych aktualizacji...", color = ZoyiColors.Ch2Cyan, fontSize = 12.sp)
                }
                is FirmwareCheckState.UpToDate -> {
                    Text(
                        text = "Masz najnowszą wersję OpenOSC (${checkState.latestFw}).",
                        color = ZoyiColors.RunGreen,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
                is FirmwareCheckState.UpdateAvailable -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ZoyiColors.RunGreen.copy(alpha = 0.12f))
                            .border(1.dp, ZoyiColors.RunGreen.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Dostępna aktualizacja: ${checkState.release.tagName}",
                            color = ZoyiColors.RunGreen,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        if (checkState.release.assetName != null) {
                            Text(
                                text = "Plik: ${checkState.release.assetName}",
                                color = ZoyiColors.TextPrimary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            )
                        }
                        if (checkState.release.notes.isNotBlank()) {
                            Text(
                                text = checkState.release.notes,
                                color = ZoyiColors.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 5
                            )
                        }
                    }
                }
                is FirmwareCheckState.Error -> {
                    Text(
                        text = "Nie udało się sprawdzić aktualizacji: ${checkState.reason}",
                        color = ZoyiColors.StopRed,
                        fontSize = 12.sp
                    )
                }
            }

            // Upload progress / status
            when (uploadState) {
                is FirmwareUploadState.Idle -> {}
                is FirmwareUploadState.Downloading -> {
                    Text("Pobieranie firmware z GitHub...", color = ZoyiColors.Ch2Cyan, fontSize = 12.sp)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                is FirmwareUploadState.Uploading -> {
                    Text(
                        text = "Wgrywanie przez USB: ${(uploadState.progress * 100).toInt()}% (${uploadState.sentBytes}/${uploadState.totalBytes} B)",
                        color = ZoyiColors.Ch1Yellow,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                    LinearProgressIndicator(
                        progress = { uploadState.progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                is FirmwareUploadState.Success -> {
                    Text(uploadState.message, color = ZoyiColors.RunGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                is FirmwareUploadState.Failed -> {
                    Text("Błąd wgrywania: ${uploadState.reason}", color = ZoyiColors.StopRed, fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Actions
            FwActionBtn(
                label = "Sprawdź aktualizacje (GitHub)",
                accent = ZoyiColors.AccentBlue,
                enabled = !isUploading,
                onClick = onCheckUpdates
            )

            if (checkState is FirmwareCheckState.UpdateAvailable && checkState.release.downloadUrl != null) {
                FwActionBtn(
                    label = if (isUsbConnected) "Pobierz i wgraj przez USB" else "Pobierz i wgraj (wymaga kabla USB)",
                    accent = ZoyiColors.RunGreen,
                    enabled = isUsbConnected && !isUploading,
                    onClick = onDownloadAndFlash
                )
            }

            FwActionBtn(
                label = if (isUsbConnected) "Wgraj plik lokalny (.osc / .bin) przez USB" else "Wgraj plik lokalny (wymaga kabla USB)",
                accent = ZoyiColors.Ch1Yellow,
                enabled = isUsbConnected && !isUploading,
                onClick = onPickLocalFile
            )
        }
    }
}

@Composable
private fun FwActionBtn(
    label: String,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) accent.copy(alpha = 0.18f) else ZoyiColors.SurfaceElevated.copy(alpha = 0.4f))
            .border(
                1.dp,
                if (enabled) accent.copy(alpha = 0.7f) else ZoyiColors.BorderSubtle,
                RoundedCornerShape(10.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) accent else ZoyiColors.TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
