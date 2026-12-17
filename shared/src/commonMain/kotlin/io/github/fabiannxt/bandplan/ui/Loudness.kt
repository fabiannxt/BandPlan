package io.github.fabiannxt.bandplan.ui

import io.github.fabiannxt.bandplan.data.LocalFiles

/**
 * Mischpult: Ist auf einer Spur gerade wirklich etwas zu hören? (gewünscht 17.12.2026)
 * Ableton-Exporte laufen über den ganzen Song, haben aber oft lange Stellen ohne Ton.
 * Dafür wird der Lautstärkeverlauf (je 100 ms) einmal aus der Datei berechnet und daneben
 * gemerkt (`…pegel`), ganz ohne Mikrofon.
 */
object Loudness {
    /** Unter diesem Spitzenwert gilt eine Stelle als still (etwa −40 dB). */
    const val SILENT = 0.01f

    fun envelope(path: String): FloatArray? {
        val cache = "$path.pegel"
        LocalFiles.readBytes(cache)?.let { b -> if (b.isNotEmpty()) return FloatArray(b.size) { (b[it].toInt() and 0xff) / 255f } }
        val env = audioEnvelope(path) ?: return null
        // Wurzel-Skala, damit leise Stellen in einem Byte nicht verloren gehen
        val bytes = ByteArray(env.size) { (kotlin.math.sqrt(env[it].coerceIn(0f, 1f)) * 255).toInt().toByte() }
        runCatching { LocalFiles.writeAtomic(cache, bytes) }
        return FloatArray(bytes.size) { (bytes[it].toInt() and 0xff) / 255f }
    }

    /** Wert (Wurzel-Skala 0..1) an Stelle [ms]; null = unbekannt. */
    fun at(env: FloatArray?, ms: Long): Float? = env?.getOrNull((ms / 100).toInt())

    /** Still? (in Wurzel-Skala: sqrt(0,01) = 0,1) */
    fun silent(level: Float?) = level != null && level < 0.1f
}
