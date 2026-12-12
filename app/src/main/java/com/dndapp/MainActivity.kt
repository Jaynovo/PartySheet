package com.dndapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dndapp.data.CharacterViewModel
import com.dndapp.ui.CharacterListScreen
import com.dndapp.ui.CharacterSheetScreen
import com.dndapp.ui.ContentScreen
import com.dndapp.ui.EditCharacterScreen
import com.dndapp.ui.PartySheetTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PartySheetTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    App()
                }
            }
        }
    }
}

/**
 * Routes: "list", "new", "content", "sheet/<id>", "edit/<id>".
 * Kept as a string so it survives rotation.
 */
@Composable
private fun App(vm: CharacterViewModel = viewModel()) {
    val characters by vm.characters.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val compendium by vm.compendium.collectAsStateWithLifecycle()
    var route by rememberSaveable { mutableStateOf("list") }

    if (!loaded) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    fun parentOf(r: String): String = when {
        r.startsWith("edit/") -> "sheet/" + r.removePrefix("edit/")
        else -> "list"
    }
    BackHandler(enabled = route != "list") { route = parentOf(route) }

    when {
        route == "list" -> CharacterListScreen(
            characters = characters,
            onOpen = { route = "sheet/$it" },
            onNew = { route = "new" },
            onDelete = vm::delete,
            onOpenContent = { route = "content" },
        )

        route == "content" -> ContentScreen(
            compendium = compendium,
            onImport = vm::importPack,
            onRemove = vm::removePack,
            onBack = { route = "list" },
        )

        route == "new" -> EditCharacterScreen(
            initial = null,
            compendium = compendium,
            onSave = { vm.upsert(it); route = "sheet/${it.id}" },
            onCancel = { route = "list" },
        )

        route.startsWith("edit/") -> {
            val c = characters.find { it.id == route.removePrefix("edit/") }
            if (c == null) {
                LaunchedEffect(Unit) { route = "list" }
            } else {
                EditCharacterScreen(
                    initial = c,
                    compendium = compendium,
                    onSave = { vm.upsert(it); route = "sheet/${it.id}" },
                    onCancel = { route = "sheet/${c.id}" },
                )
            }
        }

        route.startsWith("sheet/") -> {
            val c = characters.find { it.id == route.removePrefix("sheet/") }
            if (c == null) {
                LaunchedEffect(Unit) { route = "list" }
            } else {
                CharacterSheetScreen(
                    character = c,
                    compendium = compendium,
                    onUpdate = { transform -> vm.update(c.id, transform) },
                    onEdit = { route = "edit/${c.id}" },
                    onBack = { route = "list" },
                )
            }
        }
    }
}
