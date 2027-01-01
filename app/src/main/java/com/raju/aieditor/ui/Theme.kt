package com.raju.aieditor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Background = Color(0xFF0A0D14)
val Panel = Color(0xFF171D29)
val Accent = Color(0xFF9B83FF)

@Composable
fun RajuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(primary = Accent, background = Background, surface = Panel),
        content = content
    )
}
