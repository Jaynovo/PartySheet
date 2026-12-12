package com.dndapp

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import com.dndapp.core.addItem
import com.dndapp.ui.ReceivedFileDialog
import com.dndapp.ui.RestoreDialog
import com.dndapp.ui.RestoreResultDialog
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
import com.dndapp.data.BackupSharing
import com.dndapp.data.CharacterViewModel
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import com.dndapp.ui.CharacterListScreen
import com.dndapp.ui.CharacterSheetScreen
import com.dndapp.ui.CustomContentScreen
import com.dndapp.ui.LevelUpScreen
import com.dndapp.ui.SettingsScreen
import com.dndapp.ui.EditCharacterScreen
import com.dndapp.ui.PartySheetTheme

class MainActivity : ComponentActivity() {
    private val vm: CharacterViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleFile(intent)
        enableEdgeToEdge()
        setContent {
            val themeMode by vm.themeMode.collectAsStateWithLifecycle()
            PartySheetTheme(themeMode) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    App(vm)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleFile(intent)
    }

    /** A pack file opened with, or shared to, Party Sheet from another app. */
    private fun handleFile(intent: Intent?) {
        val uri: Uri? = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        }
        if (uri != null) vm.receiveFile(uri)
    }
}

/**
 * Routes: "list", "new", "settings", "custom", "sheet/<id>", "edit/<id>", "levelup/<id>".
 * Kept as a string so it survives rotation.
 */
@Composable
private fun App(vm: CharacterViewModel = viewModel()) {
    val received by vm.received.collectAsStateWithLifecycle()
    val characters by vm.characters.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val compendium by vm.compendium.collectAsStateWithLifecycle()
    val customPack by vm.customPack.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val pendingRestore by vm.pendingRestore.collectAsStateWithLifecycle()
    var route by rememberSaveable { mutableStateOf("list") }
    var restoreMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (!loaded) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    fun parentOf(r: String): String = when {
        r.startsWith("edit/") -> "sheet/" + r.removePrefix("edit/")
        r.startsWith("levelup/") -> "sheet/" + r.removePrefix("levelup/")
        r == "custom" -> "settings"
        else -> "list"
    }
    BackHandler(enabled = route != "list") { route = parentOf(route) }

    received?.let { file ->
        ReceivedFileDialog(
            message = file.message,
            pack = file.pack,
            characters = characters,
            onGive = { character, items ->
                vm.update(character.id) { c -> items.fold(c) { acc, item -> acc.addItem(item) } }
                vm.clearReceived()
                route = "sheet/${character.id}"
            },
            onDismiss = vm::clearReceived,
        )
    }

    pendingRestore?.let { pending ->
        RestoreDialog(
            pending = pending,
            onRestore = { choice -> vm.confirmRestore(choice) { msg -> restoreMessage = msg } },
            onCancel = vm::cancelRestore,
        )
    }
    restoreMessage?.let { msg -> RestoreResultDialog(msg, onDismiss = { restoreMessage = null }) }

    when {
        route == "list" -> CharacterListScreen(
            characters = characters,
            onOpen = { route = "sheet/$it" },
            onNew = { route = "new" },
            onDelete = vm::delete,
            onShare = { c ->
                vm.characterBackupText(c.id)?.let { text ->
                    BackupSharing.share(context, text, BackupSharing.characterFileName(c.name), "Send ${c.name}")
                }
            },
            onOpenSettings = { route = "settings" },
        )

        route == "settings" -> SettingsScreen(
            compendium = compendium,
            themeMode = themeMode,
            onThemeMode = vm::setThemeMode,
            onImport = vm::importPack,
            onRemove = vm::removePack,
            onOpenCustom = { route = "custom" },
            onSaveBackup = vm::saveBackupTo,
            onShareBackup = {
                scope.launch {
                    BackupSharing.share(context, vm.fullBackupText(), BackupSharing.fullBackupName(), "Party Sheet backup")
                }
            },
            onRestore = vm::openBackup,
            onBack = { route = "list" },
        )

        route == "custom" -> CustomContentScreen(
            compendium = compendium,
            custom = customPack,
            onSave = vm::saveCustomPack,
            onBack = { route = "settings" },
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

        route.startsWith("levelup/") -> {
            val c = characters.find { it.id == route.removePrefix("levelup/") }
            if (c == null) {
                LaunchedEffect(Unit) { route = "list" }
            } else {
                LevelUpScreen(
                    character = c,
                    compendium = compendium,
                    onDone = { updated -> vm.upsert(updated); route = "sheet/${c.id}" },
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
                    onImport = vm::importPackThen,
                    onEdit = { route = "edit/${c.id}" },
                    onLevelUp = { route = "levelup/${c.id}" },
                    onBack = { route = "list" },
                )
            }
        }
    }
}
