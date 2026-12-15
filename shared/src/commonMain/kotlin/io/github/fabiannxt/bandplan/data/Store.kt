package io.github.fabiannxt.bandplan.data

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json

/** Alle Daten der App in einer Datei im privaten App-Ordner ([path]). */
class Store(private val path: String) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = SynchronizedObject()
    private val state = MutableStateFlow(load())
    val data: StateFlow<AppData> = state

    fun update(change: (AppData) -> AppData) = synchronized(lock) {
        val new = change(state.value)
        if (new == state.value) return@synchronized
        state.value = new
        save(new)
    }

    /** Sicherung ohne Zugangsdaten zu Spotify/Tidal (die sollen nicht in Dateien landen). */
    fun export(): String =
        json.encodeToString(AppData.serializer(), state.value.copy(music = emptyMap(), pendingAuth = null))

    /** Ersetzt alle Daten durch eine Sicherung. false, wenn die Datei nicht passt. */
    fun import(text: String): Boolean {
        val loaded = runCatching { json.decodeFromString(AppData.serializer(), text) }.getOrNull()
            ?: return false
        update { loaded }
        return true
    }

    private fun load(): AppData {
        val text = LocalFiles.readText(path) ?: return AppData()
        return try {
            json.decodeFromString(AppData.serializer(), text)
        } catch (e: Exception) {
            // Kaputte Datei nicht überschreiben, sondern beiseitelegen
            LocalFiles.rename(path, "$path.kaputt")
            AppData()
        }
    }

    private fun save(d: AppData) = LocalFiles.writeText(path, json.encodeToString(AppData.serializer(), d))
}
