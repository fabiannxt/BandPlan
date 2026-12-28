package io.github.fabiannxt.bandplan

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.ui.KeepScroll
import kotlin.test.Test
import kotlin.test.assertEquals

/** Seiten bleiben beim Vor- und Zurückgehen an ihrer Stelle; Formulare beginnen frisch. */
class KeepScrollTest {
    private data class Side(val name: String)

    @Test
    fun seitenMerkenSichDieStelle() {
        System.setProperty("java.awt.headless", "true")
        val stack = mutableStateListOf(Side("Liste"))
        var scroll: ScrollState? = null
        val scene = ImageComposeScene(200, 300, Density(1f)) {
            KeepScroll(stack, isForm = { it.name == "Formular" }) {
                androidx.compose.runtime.key(stack.last()) {
                    val s = rememberScrollState()
                    scroll = s
                    Column(Modifier.fillMaxSize().verticalScroll(s)) { Box(Modifier.height(2_000.dp)) }
                }
            }
        }
        var time = 0L
        fun draw() = repeat(3) {
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            time += 16_000_000
            scene.render(time)
        }
        fun go(name: String) { stack.add(Side(name)); draw() }
        fun back() { stack.removeAt(stack.lastIndex); draw() }
        fun scrollTo(v: Int) { scroll!!.dispatchRawDelta((v - scroll!!.value).toFloat()); draw() }
        try {
            draw()
            scrollTo(700)
            go("Song")
            assertEquals(0, scroll!!.value)
            scrollTo(300)
            back()
            assertEquals(700, scroll!!.value, "zurück zur Liste")
            go("Song")
            assertEquals(300, scroll!!.value, "wieder vor zum Song")
            back()
            go("Formular")
            scrollTo(200)
            back()
            go("Formular")
            assertEquals(0, scroll!!.value, "Formular beginnt oben")
        } finally {
            scene.close()
        }
    }
}
