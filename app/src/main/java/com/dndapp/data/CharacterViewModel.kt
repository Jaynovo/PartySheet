package com.dndapp.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.dndapp.core.Backup
import com.dndapp.core.BackupCodec
import com.dndapp.core.Character
import com.dndapp.core.ConflictChoice
import com.dndapp.core.IncomingCharacter
import com.dndapp.core.Compendium
import com.dndapp.core.ContentPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CharacterViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = CharacterRepository(app)
    private val content = ContentRepository(app)
    private val saveLock = Mutex()
    private val settings = SettingsRepository(app)

    private val _themeMode = MutableStateFlow(settings.themeMode)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        settings.themeMode = mode
        _themeMode.value = mode
    }

    private val _characters = MutableStateFlow<List<Character>>(emptyList())
    val characters: StateFlow<List<Character>> = _characters.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    /** Spells, features, species, backgrounds and feats from every loaded pack. */
    private val _compendium = MutableStateFlow(Compendium(emptyList()))
    val compendium: StateFlow<Compendium> = _compendium.asStateFlow()

    /** The player's own custom content pack (empty until they make something). */
    val customPack: StateFlow<ContentPack> = _compendium
        .map { comp -> comp.packs.firstOrNull { it.id == ContentRepository.CUSTOM_ID } ?: emptyCustomPack() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyCustomPack())

    private fun emptyCustomPack() = ContentPack(id = ContentRepository.CUSTOM_ID, name = ContentRepository.CUSTOM_NAME)

    fun saveCustomPack(pack: ContentPack) {
        viewModelScope.launch {
            content.saveCustom(pack)
            _compendium.value = Compendium(content.loadAll())
        }
    }

    init {
        viewModelScope.launch {
            _compendium.value = Compendium(content.loadAll())
            _characters.value = repository.load()
            _loaded.value = true
        }
    }

    /** Imports a content pack file. [onResult] gets a message to show the player. */
    fun importPack(uri: Uri, onResult: (String) -> Unit) = importPackThen(uri) { msg, _ -> onResult(msg) }

    /** Imports a content pack file; [onResult] also gets the pack, or null if it failed. */
    fun importPackThen(uri: Uri, onResult: (String, ContentPack?) -> Unit) {
        viewModelScope.launch {
            try {
                val text = content.readText(uri)
                // A backup picked from "Import pack" opens the restore dialog instead.
                if (BackupCodec.isBackup(text)) {
                    openBackupText(text) { msg -> onResult(msg, null) }
                    return@launch
                }
                val pack = content.importPackText(text)
                _compendium.value = Compendium(content.loadAll())
                onResult("Imported ${pack.name}: ${pack.summary()}.", pack)
            } catch (e: Exception) {
                onResult(e.message ?: "Import failed.", null)
            }
        }
    }

    /** A file opened with or shared to the app from another app (chat, Files, email). */
    data class ReceivedFile(val message: String, val pack: ContentPack?)

    private val _received = MutableStateFlow<ReceivedFile?>(null)
    val received: StateFlow<ReceivedFile?> = _received.asStateFlow()

    /** A pack is imported; a backup opens the restore dialog instead. */
    fun receiveFile(uri: Uri) = importPackThen(uri) { msg, pack -> _received.value = ReceivedFile(msg, pack) }

    fun clearReceived() {
        _received.value = null
    }

    fun removePack(id: String) {
        viewModelScope.launch {
            content.remove(id)
            _compendium.value = Compendium(content.loadAll())
        }
    }

    // ---- Backup and restore ----

    /** Everything on the phone: all characters, imported packs and custom content. */
    suspend fun fullBackupText(): String {
        val backup = Backup(createdAt = System.currentTimeMillis(), characters = _characters.value, packs = content.backupPacks())
        return withContext(Dispatchers.Default) { BackupCodec.encode(backup) }
    }

    /** One character, for moving it to another phone or sending it to the DM. */
    fun characterBackupText(id: String): String? = _characters.value.find { it.id == id }?.let {
        BackupCodec.encode(Backup(createdAt = System.currentTimeMillis(), characters = listOf(it)))
    }

    /** Writes a full backup to a file the player picked (Save to device, Drive, etc.). */
    fun saveBackupTo(uri: Uri, onResult: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val text = fullBackupText()
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "w")?.use {
                        it.write(text.toByteArray(Charsets.UTF_8))
                    } ?: error("Couldn't write to that file.")
                }
                val n = _characters.value.size
                onResult("Backed up ${if (n == 1) "1 character" else "$n characters"}.")
            } catch (e: Exception) {
                onResult(e.message ?: "Backup failed.")
            }
        }
    }

    /** A backup the player opened, waiting for them to confirm the restore. */
    data class PendingRestore(val backup: Backup, val incoming: List<IncomingCharacter>, val newPacks: Int)

    private val _pendingRestore = MutableStateFlow<PendingRestore?>(null)
    val pendingRestore: StateFlow<PendingRestore?> = _pendingRestore.asStateFlow()

    /** Reads a backup file the player picked. Shows the restore dialog, or calls [onError]. */
    fun openBackup(uri: Uri, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                openBackupText(content.readText(uri), onError)
            } catch (e: Exception) {
                onError(e.message ?: "Couldn't open that file.")
            }
        }
    }

    private suspend fun openBackupText(text: String, onError: (String) -> Unit) {
        val backup = try {
            withContext(Dispatchers.Default) { BackupCodec.decode(text) }
        } catch (e: IllegalArgumentException) {
            onError(e.message ?: "That file isn't a Party Sheet backup."); return
        } catch (e: Exception) {
            onError("That file isn't a Party Sheet backup."); return
        }
        val newPacks = BackupCodec.packsToRestore(content.loadAll(), backup, ContentRepository.BUNDLED_ID, ContentRepository.CUSTOM_ID, "x").size
        _pendingRestore.value = PendingRestore(backup, BackupCodec.plan(_characters.value, backup), newPacks)
    }

    fun cancelRestore() {
        _pendingRestore.value = null
    }

    /** Restores the pending backup. [onResult] gets a summary to show the player. */
    fun confirmRestore(choice: ConflictChoice, onResult: (String) -> Unit) {
        val pending = _pendingRestore.value ?: return
        _pendingRestore.value = null
        viewModelScope.launch {
            val stamp = System.currentTimeMillis().toString(36)
            val packs = BackupCodec.packsToRestore(
                content.loadAll(), pending.backup, ContentRepository.BUNDLED_ID, ContentRepository.CUSTOM_ID, stamp,
            )
            val packsAdded = content.restorePacks(packs)
            if (packsAdded > 0) _compendium.value = Compendium(content.loadAll())
            var summary = ""
            mutate { list ->
                val result = BackupCodec.restore(list, pending.backup, choice)
                summary = BackupCodec.describe(result, packsAdded)
                result.characters
            }
            onResult(summary)
        }
    }

    fun upsert(character: Character) = mutate { list ->
        if (list.any { it.id == character.id }) list.map { if (it.id == character.id) character else it }
        else list + character
    }

    fun update(id: String, transform: (Character) -> Character) = mutate { list ->
        list.map { if (it.id == id) transform(it) else it }
    }

    fun delete(id: String) = mutate { list -> list.filterNot { it.id == id } }

    private fun mutate(change: (List<Character>) -> List<Character>) {
        _characters.update(change)
        viewModelScope.launch {
            // Always write the latest state, one write at a time.
            saveLock.withLock { repository.save(_characters.value) }
        }
    }
}
