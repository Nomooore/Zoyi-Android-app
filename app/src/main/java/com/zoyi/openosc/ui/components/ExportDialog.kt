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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zoyi.openosc.export.ExportFormat
import com.zoyi.openosc.model.MeterMode
import com.zoyi.openosc.ui.theme.ZoyiColors

/**
 * Dialog for picking export format (CSV, JSON, 1080p PNG, or Decode CSV).
 */
@Composable
fun ExportDialog(
    activeMode: MeterMode,
    dmmLogCount: Int,
    decodeEventCount: Int,
    onSelectFormat: (ExportFormat) -> Unit,
    onDismiss: () -> Unit
) {
    val options = buildList {
        when (activeMode) {
            MeterMode.SCOPE -> {
                add(ExportFormat.SCOPE_CSV to ZoyiColors.Ch1Yellow)
                add(ExportFormat.SCOPE_JSON to ZoyiColors.Ch2Cyan)
                add(ExportFormat.SCOPE_PNG to ZoyiColors.RunGreen)
                if (decodeEventCount > 0) {
                    add(ExportFormat.DECODE_CSV to ZoyiColors.TriggerCoral)
                }
            }
            MeterMode.DMM -> {
                add(ExportFormat.DMM_CSV to ZoyiColors.Ch2Cyan)
                add(ExportFormat.DMM_JSON to ZoyiColors.Ch1Yellow)
            }
            MeterMode.GENERATOR -> {
                add(ExportFormat.SCOPE_CSV to ZoyiColors.Ch1Yellow)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Eksport i Zapis Danych",
                    color = ZoyiColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Text(
                    text = "✕",
                    color = ZoyiColors.TextMuted,
                    fontSize = 16.sp,
                    modifier = Modifier.clickable(onClick = onDismiss)
                )
            }

            if (activeMode == MeterMode.DMM) {
                Text(
                    text = "Zebranych próbek w sesji DMM: $dmmLogCount",
                    color = ZoyiColors.Ch2Cyan,
                    fontSize = 12.sp
                )
            }

            options.forEach { (fmt, accent) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ZoyiColors.SurfaceElevated)
                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .clickable { onSelectFormat(fmt) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = fmt.label,
                            color = ZoyiColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = fmt.subtitle,
                            color = ZoyiColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = ".${fmt.extension.uppercase()}",
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
