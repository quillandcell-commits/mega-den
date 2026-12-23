package com.quillandcell.megaden.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.quillandcell.megaden.rom.GameSystem

/** Which optional console BIOS files the player has added (files/system/bios.sms, bios.gg). */
data class BiosStatus(val masterSystem: Boolean = false, val gameGear: Boolean = false)

/**
 * Settings > Console BIOS. Mega Den includes no BIOS: games run without one. Players who own a
 * console can add their own dump to see its boot screen (Master System) or logo (Game Gear).
 */
@Composable
fun BiosDialog(
    status: BiosStatus,
    onAdd: (GameSystem, android.net.Uri) -> Unit,
    onRemove: (GameSystem) -> Unit,
    onDismiss: () -> Unit,
) {
    val pickSms = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { onAdd(GameSystem.MASTER_SYSTEM, it) } }
    val pickGg = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { onAdd(GameSystem.GAME_GEAR, it) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Console BIOS (optional)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Not needed: every game runs without one. If you own the console, you can add a dump of its BIOS " +
                        "to see its own start-up screen. Mega Den never includes or downloads a BIOS.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BiosRow("Master System", status.masterSystem, onAdd = { pickSms.launch(arrayOf("*/*")) }, onRemove = { onRemove(GameSystem.MASTER_SYSTEM) })
                BiosRow("Game Gear", status.gameGear, onAdd = { pickGg.launch(arrayOf("*/*")) }, onRemove = { onRemove(GameSystem.GAME_GEAR) })
                Text(
                    "Turn it on or off per game in the Quick Menu under Console.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun BiosRow(name: String, present: Boolean, onAdd: () -> Unit, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(androidx.compose.ui.Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            Text(if (present) "Added" else "Not added", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (present) OutlinedButton(onClick = onRemove) { Text("Remove") } else OutlinedButton(onClick = onAdd) { Text("Add…") }
    }
}

