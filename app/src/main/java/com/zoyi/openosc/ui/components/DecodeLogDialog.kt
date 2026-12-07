package com.zoyi.openosc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zoyi.openosc.model.DecodeState
import com.zoyi.openosc.ui.theme.ZoyiColors

/**
 * Dialog displaying decoded protocol frames/events (from DEC:DATA? or Demo mode).
 */
@Composable
fun DecodeLogDialog(
    decodeState: DecodeState,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ZoyiColors.SurfaceDark,
        titleContentColor = ZoyiColors.TextPrimary,
        textContentColor = ZoyiColors.TextPrimary,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Dekoder: ${decodeState.protocol.label}",
                    color = ZoyiColors.Ch2Cyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Text(
                    text = "${decodeState.events.size} ramek",
                    color = ZoyiColors.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("#", color = ZoyiColors.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(0.4f))
                    Text("Czas", color = ZoyiColors.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(1.1f))
                    Text("Typ", color = ZoyiColors.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(0.9f))
                    Text("Dane (HEX / ASCII)", color = ZoyiColors.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(1.8f))
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ZoyiColors.AmoledBg)
                        .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(8.dp))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (decodeState.events.isEmpty()) {
                        item {
                            Text(
                                text = if (decodeState.enabled) "Brak zdekodowanych ramek..." else "Dekoder jest wyłączony.",
                                color = ZoyiColors.TextMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    } else {
                        items(decodeState.events) { ev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(ZoyiColors.SurfaceElevated.copy(alpha = 0.55f))
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${ev.index}",
                                    color = ZoyiColors.TextMuted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    modifier = Modifier.weight(0.4f)
                                )
                                Text(
                                    text = ev.time,
                                    color = ZoyiColors.TextPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    modifier = Modifier.weight(1.1f)
                                )
                                Text(
                                    text = ev.type,
                                    color = ZoyiColors.Ch2Cyan,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    modifier = Modifier.weight(0.9f)
                                )
                                val dataLabel = buildString {
                                    append(ev.dataHex)
                                    if (ev.ascii.isNotEmpty()) append(" ${ev.ascii}")
                                    if (ev.info.isNotEmpty()) append(" (${ev.info})")
                                }
                                Text(
                                    text = dataLabel,
                                    color = ZoyiColors.Ch1Yellow,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    modifier = Modifier.weight(1.8f)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Status: ${decodeState.status} • Próg: ${decodeState.thresholdMv} mV • Baud: ${decodeState.baudRate}",
                    color = ZoyiColors.TextMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Zamknij", color = ZoyiColors.AccentBlue)
            }
        }
    )
}
