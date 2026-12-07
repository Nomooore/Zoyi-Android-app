package com.zoyi.openosc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zoyi.openosc.transport.TransportTarget

/**
 * Connection dialog for selecting USB OTG, Wi-Fi (WebSocket / Raw TCP), or BLE.
 */
@Composable
fun ConnectionDialog(
    usbDevices: List<TransportTarget.Usb>,
    bleDevices: List<TransportTarget.Ble>,
    bleScanning: Boolean,
    onRefreshUsb: () -> Unit,
    onScanBle: () -> Unit,
    onConnect: (TransportTarget) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var wifiHost by remember { mutableStateOf("openosc.local") }
    var bleAddress by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Połącz z miernikiem ZOYI") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("USB") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Wi-Fi") })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("BLE") })
                }
                Spacer(modifier = Modifier.height(16.dp))

                when (selectedTab) {
                    0 -> {
                        if (usbDevices.isEmpty()) {
                            Text("Nie wykryto miernika ZOYI (VID 0x0483 / PID 0x572A). Włącz USB Remote w mierniku i podepnij OTG.")
                        } else {
                            usbDevices.forEach { dev ->
                                Button(
                                    onClick = { onConnect(dev) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                ) {
                                    Text(dev.label)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = onRefreshUsb, modifier = Modifier.fillMaxWidth()) {
                            Text("Odśwież porty USB")
                        }
                    }

                    1 -> {
                        OutlinedTextField(
                            value = wifiHost,
                            onValueChange = { wifiHost = it },
                            label = { Text("Host / IP (np. openosc.local lub 192.168.4.1)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { wifiHost = "openosc.local" }) {
                                Text("STA (mDNS)")
                            }
                            OutlinedButton(onClick = { wifiHost = "192.168.4.1" }) {
                                Text("AP (192.168.4.1)")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onConnect(TransportTarget.WebSocket(wifiHost.trim())) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("WebSocket :5026")
                            }
                            OutlinedButton(
                                onClick = { onConnect(TransportTarget.Tcp(wifiHost.trim())) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Raw TCP :5025")
                            }
                        }
                    }

                    2 -> {
                        OutlinedButton(
                            onClick = onScanBle,
                            enabled = !bleScanning,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (bleScanning) "Skanowanie BLE..." else "Skanuj urządzenia OpenOSC")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        bleDevices.forEach { dev ->
                            Button(
                                onClick = { onConnect(dev) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                            ) {
                                Text(dev.label)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = bleAddress,
                            onValueChange = { bleAddress = it },
                            label = { Text("Lub wpisz adres MAC BLE") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                if (bleAddress.isNotBlank()) {
                                    onConnect(TransportTarget.Ble(bleAddress.trim(), null))
                                }
                            },
                            enabled = bleAddress.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Połącz przez BLE")
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anuluj")
            }
        }
    )
}
