package io.github.joshuaklassen.fortykcc

import android.os.Bundle
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.KeyboardShortcutInfo
import android.view.Menu
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.joshuaklassen.fortykcc.data.prefs.UserPreferences
import io.github.joshuaklassen.fortykcc.data.prefs.UserPreferencesRepository
import io.github.joshuaklassen.fortykcc.ui.UserMessageBus
import io.github.joshuaklassen.fortykcc.ui.navigation.FortyKccApp
import io.github.joshuaklassen.fortykcc.ui.navigation.LocalShortcutRegistry
import io.github.joshuaklassen.fortykcc.ui.navigation.ShortcutRegistry
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var messageBus: UserMessageBus
    @Inject lateinit var preferencesRepository: UserPreferencesRepository

    private val shortcuts = ShortcutRegistry()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val preferences by preferencesRepository.preferences.collectAsStateWithLifecycle(UserPreferences())
            FortyKccTheme(dynamicColor = preferences.dynamicColor) {
                CompositionLocalProvider(LocalShortcutRegistry provides shortcuts) {
                    FortyKccApp(messageBus = messageBus)
                }
            }
        }
    }

    // Keys the UI did not consume end up here, so Ctrl+N works wherever focus is.
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.isCtrlPressed && keyCode == KeyEvent.KEYCODE_N && shortcuts.triggerNewItem()) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onProvideKeyboardShortcuts(data: MutableList<KeyboardShortcutGroup>, menu: Menu?, deviceId: Int) {
        data += KeyboardShortcutGroup(
            getString(R.string.app_name),
            listOf(
                KeyboardShortcutInfo(getString(R.string.shortcut_new_item), KeyEvent.KEYCODE_N, KeyEvent.META_CTRL_ON),
                KeyboardShortcutInfo(getString(R.string.shortcut_save), KeyEvent.KEYCODE_S, KeyEvent.META_CTRL_ON),
                KeyboardShortcutInfo(getString(R.string.shortcut_close), KeyEvent.KEYCODE_ESCAPE, 0),
            ),
        )
        super.onProvideKeyboardShortcuts(data, menu, deviceId)
    }
}
