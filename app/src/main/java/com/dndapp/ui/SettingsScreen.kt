package com.dndapp.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import android.net.Uri
import com.dndapp.core.Compendium
import com.dndapp.core.ContentPack
import com.dndapp.data.BackupSharing
import com.dndapp.data.ContentRepository
import com.dndapp.data.ThemeMode
import kotlinx.coroutines.launch

/** App settings: light/dark theme, custom content, and the loaded rules content packs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    compendium: Compendium,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    onImport: (Uri, (String) -> Unit) -> Unit,
    onRemove: (String) -> Unit,
    onOpenCustom: () -> Unit,
    onSaveBackup: (Uri, (String) -> Unit) -> Unit,
    onShareBackup: () -> Unit,
    onRestore: (Uri, (String) -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var toRemove by remember { mutableStateOf<ContentPack?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImport(uri) { msg -> scope.launch { snackbar.showSnackbar(msg) } }
    }

    val showMessage: (String) -> Unit = { msg -> scope.launch { snackbar.showSnackbar(msg) } }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) onSaveBackup(uri, showMessage)
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onRestore(uri, showMessage)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Import pack") },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Theme", style = MaterialTheme.typography.titleLarge)
            }
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { i, mode ->
                        SegmentedButton(
                            selected = themeMode == mode,
                            onClick = { onThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = i, count = ThemeMode.entries.size),
                        ) { Text(mode.label) }
                    }
                }
            }
            item {
                Text(
                    "System follows your phone's dark mode setting.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            item {
                Text("Backup", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Save every character, your imported content packs and your custom content to one file. " +
                                "Keep it somewhere off this phone (Google Drive, email it to yourself) so a lost or " +
                                "replaced phone doesn't mean a lost sheet.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { saveBackup.launch(BackupSharing.fullBackupName()) }) { Text("Save to file") }
                            OutlinedButton(onClick = onShareBackup) { Text("Share") }
                        }
                        Text(
                            "Restore adds the characters from a backup. You choose what happens to ones already here.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(
                            onClick = { restorePicker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                        ) { Text("Restore from backup") }
                    }
                }
            }
            item {
                Text("Custom content", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
            }
            item {
                Card(Modifier.fillMaxWidth().clickable(onClick = onOpenCustom)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Your classes, subclasses, species and backgrounds", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Make homebrew entries on this phone. They show up when you create or edit a character.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            item {
                Text("Rules content", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
            }
            item {
                Text(
                    "${compendium.classes.size} classes, ${compendium.spells.size} spells, ${compendium.classFeatures.size} class features, " +
                        "${compendium.subclasses.size} subclasses, ${compendium.species.size} species, " +
                        "${compendium.backgrounds.size} backgrounds and ${compendium.feats.size} feats loaded.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            item {
                Text(
                    "Import a content pack (.json) to add spells, subclasses and more. Later packs replace " +
                        "entries with the same name. See docs/content-packs.md in the project for the format.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            items(compendium.packs, key = { it.id }) { pack ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(pack.name, style = MaterialTheme.typography.titleMedium)
                                Text(pack.summary(), style = MaterialTheme.typography.bodySmall)
                            }
                            if (pack.id != ContentRepository.BUNDLED_ID) {
                                IconButton(onClick = { toRemove = pack }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Remove ${pack.name}")
                                }
                            }
                        }
                        if (pack.attribution.isNotBlank()) {
                            Text(pack.attribution, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    toRemove?.let { pack ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text("Remove ${pack.name}?") },
            text = { Text("Spells already on your characters stay. You can import the file again later.") },
            confirmButton = { TextButton(onClick = { onRemove(pack.id); toRemove = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text("Cancel") } },
        )
    }
}
