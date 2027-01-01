@file:OptIn(ExperimentalMaterial3Api::class)

package com.raju.aieditor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.raju.aieditor.ui.Background
import com.raju.aieditor.ui.EditorScreen
import com.raju.aieditor.ui.FeaturesScreen
import com.raju.aieditor.ui.Panel
import com.raju.aieditor.ui.RajuTheme
import com.raju.aieditor.ui.UpdatesScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { RajuApp() }
    }
}

@Composable
private fun RajuApp() {
    val vm: EditorViewModel = viewModel()
    var tab by rememberSaveable { mutableStateOf("Editor") }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }
    RajuTheme {
        Scaffold(
            containerColor = Background,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    listOf(
                        "Editor" to Icons.Default.Movie,
                        "Features" to Icons.Default.Checklist,
                        "Updates" to Icons.Default.SystemUpdate,
                    ).forEach { (name, icon) ->
                        NavigationBarItem(
                            selected = tab == name,
                            onClick = { tab = name },
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(name) }
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding)) {
                when (tab) {
                    "Editor" -> EditorScreen(vm)
                    "Features" -> FeaturesScreen()
                    else -> UpdatesScreen()
                }
            }
        }
    }
}
