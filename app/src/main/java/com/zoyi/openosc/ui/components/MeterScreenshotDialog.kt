package com.zoyi.openosc.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.zoyi.openosc.model.MeterScreenshotState
import com.zoyi.openosc.ui.theme.ZoyiColors

@Composable
fun MeterScreenshotDialog(
    state: MeterScreenshotState,
    connected: Boolean,
    onCapture: () -> Unit,
    onSavePng: (ByteArray) -> Unit,
    onSharePng: (ByteArray) -> Unit,
    onDismiss: () -> Unit
) {
    val imageBitmap = remember(state.pngBytes) {
        state.pngBytes?.let { bytes ->
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Zrzut LCD miernika (DISP:DATA?)",
                    color = ZoyiColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(onClick = onDismiss) {
                    Text("✕", color = ZoyiColors.TextMuted)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ZoyiColors.AmoledBg)
                    .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    state.loading -> CircularProgressIndicator(color = ZoyiColors.AccentBlue)
                    imageBitmap != null -> Image(
                        bitmap = imageBitmap,
                        contentDescription = "LCD miernika",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth()
                    )
                    state.error != null -> Text(
                        text = state.error,
                        color = ZoyiColors.StopRed,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                    else -> Text(
                        text = if (connected) "Kliknij „Pobierz LCD”, aby wykonać zrzut ekranu miernika" else "Brak połączenia z miernikiem",
                        color = ZoyiColors.TextMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    enabled = connected && !state.loading,
                    colors = ButtonDefaults.buttonColors(containerColor = ZoyiColors.AccentBlue, contentColor = Color.Black),
                    onClick = onCapture,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Pobierz LCD", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                val png = state.pngBytes
                if (png != null) {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = ZoyiColors.RunGreen, contentColor = Color.Black),
                        onClick = { onSavePng(png) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Zapisz PNG", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onSharePng(png) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Udostępnij", fontSize = 12.sp, color = ZoyiColors.TextPrimary)
                    }
                }
            }
        }
    }
}
