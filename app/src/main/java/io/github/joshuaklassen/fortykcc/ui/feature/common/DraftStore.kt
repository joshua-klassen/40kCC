package io.github.joshuaklassen.fortykcc.ui.feature.common

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * Holds a form's draft in memory and mirrors it into [SavedStateHandle] as JSON, so the form
 * keeps its edits across rotation, resizing, fold changes and process death.
 *
 * The draft is initialised exactly once: from the saved state if present, otherwise by [load]
 * via [initialize]. It is never reset from the database again, which is what fixes the old
 * "dropdown snaps back" bug.
 */
class DraftStore<T : Any>(
    private val handle: SavedStateHandle,
    private val serializer: KSerializer<T>,
    private val key: String = "draft",
) {
    private val _draft = MutableStateFlow(handle.get<String>(key)?.let { json.decodeFromString(serializer, it) })
    val draft: StateFlow<T?> = _draft.asStateFlow()

    val isInitialized: Boolean get() = _draft.value != null

    fun initialize(value: T) {
        if (_draft.value == null) set(value)
    }

    fun update(transform: (T) -> T) {
        _draft.value?.let { set(transform(it)) }
    }

    private fun set(value: T) {
        _draft.value = value
        handle[key] = json.encodeToString(serializer, value)
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
