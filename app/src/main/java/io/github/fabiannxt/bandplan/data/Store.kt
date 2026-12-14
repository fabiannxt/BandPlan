package io.github.fabiannxt.bandplan.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import java.io.File

/** Alle Daten der App in einer Datei im privaten App-Ordner. */
class Store(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val state = MutableStateFlow(load())
    val data: StateFlow<AppData> = state

    @Synchronized
    fun update(change: (AppData) -> AppData) {
        val new = change(state.value)
        if (new == state.value) return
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
        if (!file.exists()) return AppData()
        return try {
            json.decodeFromString(AppData.serializer(), file.readText())
        } catch (e: Exception) {
            // Kaputte Datei nicht überschreiben, sondern beiseitelegen
            file.renameTo(File(file.path + ".kaputt"))
            AppData()
        }
    }

    private fun save(d: AppData) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(json.encodeToString(AppData.serializer(), d))
        tmp.renameTo(file)
    }
}
