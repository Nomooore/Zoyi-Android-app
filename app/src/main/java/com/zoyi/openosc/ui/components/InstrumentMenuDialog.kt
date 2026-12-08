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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.zoyi.openosc.model.DeviceCaps
import com.zoyi.openosc.model.MeterMode
import com.zoyi.openosc.transport.TransportState
import com.zoyi.openosc.ui.theme.ZoyiColors

/**
 * Clean, spacious Instrument Hub replacing a cluttered top bar.
 * Houses secondary tools (FFT/Bode, LCD screenshot, Export, Calibration, Firmware, SCPI Console)
 * plus quick settings (Theme, Demo mode, Scope Single/Auto).
 */
@Composable
fun InstrumentMenuDialog(
    transportState: TransportState,
    activeMode: MeterMode,
    activeSubScreen: String?,
    caps: DeviceCaps,
    demoEnabled: Boolean,
    isDarkTheme: Boolean,
    firmwareUpdateAvailable: Boolean,
    onAnalysisClick: () -> Unit,
    onCalClick: () -> Unit,
    onLcdShotClick: () -> Unit,
    onExportClick: () -> Unit,
    onFirmwareClick: () -> Unit,
    onConsoleClick: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleDemo: () -> Unit,
    onSingle: () -> Unit,
    onAuto: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(22.dp))
                .padding(18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Narzędzia miernika",
                        color = ZoyiColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val sub = when (transportState) {
                        is TransportState.Connected -> {
                            val dev = listOf(caps.model, caps.fw.takeIf { it.isNotBlank() }?.let { "v$it" })
                                .filterNotNull().filter { it.isNotBlank() }.joinToString(" • ")
                            if (dev.isNotBlank()) dev else transportState.target.label
                        }
                        else -> if (demoEnabled) "Tryb symulacji DEMO" else "Brak połączenia z miernikiem"
                    }
                    Text(
                        text = sub,
                        color = ZoyiColors.TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(ZoyiColors.SurfaceElevated)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", color = ZoyiColors.TextMuted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Quick Scope Triggers when in Scope mode
            if (activeMode == MeterMode.SCOPE && activeSubScreen == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HubQuickPill(
                        label = "⚡ AUTOSET",
                        color = ZoyiColors.Ch2Cyan,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onAuto()
                            onDismiss()
                        }
                    )
                    HubQuickPill(
                        label = "◎ SINGLE",
                        color = ZoyiColors.Ch1Yellow,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onSingle()
                            onDismiss()
                        }
                    )
                }
            }

            // 2-column tool grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HubToolCard(
                    badge = "FFT",
                    title = "Analiza FFT & Bode",
                    subtitle = "Widmo i wykres fazy",
                    accent = ZoyiColors.Ch2Cyan,
                    selected = activeSubScreen == "ANALYSIS",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onAnalysisClick()
                        onDismiss()
                    }
                )
                HubToolCard(
                    badge = "LCD",
                    title = "Zrzut ekranu LCD",
                    subtitle = "Pobierz PNG z miernika",
                    accent = ZoyiColors.RunGreen,
                    selected = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onLcdShotClick()
                        onDismiss()
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HubToolCard(
                    badge = "EXP",
                    title = "Eksport danych",
                    subtitle = "CSV, JSON, PNG 1080p",
                    accent = ZoyiColors.AccentBlue,
                    selected = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onExportClick()
                        onDismiss()
                    }
                )
                HubToolCard(
                    badge = "CAL",
                    title = "Kalibracja",
                    subtitle = "Zero, Gain, Interleave",
                    accent = ZoyiColors.TriggerCoral,
                    selected = activeSubScreen == "CAL",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onCalClick()
                        onDismiss()
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HubToolCard(
                    badge = if (firmwareUpdateAvailable) "↑ FW" else "FW",
                    title = "Firmware OpenOSC",
                    subtitle = if (firmwareUpdateAvailable) "Dostępna aktualizacja!" else "Sprawdź lub wgraj .OSC",
                    accent = if (firmwareUpdateAvailable) ZoyiColors.RunGreen else ZoyiColors.Ch1Yellow,
                    selected = firmwareUpdateAvailable,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onFirmwareClick()
                        onDismiss()
                    }
                )
                HubToolCard(
                    badge = ">_",
                    title = "Konsola SCPI",
                    subtitle = "Podgląd i ręczne komendy",
                    accent = ZoyiColors.TextMuted,
                    selected = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onConsoleClick()
                        onDismiss()
                    }
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Preferences bar (Theme + Demo)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HubQuickPill(
                    label = if (isDarkTheme) "☀ Tryb jasny" else "🌙 Tryb ciemny",
                    color = ZoyiColors.Ch1Yellow,
                    modifier = Modifier.weight(1f),
                    onClick = onToggleTheme
                )
                if (transportState !is TransportState.Connected) {
                    HubQuickPill(
                        label = if (demoEnabled) "DEMO: WŁĄCZONE" else "DEMO: WYŁ.",
                        color = if (demoEnabled) ZoyiColors.RunGreen else ZoyiColors.TextMuted,
                        modifier = Modifier.weight(1f),
                        onClick = onToggleDemo
                    )
                }
            }
        }
    }
}

@Composable
private fun HubToolCard(
    badge: String,
    title: String,
    subtitle: String,
    accent: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) accent.copy(alpha = 0.14f) else ZoyiColors.AmoledBg)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else ZoyiColors.BorderSubtle,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(accent.copy(alpha = 0.18f))
                .padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Text(
                text = badge,
                color = accent,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = title,
            color = ZoyiColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = subtitle,
            color = ZoyiColors.TextMuted,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun HubQuickPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
