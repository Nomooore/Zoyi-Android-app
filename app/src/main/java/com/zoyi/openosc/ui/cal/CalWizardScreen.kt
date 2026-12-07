package com.zoyi.openosc.ui.cal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zoyi.openosc.model.CalKind
import com.zoyi.openosc.model.CalWizardState
import com.zoyi.openosc.ui.theme.ZoyiColors

@Composable
fun CalWizardScreen(
    state: CalWizardState,
    connected: Boolean,
    onStartCal: (CalKind, Int, Double, Double) -> Unit, // kind, ch(1..2), vdivVolts, refVolts
    onCalCommand: (String) -> Unit,
    onAbortCal: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedKind by remember { mutableStateOf(state.kind) }
    var gainChannel by remember { mutableIntStateOf(state.gainChannel) }
    var gainRangeIdx by remember { mutableIntStateOf(state.gainVdivIndex) }
    var refText by remember { mutableStateOf(state.gainRefVolts.toString()) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ZoyiColors.AmoledBg)
            .padding(10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Kreator kalibracji oscyloskopu",
                    color = ZoyiColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (connected) "Połączono z miernikiem • SYST:CAL:*" else "Brak połączenia — połącz miernik, aby uruchomić",
                    color = if (connected) ZoyiColors.RunGreen else ZoyiColors.TextMuted,
                    fontSize = 11.sp
                )
            }
            OutlinedButton(onClick = onClose) {
                Text("Wróć", color = ZoyiColors.TextPrimary, fontSize = 12.sp)
            }
        }

        // Step 1: Select calibration kind
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("1. Wybierz rodzaj kalibracji", color = ZoyiColors.AccentBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            CalKind.entries.forEach { kind ->
                val selected = selectedKind == kind
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) ZoyiColors.AccentBlue.copy(alpha = 0.16f) else ZoyiColors.AmoledBg)
                        .border(1.dp, if (selected) ZoyiColors.AccentBlue else ZoyiColors.BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable(enabled = !state.active) { selectedKind = kind }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = kind.label,
                        color = if (selected) ZoyiColors.AccentBlue else ZoyiColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                    Text(
                        text = kind.scpi,
                        color = ZoyiColors.TextMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            if (selectedKind == CalKind.GAIN) {
                Spacer(modifier = Modifier.height(4.dp))
                Text("Parametry kalibracji Gain:", color = ZoyiColors.Ch1Yellow, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2).forEach { ch ->
                        val sel = gainChannel == ch
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) ZoyiColors.Ch1Yellow.copy(alpha = 0.2f) else ZoyiColors.AmoledBg)
                                .border(1.dp, if (sel) ZoyiColors.Ch1Yellow else ZoyiColors.BorderSubtle, RoundedCornerShape(6.dp))
                                .clickable(enabled = !state.active) { gainChannel = ch }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("CH$ch", color = if (sel) ZoyiColors.Ch1Yellow else ZoyiColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val mv = CalWizardState.GAIN_MV_RANGES[gainRangeIdx]
                    val rangeLabel = if (mv >= 1000) "${mv / 1000} V/div" else "$mv mV/div"
                    OutlinedButton(
                        enabled = !state.active && gainRangeIdx > 0,
                        onClick = { gainRangeIdx = (gainRangeIdx - 1).coerceAtLeast(0) }
                    ) { Text("-", color = ZoyiColors.TextPrimary) }
                    Text(rangeLabel, color = ZoyiColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    OutlinedButton(
                        enabled = !state.active && gainRangeIdx < CalWizardState.GAIN_MV_RANGES.lastIndex,
                        onClick = { gainRangeIdx = (gainRangeIdx + 1).coerceAtMost(CalWizardState.GAIN_MV_RANGES.lastIndex) }
                    ) { Text("+", color = ZoyiColors.TextPrimary) }
                }
                OutlinedTextField(
                    value = refText,
                    onValueChange = { refText = it },
                    enabled = !state.active,
                    label = { Text("Napięcie referencyjne (V)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Step 2: Instructions & Live Status
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ZoyiColors.SurfaceDark)
                .border(1.dp, ZoyiColors.BorderSubtle, RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("2. Instrukcja i postęp", color = ZoyiColors.RunGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            val prepInstruction = when (selectedKind) {
                CalKind.ZERO_HARD -> "Zewrzyj oba wejścia oscyloskopu do masy (GND) i zamknij menu na ekranie miernika. Kalibracja potrwa ok. 15 s."
                CalKind.ZERO_SOFT -> "Odłącz obie sondy od wejść oscyloskopu. Jeśli używasz zera sprzętowego, najpierw przywróć zero fabryczne."
                CalKind.GAIN -> "Zewrzyj końcówkę sondy CH$gainChannel do masy (GND), a gdy miernik poprosi — podłącz stabilne źródło ${refText} V."
                CalKind.INTERLEAVE -> "Zewrzyj CH1 do masy (GND). Pozostaw włączony tylko CH1 w trybie Interleave przy podstawie 25 ns/div."
            }
            Text(prepInstruction, color = ZoyiColors.TextPrimary, fontSize = 12.sp)

            if (state.active || state.result.isNotEmpty() || state.errorText != null) {
                if (state.meterState == "RUN") {
                    LinearProgressIndicator(
                        progress = { (state.progressPct.coerceIn(0, 100)) / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = ZoyiColors.RunGreen
                    )
                }
                Text(
                    text = buildString {
                        append("Stan: ${state.meterState}")
                        if (state.progressPct > 0) append(" (${state.progressPct}%)")
                        if (state.result.isNotEmpty()) append(" • Wynik: ${state.result}")
                        if (state.detailText.isNotEmpty()) append("\n${state.detailText}")
                        if (state.errorText != null) append("\nBłąd: ${state.errorText}")
                    },
                    color = if (state.errorText != null) ZoyiColors.StopRed else ZoyiColors.Ch1Yellow,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!state.active) {
                    Button(
                        enabled = connected,
                        colors = ButtonDefaults.buttonColors(containerColor = ZoyiColors.RunGreen, contentColor = Color.Black),
                        onClick = {
                            val vdiv = CalWizardState.GAIN_MV_RANGES[gainRangeIdx] / 1000.0
                            val ref = refText.replace(',', '.').toDoubleOrNull() ?: 3.3
                            onStartCal(selectedKind, gainChannel, vdiv, ref)
                        }
                    ) {
                        Text("Uruchom kalibrację", fontWeight = FontWeight.Bold)
                    }
                } else {
                    when (state.meterState) {
                        "WAIT" -> Button(
                            colors = ButtonDefaults.buttonColors(containerColor = ZoyiColors.AccentBlue, contentColor = Color.Black),
                            onClick = { onCalCommand("SYST:CAL:GAIN:PROC") }
                        ) { Text("Napięcie podłączone", fontWeight = FontWeight.Bold) }

                        "RETRY" -> Button(
                            colors = ButtonDefaults.buttonColors(containerColor = ZoyiColors.Ch1Yellow, contentColor = Color.Black),
                            onClick = { onCalCommand("SYST:CAL:GAIN:PROC") }
                        ) { Text("Ponów pomiar masy", fontWeight = FontWeight.Bold) }

                        "REVIEW" -> Button(
                            colors = ButtonDefaults.buttonColors(containerColor = ZoyiColors.RunGreen, contentColor = Color.Black),
                            onClick = { onCalCommand("SYST:CAL:GAIN:SAVE") }
                        ) { Text("Zapisz Gain", fontWeight = FontWeight.Bold) }
                    }
                    OutlinedButton(onClick = onAbortCal) {
                        Text("Przerwij", color = ZoyiColors.StopRed)
                    }
                }
            }
        }
    }
}
