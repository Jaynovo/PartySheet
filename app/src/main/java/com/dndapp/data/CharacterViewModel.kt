package com.dndapp.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dndapp.core.Character
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CharacterViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = CharacterRepository(app)
    private val saveLock = Mutex()

    private val _characters = MutableStateFlow<List<Character>>(emptyList())
    val characters: StateFlow<List<Character>> = _characters.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    init {
        viewModelScope.launch {
            _characters.value = repository.load()
            _loaded.value = true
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
