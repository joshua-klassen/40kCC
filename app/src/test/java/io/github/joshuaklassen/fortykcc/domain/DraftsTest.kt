package io.github.joshuaklassen.fortykcc.domain

import io.github.joshuaklassen.fortykcc.domain.logic.Field
import io.github.joshuaklassen.fortykcc.domain.logic.FieldError
import io.github.joshuaklassen.fortykcc.domain.logic.GameDraft
import io.github.joshuaklassen.fortykcc.domain.logic.OutcomeDraft
import io.github.joshuaklassen.fortykcc.domain.logic.PlayerDraft
import io.github.joshuaklassen.fortykcc.domain.logic.RoundDraft
import io.github.joshuaklassen.fortykcc.domain.logic.TeamDraft
import io.github.joshuaklassen.fortykcc.domain.logic.TournamentDraft
import io.github.joshuaklassen.fortykcc.domain.model.Disposition
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DraftsTest {
    @Test
    fun `team needs a unique non-blank name`() {
        assertEquals(mapOf(Field.NAME to FieldError.NAME_REQUIRED), TeamDraft(name = "  ").validate())
        assertEquals(mapOf(Field.NAME to FieldError.NAME_TAKEN), TeamDraft(name = "A").validate(nameTaken = true))
        assertTrue(TeamDraft(name = "A").validate().isEmpty())
    }

    @Test
    fun `player needs a name and nothing else`() {
        assertEquals(setOf(Field.NAME), PlayerDraft().validate().keys)
        assertTrue(PlayerDraft(name = "Alex").validate().isEmpty())
    }

    @Test
    fun `tournament needs name, team and at least one round`() {
        assertEquals(setOf(Field.NAME, Field.TEAM, Field.ROUNDS), TournamentDraft().validate().keys)
        val valid = TournamentDraft(name = "GT", teamId = 1, rounds = listOf(RoundDraft(localKey = 1)))
        assertTrue(valid.validate().isEmpty())
    }

    @Test
    fun `game replaces the old zero sentinels with explicit errors`() {
        assertEquals(
            mapOf(
                Field.ROUND to FieldError.ROUND_REQUIRED,
                Field.PLAYER to FieldError.PLAYER_REQUIRED,
                Field.PLAYER_FACTION to FieldError.PLAYER_FACTION_REQUIRED,
                Field.OPPONENT_FACTION to FieldError.OPPONENT_FACTION_REQUIRED,
            ),
            GameDraft().validate(),
        )
        val valid = GameDraft(roundId = 1, playerId = 1, playerFactionKey = "Orks", opponentFactionKey = "Necrons")
        assertTrue(valid.validate().isEmpty())
    }

    @Test
    fun `outcome validates and previews team points`() {
        assertEquals(setOf(Field.PLAYER_SCORE, Field.OPPONENT_SCORE), OutcomeDraft().validate().keys)
        assertEquals(FieldError.SCORE_OUT_OF_RANGE, OutcomeDraft("500", "10").validate()[Field.PLAYER_SCORE])
        assertNull(OutcomeDraft("70", "").teamPoints())
        assertEquals(12 to 8, OutcomeDraft("72", "60").teamPoints())
        assertTrue(OutcomeDraft("72", "60").validate().isEmpty())
    }

    @Test
    fun `drafts round-trip through JSON for saved state`() {
        val draft = TournamentDraft(
            id = 4,
            name = "GT",
            date = LocalDate.of(2026, 3, 1),
            teamId = 2,
            rounds = listOf(RoundDraft(id = 9, localKey = 9, primaryMissionKey = "TakeAndHold")),
        )
        val json = Json.encodeToString(TournamentDraft.serializer(), draft)
        assertEquals(draft, Json.decodeFromString(TournamentDraft.serializer(), json))

        val game = GameDraft(
            roundId = 1,
            playerDetachments = listOf("Awakened Dynasty", "Hypercrypt Legion"),
            playerDisposition = Disposition.DISRUPTION,
            opponentDisposition = Disposition.TAKE_AND_HOLD,
        )
        assertEquals(game, Json.decodeFromString(GameDraft.serializer(), Json.encodeToString(GameDraft.serializer(), game)))
    }
}
