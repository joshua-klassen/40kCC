package io.github.joshuaklassen.fortykcc

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Smoke test on a real device: the app starts and every top-level destination opens without crashing. */
@RunWith(AndroidJUnit4::class)
class MainActivityLaunchTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun everyTopLevelDestinationOpens() {
        listOf("Games", "Events", "Roster", "Reference", "Live").forEach { label ->
            compose.onAllNodesWithText(label).onFirst().performClick()
            compose.waitForIdle()
        }
    }
}
