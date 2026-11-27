package io.github.joshuaklassen.fortykcc.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Hardware-keyboard shortcuts for tablets. The activity forwards Ctrl+N here, and whichever list
 * screen is showing registers what "new" means for it.
 */
class ShortcutRegistry {
    private var newItemHandler: (() -> Unit)? = null

    /** Returns true if a screen handled the shortcut. */
    fun triggerNewItem(): Boolean = newItemHandler?.let { it(); true } ?: false

    internal fun register(handler: () -> Unit): () -> Unit {
        newItemHandler = handler
        return { if (newItemHandler === handler) newItemHandler = null }
    }
}

val LocalShortcutRegistry = staticCompositionLocalOf { ShortcutRegistry() }

/** Makes Ctrl+N run [onNewItem] while this composable is on screen. */
@Composable
fun NewItemShortcut(onNewItem: () -> Unit) {
    val registry = LocalShortcutRegistry.current
    val current = rememberUpdatedState(onNewItem)
    DisposableEffect(registry) {
        val handler: () -> Unit = { current.value() }
        val unregister = registry.register(handler)
        onDispose { unregister() }
    }
}
