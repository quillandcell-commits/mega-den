package com.quillandcell.megaden.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.quillandcell.megaden.ui.emulator.SettingSwitch

/** One-time question after the welcome cards. "Yes" is the default (the first button). */
@Composable
fun CoverPromptDialog(onAnswer: (Boolean) -> Unit) {
    AlertDialog(
        // Must be answered: nothing is downloaded until it is.
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text("Cover art") },
        text = {
            Text(
                "Download cover art for your games? Only game names are sent, to fetch images. No accounts or tracking.\n\n" +
                    "You can change this any time in Cover art settings.",
            )
        },
        confirmButton = { TextButton(onClick = { onAnswer(true) }) { Text("Yes, download covers") } },
        dismissButton = { TextButton(onClick = { onAnswer(false) }) { Text("No thanks") } },
    )
}

/** Settings > Cover art: the download switch, a manual refresh and the cache. */
@Composable
fun CoverSettingsDialog(
    downloadEnabled: Boolean,
    onDownloadChange: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onClearCache: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cover art") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingSwitch(
                    "Download cover art",
                    "Box art from the libretro-thumbnails collection. Only game names are sent (to GitHub's servers), to fetch images. Downloads in the background on Wi-Fi.",
                    downloadEnabled,
                    onDownloadChange,
                )
                Text(
                    "Pictures in your game folders are always used: name them like the game (e.g. \"My Game.png\") and keep them next to it or in a \"covers\" folder. Long-press a game to pick your own cover.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider()
                OutlinedButton(onClick = { onRefresh(); onDismiss() }, modifier = Modifier.fillMaxWidth()) { Text("Refresh covers") }
                OutlinedButton(onClick = { onClearCache(); onDismiss() }, modifier = Modifier.fillMaxWidth()) { Text("Clear cover cache") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
