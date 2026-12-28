package io.github.fabiannxt.bandplan.data

import kotlinx.serialization.Serializable

/*
 * Klang einer Spur im Mischpult (gewünscht 28.12.2026). Nur Einstellungen: Die Aufnahme bleibt unverändert, jedes
 * Werkzeug lässt sich einzeln an- und ausschalten und behält dabei seine Werte.
 */

/** Tiefen-Filter: alles unter [hz] weg (Brummen, Trittschall) */
@Serializable
data class LowCutFx(val on: Boolean = false, val hz: Float = 90f)

/** Hintergrund absenken: solange die Aufnahme leiser als [limit] dB ist, um [cut] dB leiser machen */
@Serializable
data class GateFx(val on: Boolean = false, val limit: Float = -45f, val cut: Float = 12f)

/** Übersprechen mindern: was eigentlich zu den anderen Spuren gehört, leiser machen; [amount] 0..1 */
@Serializable
data class BleedFx(val on: Boolean = false, val amount: Float = 0.6f)

/** Klangregler in dB */
@Serializable
data class EqFx(val on: Boolean = false, val low: Float = 0f, val mid: Float = 0f, val high: Float = 0f)

/** Gleichmäßiger (Kompressor): ab [limit] dB wird Lauteres im Verhältnis [ratio]:1 zurückgenommen */
@Serializable
data class CompFx(val on: Boolean = false, val limit: Float = -20f, val ratio: Float = 3f)

@Serializable
data class TrackFx(
    val lowCut: LowCutFx = LowCutFx(),
    val gate: GateFx = GateFx(),
    val bleed: BleedFx = BleedFx(),
    val eq: EqFx = EqFx(),
    val comp: CompFx = CompFx(),
) {
    /** Wie viele Werkzeuge an sind */
    val active: Int get() = listOf(lowCut.on, gate.on, bleed.on, eq.on, comp.on).count { it }
}
