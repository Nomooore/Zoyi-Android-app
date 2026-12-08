package com.zoyi.openosc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.zoyi.openosc.transport.TransportTarget
import com.zoyi.openosc.ui.theme.ZoyiColors

/**
 * Clean, decluttered top instrument bar.
 * Displays only essential live controls:
 * [Status/Connect]   [Scope | DMM | Gen]   [RUN/STOP]  [Menu ☰]
 * Secondary tools live cleanly inside InstrumentMenuDialog.
 */
@Composable
fun TopInstrumentBar(
    transportState: TransportState,
    activeMode: MeterMode,
    activeSubScreen: String?,
    isRunning: Boolean,
    demoEnabled: Boolean,
    firmwareUpdateAvailable: Boolean,
    onModeChange: (MeterMode) -> Unit,
    onToggleRunStop: () -> Unit,
    onConnectionClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(ZoyiColors.SurfaceDark)
            .border(width = 0.5.dp, color = ZoyiColors.BorderSubtle)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // 1. Connection status capsule
        val (dotColor, connText) = when (transportState) {
            is TransportState.Connected -> ZoyiColors.RunGreen to when (transportState.target) {
                is TransportTarget.Usb -> "USB"
                is TransportTarget.Ble -> "BLE"
                is TransportTarget.WebSocket, is TransportTarget.Tcp -> "Wi-Fi"
            }
            is TransportState.Connecting -> ZoyiColors.Ch1Yellow to "Łączenie"
            is TransportState.Failed -> ZoyiColors.StopRed to "Błąd"
            is TransportState.Disconnected -> {
                if (demoEnabled) ZoyiColors.Ch1Yellow to "DEMO" else ZoyiColors.TextMuted to "Połącz"
            }
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(ZoyiColors.SurfaceElevated)
                .border(
                    width = 1.dp,
                    color = if (transportState is TransportState.Connected) ZoyiColors.RunGreen.copy(alpha = 0.55f) else ZoyiColors.BorderSubtle,
                    shape = RoundedCornerShape(18.dp)
                )
                .clickable(onClick = onConnectionClick)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = connText,
                color = ZoyiColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // 2. Center segmented mode switcher (Scope | DMM | Gen)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(ZoyiColors.AmoledBg)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(12.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val modeLabels = listOf(
                MeterMode.SCOPE to "Scope",
                MeterMode.DMM to "DMM",
                MeterMode.GENERATOR to "Gen"
            )
            modeLabels.forEach { (mode, label) ->
                val selected = activeSubScreen == null && mode == activeMode
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) ZoyiColors.AccentBlue else Color.Transparent)
                        .clickable { onModeChange(mode) }
                        .padding(horizontal = 11.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else ZoyiColors.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        // 3. Right contextual action (RUN/STOP in Scope) + Hub Menu button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (activeSubScreen == null && activeMode == MeterMode.SCOPE) {
                val runColor = if (isRunning) ZoyiColors.RunGreen else ZoyiColors.StopRed
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(runColor.copy(alpha = 0.2f))
                        .border(1.dp, runColor.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleRunStop)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isRunning) "RUN" else "STOP",
                        color = runColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            // Tools Hub button with optional FW update badge dot
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (activeSubScreen != null) ZoyiColors.AccentBlue.copy(alpha = 0.2f)
                        else ZoyiColors.SurfaceElevated
                    )
                    .border(
                        width = 1.dp,
                        color = if (activeSubScreen != null) ZoyiColors.AccentBlue else ZoyiColors.BorderSubtle,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable(onClick = onMenuClick)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (activeSubScreen != null) activeSubScreen.take(3) else "☰",
                        color = if (activeSubScreen != null) ZoyiColors.AccentBlue else ZoyiColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (firmwareUpdateAvailable) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(ZoyiColors.RunGreen)
                        )
                    }
                }
            }
        }
    }
}
