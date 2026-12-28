package io.github.fabiannxt.bandplan.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder

/**
 * Jede Seite merkt sich, wie weit man gescrollt hat (gewünscht 28.12.2026): beim Zurückgehen, beim erneuten Öffnen und
 * beim Wechsel der Reiter. Seiten mit Eingabefeldern ([isForm]) beginnen dagegen frisch, sobald man sie verlassen hat –
 * sonst stünden dort alte Eingaben.
 */
@Composable
internal fun <T : Any> KeepScroll(stack: List<T>, isForm: (T) -> Boolean, content: @Composable () -> Unit) {
    val holder = rememberSaveableStateHolder()
    // Nur eine Kennzahl: Seiten können Einladungen enthalten, die nicht im Zustand des Systems landen sollen
    fun key(page: T) = "${page::class.simpleName}-${page.hashCode()}"
    val forms = remember { mutableSetOf<String>() }
    val open = stack.map(::key).toSet()
    val top = stack.last()
    SideEffect {
        if (isForm(top)) forms += key(top)
        val gone = forms.filter { it !in open }
        gone.forEach { holder.removeState(it) }
        forms -= gone.toSet()
    }
    holder.SaveableStateProvider(key(top)) { content() }
}
