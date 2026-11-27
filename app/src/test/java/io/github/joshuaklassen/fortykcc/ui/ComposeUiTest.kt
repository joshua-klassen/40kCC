package io.github.joshuaklassen.fortykcc.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joshuaklassen.fortykcc.TestData
import io.github.joshuaklassen.fortykcc.domain.logic.Field
import io.github.joshuaklassen.fortykcc.domain.logic.FieldError
import io.github.joshuaklassen.fortykcc.domain.logic.LiveRoundCalculator
import io.github.joshuaklassen.fortykcc.ui.adaptive.rememberListDetailState
import io.github.joshuaklassen.fortykcc.ui.feature.common.FormStatus
import io.github.joshuaklassen.fortykcc.ui.feature.games.GamesContent
import io.github.joshuaklassen.fortykcc.ui.feature.games.GamesUiState
import io.github.joshuaklassen.fortykcc.ui.feature.games.PredictionPickerDialog
import io.github.joshuaklassen.fortykcc.ui.feature.liveround.LiveRoundContent
import io.github.joshuaklassen.fortykcc.ui.feature.liveround.LiveRoundUiState
import io.github.joshuaklassen.fortykcc.ui.feature.roster.PlayerEditContent
import io.github.joshuaklassen.fortykcc.ui.feature.roster.PlayerEditUiState
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class ComposeUiTest {
    @get:Rule val compose = createComposeRule()

    private fun liveState() = LiveRoundUiState(
        loading = false,
        tournaments = TestData.tournaments,
        tournament = TestData.tournament,
        round = TestData.round1,
        games = TestData.liveGames,
        predictions = TestData.predictions,
        projection = LiveRoundCalculator.project(TestData.liveGames),
    )

    @Test
    fun liveRoundWithoutEventsOffersAWayForward() {
        var openedEvents = false
        compose.setContent {
            FortyKccTheme {
                LiveRoundContent(
                    state = LiveRoundUiState(loading = false),
                    onSelect = { _, _ -> }, onChangePrediction = { _, _ -> }, onEnterResult = {},
                    onAddGame = {}, onOpenEvents = { openedEvents = true }, onOpenSettings = {},
                )
            }
        }
        compose.onNodeWithText("Nothing to follow yet").assertIsDisplayed()
        compose.onNodeWithText("Go to Events").performClick()
        assertTrue(openedEvents)
    }

    @Test
    fun liveRoundShowsProjectionWithTextStatusNotJustColour() {
        compose.setContent {
            FortyKccTheme {
                LiveRoundContent(
                    state = liveState(),
                    onSelect = { _, _ -> }, onChangePrediction = { _, _ -> }, onEnterResult = {},
                    onAddGame = {}, onOpenEvents = {}, onOpenSettings = {},
                )
            }
        }
        // Low 44 is losing; the tile announces value and status together.
        compose.onNodeWithContentDescription("Low 44, Losing").assertExists()
        compose.onNodeWithContentDescription("High 55, Contested").assertExists()
        compose.onNodeWithText("Lose at 44 or less · Win at 56 or more (of 100)").assertExists()
    }

    @Test
    fun liveRoundPredictionChangeReportsTheChosenBand() {
        var changed: Pair<Long, Long>? = null
        compose.setContent {
            FortyKccTheme {
                LiveRoundContent(
                    state = liveState().copy(games = TestData.liveGames.drop(2)),
                    onSelect = { _, _ -> }, onChangePrediction = { g, p -> changed = g to p }, onEnterResult = {},
                    onAddGame = {}, onOpenEvents = {}, onOpenSettings = {},
                )
            }
        }
        compose.onNodeWithText("Casey vs Opponent 3").assertExists()
        // Open the first in-progress game's prediction picker and pick "Advantage".
        compose.onAllNodesWithTextFirst("Change prediction").performClick()
        compose.onNodeWithText("Advantage (12–15)").performClick()
        assertEquals(3L to TestData.advantage.id, changed)
    }

    @Test
    fun predictionPickerMarksTheCurrentBand() {
        var selected: Long? = null
        compose.setContent {
            FortyKccTheme {
                PredictionPickerDialog(TestData.predictions, currentId = TestData.close.id, onSelect = { selected = it.id }, onDismiss = {})
            }
        }
        compose.onNodeWithText("Guaranteed (16–20)").performClick()
        assertEquals(TestData.guaranteed.id, selected)
    }

    @Test
    fun playerFormShowsFieldErrors() {
        compose.setContent {
            FortyKccTheme {
                PlayerEditContent(
                    state = PlayerEditUiState(status = FormStatus.EDITING, errors = mapOf(Field.NAME to FieldError.NAME_REQUIRED)),
                    onClose = {}, onSave = {}, onUpdate = {}, onToggleTeam = {},
                )
            }
        }
        compose.onNodeWithText("Enter a name").assertIsDisplayed()
        compose.onNodeWithText("New player").assertIsDisplayed()
    }

    @Test
    fun compactGamesListOpensTheDetailPane() {
        val state = GamesUiState(
            loading = false,
            games = TestData.liveGames,
            tournaments = listOf(TestData.tournament),
            predictions = TestData.predictions,
            canAddGames = true,
        )
        compose.setContent {
            FortyKccTheme {
                GamesContent(
                    state = state,
                    listDetail = rememberListDetailState(),
                    onNew = {}, onFilter = {}, onEdit = {}, onDelete = {}, onChangePrediction = { _, _ -> },
                    onEditOutcome = {}, onClearOutcome = {}, onOpenHistory = {},
                )
            }
        }
        compose.onNodeWithText("Blair vs Opponent 2").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Pairing").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").assertIsDisplayed()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextFirst(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text))[0]
}
