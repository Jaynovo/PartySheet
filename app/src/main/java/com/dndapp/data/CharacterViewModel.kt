package com.dndapp.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.dndapp.core.Character
import com.dndapp.core.Compendium
import com.dndapp.core.ContentPack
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
                val pack = content.importPack(uri)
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
