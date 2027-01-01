package com.raju.aieditor.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.raju.aieditor.EditorViewModel
import com.raju.aieditor.ExportState
import com.raju.aieditor.edit.deviceCanEncode

@Composable
fun ExportDialogs(vm: EditorViewModel, choosing: Boolean, onChosen: () -> Unit) {
    val state = vm.export
    val context = LocalContext.current

    // Keep the screen on while the video is being made.
    val view = LocalView.current
    val busy = state is ExportState.Running || state is ExportState.Saving
    DisposableEffect(busy) {
        view.keepScreenOn = busy
        onDispose { view.keepScreenOn = false }
    }

    if (choosing && state is ExportState.Idle) {
        val ratio = vm.project.ratio
        var shortSide by remember { mutableIntStateOf(1080) }
        val can4k = remember(ratio) {
            val (w, h) = ratio.outputSize(2160)
            deviceCanEncode(w, h)
        }
        AlertDialog(
            onDismissRequest = onChosen,
            title = { Text("Export video") },
            text = {
                Column {
                    listOf(1080 to "1080p", 2160 to "4K").forEach { (side, name) ->
                        val enabled = side == 1080 || can4k
                        val (w, h) = ratio.outputSize(side)
                        Row(
                            Modifier.fillMaxWidth().selectable(
                                selected = shortSide == side,
                                enabled = enabled,
                                onClick = { shortSide = side }
                            ).padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = shortSide == side, onClick = null, enabled = enabled)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (enabled) "$name  ($w×$h)"
                                else "$name  (this device cannot encode it)"
                            )
                        }
                    }
                    Text("Keep the app open until it finishes.")
                }
            },
            confirmButton = {
                TextButton(onClick = { onChosen(); vm.startExport(shortSide) }) { Text("Start export") }
            },
            dismissButton = { TextButton(onClick = onChosen) { Text("Cancel") } }
        )
    }

    when (state) {
        is ExportState.Idle -> Unit
        is ExportState.Running -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Exporting ${state.percent}%") },
            text = {
                LinearProgressIndicator(
                    progress = { state.percent / 100f }, modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = { TextButton(onClick = { vm.cancelExport() }) { Text("Cancel export") } }
        )
        is ExportState.Saving -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Saving to gallery…") },
            confirmButton = {}
        )
        is ExportState.Done -> AlertDialog(
            onDismissRequest = { vm.closeExportResult() },
            title = { Text("Export complete") },
            text = { Text(state.message) },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW)
                                .setDataAndType(state.uri, "video/mp4")
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        )
                    }.onFailure { vm.message = "No video player app found" }
                }) { Text("Watch") }
            },
            dismissButton = { TextButton(onClick = { vm.closeExportResult() }) { Text("Close") } }
        )
        is ExportState.Failed -> AlertDialog(
            onDismissRequest = { vm.closeExportResult() },
            title = { Text("Export failed") },
            text = { Text(state.message) },
            confirmButton = { TextButton(onClick = { vm.closeExportResult() }) { Text("OK") } }
        )
    }
}
