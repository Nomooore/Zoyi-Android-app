package com.zoyi.openosc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zoyi.openosc.model.MeterMode
import com.zoyi.openosc.transport.TransportState
import com.zoyi.openosc.ui.theme.ZoyiColors

@Composable
fun TopInstrumentBar(
    transportState: TransportState,
    activeMode: MeterMode,
    activeSubScreen: String?, // null, "ANALYSIS", "CAL"
    isRunning: Boolean,
    demoEnabled: Boolean,
    firmwareUpdateAvailable: Boolean,
    isDarkTheme: Boolean,
    onModeChange: (MeterMode) -> Unit,
    onToggleRunStop: () -> Unit,
    onSingle: () -> Unit,
    onAuto: () -> Unit,
    onToggleDemo: () -> Unit,
    onConnectionClick: () -> Unit,
    onExportClick: () -> Unit,
    onLcdShotClick: () -> Unit,
    onAnalysisClick: () -> Unit,
    onCalClick: () -> Unit,
    onFirmwareClick: () -> Unit,
    onToggleTheme: () -> Unit,
    onConsoleClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(ZoyiColors.SurfaceDark)
            .border(width = 0.5.dp, color = ZoyiColors.BorderSubtle)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Connection status pill
        val (dotColor, connText) = when (transportState) {
            is TransportState.Connected -> ZoyiColors.RunGreen to transportState.target.label
            is TransportState.Connecting -> ZoyiColors.Ch1Yellow to "Łączenie"
            is TransportState.Failed -> ZoyiColors.StopRed to "Błąd"
            is TransportState.Disconnected -> ZoyiColors.TextMuted to "Połącz"
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(ZoyiColors.SurfaceElevated)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(14.dp))
                .clickable(onClick = onConnectionClick)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = connText,
                color = ZoyiColors.TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Mode switcher (SCOP / DMM / GEN)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(ZoyiColors.AmoledBg)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(8.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            MeterMode.entries.forEach { mode ->
                val selected = mode == activeMode
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (selected) ZoyiColors.AccentBlue.copy(alpha = 0.22f) else Color.Transparent)
                        .clickable { onModeChange(mode) }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = mode.scpiName,
                        color = if (selected) ZoyiColors.AccentBlue else ZoyiColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }

        // Quick Scope actions when in SCOPE mode
        if (activeMode == MeterMode.SCOPE) {
            ActionPill(
                label = if (isRunning) "RUN" else "STOP",
                color = if (isRunning) ZoyiColors.RunGreen else ZoyiColors.StopRed,
                filled = true,
                onClick = onToggleRunStop
            )
            ActionPill(
                label = "SING",
                color = ZoyiColors.Ch1Yellow,
                filled = false,
                onClick = onSingle
            )
            ActionPill(
                label = "AUTO",
                color = ZoyiColors.Ch2Cyan,
                filled = false,
                onClick = onAuto
            )
        }

        if (transportState !is TransportState.Connected) {
            ActionPill(
                label = "DEMO",
                color = if (demoEnabled) ZoyiColors.Ch1Yellow else ZoyiColors.TextMuted,
                filled = demoEnabled,
                onClick = onToggleDemo
            )
        }

        ActionPill(
            label = "FFT",
            color = ZoyiColors.Ch2Cyan,
            filled = activeSubScreen == "ANALYSIS",
            onClick = onAnalysisClick
        )

        ActionPill(
            label = "CAL",
            color = ZoyiColors.TriggerCoral,
            filled = activeSubScreen == "CAL",
            onClick = onCalClick
        )

        ActionPill(
            label = "LCD",
            color = ZoyiColors.RunGreen,
            filled = false,
            onClick = onLcdShotClick
        )

        ActionPill(
            label = "SAVE",
            color = ZoyiColors.AccentBlue,
            filled = false,
            onClick = onExportClick
        )

        ActionPill(
            label = if (firmwareUpdateAvailable) "↑ FW" else "FW",
            color = if (firmwareUpdateAvailable) ZoyiColors.RunGreen else ZoyiColors.TextMuted,
            filled = firmwareUpdateAvailable,
            onClick = onFirmwareClick
        )

        ActionPill(
            label = if (isDarkTheme) "☀" else "🌙",
            color = ZoyiColors.Ch1Yellow,
            filled = false,
            onClick = onToggleTheme
        )

        ActionPill(
            label = ">_",
            color = ZoyiColors.TextMuted,
            filled = false,
            onClick = onConsoleClick
        )
    }
}

@Composable
private fun ActionPill(
    label: String,
    color: Color,
    filled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (filled) color.copy(alpha = 0.22f) else ZoyiColors.SurfaceElevated)
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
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
