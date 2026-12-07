package com.zoyi.openosc.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zoyi.openosc.transport.TransportTarget
import com.zoyi.openosc.ui.theme.ZoyiColors

/**
 * Modern AMOLED connection dialog optimized for both Portrait and Landscape on Galaxy S26 Ultra.
 * Features 1-tap presets, an inline "?" connection guide per transport, and advanced options.
 */
@Composable
fun ConnectionDialog(
    usbDevices: List<TransportTarget.Usb>,
    bleDevices: List<TransportTarget.Ble>,
    bleScanning: Boolean,
    initialWifiHost: String = "openosc.local",
    initialBleAddress: String = "",
    onRefreshUsb: () -> Unit,
    onScanBle: () -> Unit,
    onConnect: (TransportTarget) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showInfo by remember { mutableStateOf(false) }
    var showAdvancedWifi by remember { mutableStateOf(false) }
    var wifiHost by remember(initialWifiHost) { mutableStateOf(initialWifiHost.ifBlank { "openosc.local" }) }
    var bleAddress by remember(initialBleAddress) { mutableStateOf(initialBleAddress) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            // Header with "?" Info button and Close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Połącz z miernikiem ZOYI",
                    color = ZoyiColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (showInfo) ZoyiColors.AccentBlue.copy(alpha = 0.25f) else ZoyiColors.SurfaceElevated)
                            .border(1.dp, if (showInfo) ZoyiColors.AccentBlue else ZoyiColors.BorderSubtle, CircleShape)
                            .clickable { showInfo = !showInfo },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "?",
                            color = if (showInfo) ZoyiColors.AccentBlue else ZoyiColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(ZoyiColors.SurfaceElevated)
                            .border(1.dp, ZoyiColors.BorderSubtle, CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✕", color = ZoyiColors.TextMuted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Transport tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ZoyiColors.AmoledBg)
                    .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(10.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("USB OTG", "Wi-Fi", "Bluetooth LE").forEachIndexed { idx, title ->
                    val selected = selectedTab == idx
                    val accent = when (idx) {
                        0 -> ZoyiColors.Ch1Yellow
                        1 -> ZoyiColors.Ch2Cyan
                        else -> ZoyiColors.AccentBlue
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) accent.copy(alpha = 0.2f) else Color.Transparent)
                            .border(
                                width = if (selected) 1.dp else 0.dp,
                                color = if (selected) accent.copy(alpha = 0.7f) else Color.Transparent,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { selectedTab = idx }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            color = if (selected) accent else ZoyiColors.TextMuted,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Collapsible "?" Help / Guide box
            AnimatedVisibility(visible = showInfo) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ZoyiColors.AccentBlue.copy(alpha = 0.1f))
                        .border(1.dp, ZoyiColors.AccentBlue.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = when (selectedTab) {
                            0 -> "Jak połączyć przez USB OTG:"
                            1 -> "Jak połączyć przez Wi-Fi:"
                            else -> "Jak połączyć przez BLE:"
                        },
                        color = ZoyiColors.AccentBlue,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Text(
                        text = when (selectedTab) {
                            0 -> "1. W mierniku włącz: Settings → Files & USB → USB Remote.\n" +
                                "2. Podepnij miernik kablem USB-C ↔ USB-C (OTG) do telefonu.\n" +
                                "3. Kliknij wykryty port poniżej i zaakceptuj zgodę USB."
                            1 -> "1. W mierniku włącz: Settings → Wireless Module → Power oraz Wi-Fi SCPI.\n" +
                                "2. Tryb AP: połącz telefon z siecią Wi-Fi miernika (OpenOSC-xxxx) i kliknij kartę AP (192.168.4.1).\n" +
                                "3. Tryb STA: jeśli miernik jest w Twoim domowym Wi-Fi, kliknij STA (openosc.local)."
                            else -> "1. W mierniku włącz: Settings → Wireless Module → Power.\n" +
                                "2. Kliknij 'Skanuj urządzenia OpenOSC' i zezwól na Bluetooth.\n" +
                                "3. Wybierz swój miernik z listy poniżej."
                        },
                        color = ZoyiColors.TextPrimary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Scrollable tab content (works seamlessly in Landscape!)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        if (usbDevices.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ZoyiColors.AmoledBg)
                                    .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(12.dp))
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = "Nie wykryto miernika ZOYI (VID 0x0483 / PID 0x572A).\nUpewnij się, że kabel OTG jest wpięty i w mierniku włączono USB Remote (kliknij '?' u góry po instrukcję).",
                                    color = ZoyiColors.TextMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        } else {
                            usbDevices.forEach { dev ->
                                ConnectPresetCard(
                                    title = "Połącz z ${dev.label}",
                                    subtitle = "USB CDC-ACM • 115200 baud • Pełna szybkość",
                                    accent = ZoyiColors.Ch1Yellow,
                                    onClick = { onConnect(dev) }
                                )
                            }
                        }
                        SecondaryActionBtn(
                            label = "Odśwież listę USB",
                            onClick = onRefreshUsb
                        )
                    }

                    1 -> {
                        // Two 1-tap clear Wi-Fi presets!
                        ConnectPresetCard(
                            title = "Bezpośrednio z miernikiem (Tryb AP)",
                            subtitle = "192.168.4.1 • WebSocket :5026 (telefon podpięty do Wi-Fi miernika)",
                            accent = ZoyiColors.Ch2Cyan,
                            onClick = { onConnect(TransportTarget.WebSocket("192.168.4.1")) }
                        )
                        ConnectPresetCard(
                            title = "Sieć domowa / Router (Tryb STA)",
                            subtitle = "openosc.local • WebSocket :5026 (niskie opóźnienia)",
                            accent = ZoyiColors.RunGreen,
                            onClick = { onConnect(TransportTarget.WebSocket("openosc.local")) }
                        )

                        SecondaryActionBtn(
                            label = if (showAdvancedWifi) "Ukryj własny adres / Raw TCP ▲" else "Własny adres IP lub Raw TCP :5025 ▼",
                            onClick = { showAdvancedWifi = !showAdvancedWifi }
                        )

                        AnimatedVisibility(visible = showAdvancedWifi) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ZoyiColors.AmoledBg)
                                    .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = wifiHost,
                                    onValueChange = { wifiHost = it },
                                    label = { Text("Host / IP") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SecondaryActionBtn(
                                        label = "WebSocket :5026",
                                        modifier = Modifier.weight(1f),
                                        onClick = { onConnect(TransportTarget.WebSocket(wifiHost.trim())) }
                                    )
                                    SecondaryActionBtn(
                                        label = "Raw TCP :5025",
                                        modifier = Modifier.weight(1f),
                                        onClick = { onConnect(TransportTarget.Tcp(wifiHost.trim())) }
                                    )
                                }
                            }
                        }
                    }

                    2 -> {
                        ConnectPresetCard(
                            title = if (bleScanning) "Skanowanie Bluetooth LE..." else "Skanuj urządzenia OpenOSC",
                            subtitle = "Automatycznie wyszukuje moduł ESP32 w pobliżu",
                            accent = ZoyiColors.AccentBlue,
                            onClick = { if (!bleScanning) onScanBle() }
                        )

                        bleDevices.forEach { dev ->
                            ConnectPresetCard(
                                title = dev.name ?: "OpenOSC BLE",
                                subtitle = "MAC: ${dev.address} • Kliknij aby połączyć",
                                accent = ZoyiColors.RunGreen,
                                onClick = { onConnect(dev) }
                            )
                        }

                        OutlinedTextField(
                            value = bleAddress,
                            onValueChange = { bleAddress = it },
                            label = { Text("Lub wpisz ręcznie adres MAC BLE") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (bleAddress.isNotBlank()) {
                            ConnectPresetCard(
                                title = "Połącz z ${bleAddress.trim()}",
                                subtitle = "Ręczne połączenie BLE GATT",
                                accent = ZoyiColors.AccentBlue,
                                onClick = { onConnect(TransportTarget.Ble(bleAddress.trim(), null)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectPresetCard(
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(accent.copy(alpha = 0.18f), ZoyiColors.SurfaceElevated)
                )
            )
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = ZoyiColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = ZoyiColors.TextMuted,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "→",
            color = accent,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SecondaryActionBtn(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ZoyiColors.SurfaceElevated)
            .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = ZoyiColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
