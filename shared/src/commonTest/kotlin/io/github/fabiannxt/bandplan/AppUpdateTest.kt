package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.AppUpdate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppUpdateTest {
    private val apk = "https://github.com/fabiannxt/BandPlan/releases/download/v0.18.0/BandPlan-0.18.0.apk"

    @Test
    fun hoechstensEinmalProStunde() {
        val now = 1_790_000_000_000
        assertTrue(AppUpdate.due(0, now), "noch nie geprüft")
        assertFalse(AppUpdate.due(now - 59 * 60_000, now))
        assertTrue(AppUpdate.due(now - 60 * 60_000, now))
        assertTrue(AppUpdate.due(now + 5_000, now), "Uhr wurde zurückgestellt")
    }

    @Test
    fun gemerkteVersionNurSolangeSieNeuerIst() {
        assertEquals("0.18.0" to apk, AppUpdate.known("0.18.0", apk, "0.17.8"))
        assertNull(AppUpdate.known("0.18.0", apk, "0.18.0"), "schon aktualisiert")
        assertNull(AppUpdate.known("", "", "0.17.8"))
        // Fremde Adresse (z. B. aus einer veränderten Sicherung) wird nie geöffnet
        assertEquals(AppUpdate.PAGE, AppUpdate.known("0.18.0", "https://example.org/x.apk", "0.17.8")?.second)
    }
}
