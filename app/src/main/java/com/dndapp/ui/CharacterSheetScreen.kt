package com.dndapp.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dndapp.core.Character
import com.dndapp.core.Compendium
import com.dndapp.core.ContentPack
import android.net.Uri
import kotlinx.coroutines.launch

private val TABS = listOf("HP", "Stats", "Items", "Spells", "Features")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharacterSheetScreen(
    character: Character,
    compendium: Compendium,
    onUpdate: ((Character) -> Character) -> Unit,
    onImport: (Uri, (String, ContentPack?) -> Unit) -> Unit,
    onEdit: () -> Unit,
    onLevelUp: () -> Unit,
    onBack: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var diceTray by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    // One line each, so a long name or subclass doesn't push the actions off screen.
                    // The subclass is left out here; it's on the Features tab.
                    Column {
                        Text(character.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "Level ${character.level} " + if (character.classes.size == 1) character.primaryClass.name
                            else character.classes.joinToString(" / ") { "${it.name} ${it.level}" },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = { diceTray = true }) { Text("d20") }
                    if (character.level < 20) {
                        IconButton(onClick = onLevelUp) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Level up")
                        }
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit character")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Scrollable so every label fits on one line on narrow phones ("Features" used to wrap).
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                TABS.forEachIndexed { i, title ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title, maxLines = 1, softWrap = false) })
                }
            }
            when (tab) {
                0 -> HpTab(character, onUpdate, showMessage)
                1 -> StatsTab(character, onUpdate)
                2 -> ItemsTab(character, compendium, onUpdate, onImport, showMessage)
                3 -> SpellsTab(character, compendium, onUpdate, showMessage)
                else -> FeaturesTab(character, compendium, onUpdate)
            }
        }
    }

    if (diceTray) DiceTrayDialog(onDismiss = { diceTray = false })
}
