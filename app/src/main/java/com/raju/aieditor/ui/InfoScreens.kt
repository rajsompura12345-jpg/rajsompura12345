package com.raju.aieditor.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private const val RELEASES_PAGE =
    "https://github.com/rajsompura12345-jpg/rajsompura12345/releases/latest"

private val working = listOf(
    "Add several videos to one timeline",
    "Split, trim, copy, delete and reorder clips",
    "Undo and redo",
    "Project is saved automatically",
    "9:16, 16:9, 1:1 and 4:5, fit or crop",
    "Text in Hindi or English: 10 templates, 10 fonts, 9 styles and colours",
    "Text animations (in, out, repeating); drag, pinch and turn text on the video",
    "Background music with volume; video sound can be lowered or muted",
    "Transitions: fade black, flash white, zoom, slide",
    "Export to the gallery in 1080p, or 4K if the device can",
)

private val notBuilt = listOf(
    "Video or photo overlay tracks",
    "Stickers, curved text and text-to-speech",
    "Cross dissolve (two clips blending into each other)",
    "Motion blur, speed ramp, shake, glitch",
    "Keyframes, masking and tracking",
    "Green screen and background removal",
    "Hindi and English auto captions",
    "Sound effects and automatic beat sync",
    "Media library with folders, tags, search, favourites",
    "Reference video style matching",
    "AI one-click edit and prompt editing",
)

@Composable
fun FeaturesScreen() {
    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { Text("Working now", color = Color.White, style = MaterialTheme.typography.titleMedium) }
        items(working) { FeatureRow(it, true) }
        item { Text("Not built yet", color = Color.White, style = MaterialTheme.typography.titleMedium) }
        items(notBuilt) { FeatureRow(it, false) }
        item {
            Text(
                "Text fonts are from Google Fonts (SIL Open Font License).",
                color = Color.Gray, style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun FeatureRow(label: String, done: Boolean) {
    Surface(color = Panel, shape = RoundedCornerShape(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (done) Icons.Default.CheckCircle else Icons.Default.Schedule,
                contentDescription = if (done) "Working" else "Not built",
                tint = if (done) Accent else Color.Gray
            )
            Spacer(Modifier.width(10.dp))
            Text(label)
        }
    }
}

@Composable
fun UpdatesScreen() {
    val context = LocalContext.current
    val version = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Installed version $version", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Text(
            "The button opens the download page in your browser. Download the newest .apk " +
                "and open it to install over this app.",
            color = Color.Gray
        )
        Button(onClick = {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_PAGE)))
            }
        }) { Text("Open download page") }
    }
}
