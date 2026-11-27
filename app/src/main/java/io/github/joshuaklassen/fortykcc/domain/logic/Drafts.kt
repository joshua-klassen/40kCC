package io.github.joshuaklassen.fortykcc.domain.logic

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import io.github.joshuaklassen.fortykcc.domain.model.Disposition
import java.time.LocalDate

/** Lets drafts be saved as JSON in a SavedStateHandle, so in-progress forms survive process death. */
object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

/** Validation problems a form can show next to a field. The UI maps each to a string. */
enum class FieldError {
    NAME_REQUIRED,
    NAME_TAKEN,
    TEAM_REQUIRED,
    ROUNDS_REQUIRED,
    ROUND_REQUIRED,
    PLAYER_REQUIRED,
    PLAYER_FACTION_REQUIRED,
    OPPONENT_FACTION_REQUIRED,
    SCORE_REQUIRED,
    SCORE_OUT_OF_RANGE,
}

enum class Field { NAME, TEAM, ROUNDS, ROUND, PLAYER, PLAYER_FACTION, OPPONENT_FACTION, PLAYER_SCORE, OPPONENT_SCORE }

typealias FieldErrors = Map<Field, FieldError>

@Serializable
data class TeamDraft(val id: Long = 0, val name: String = "") {
    fun validate(nameTaken: Boolean = false): FieldErrors = buildMap {
        if (name.isBlank()) put(Field.NAME, FieldError.NAME_REQUIRED)
        else if (nameTaken) put(Field.NAME, FieldError.NAME_TAKEN)
    }
}

@Serializable
data class PlayerDraft(
    val id: Long = 0,
    val name: String = "",
    val nickname: String = "",
    val preferredFactionKey: String? = null,
    val teamIds: Set<Long> = emptySet(),
) {
    fun validate(): FieldErrors = buildMap {
        if (name.isBlank()) put(Field.NAME, FieldError.NAME_REQUIRED)
    }
}

@Serializable
data class RoundDraft(
    /** Database id, or 0 for a round not saved yet. */
    val id: Long = 0,
    /** Stable identity for list keys while editing, including unsaved rounds. */
    val localKey: Long,
    val primaryMissionKey: String? = null,
    val deploymentKey: String? = null,
)

@Serializable
data class TournamentDraft(
    val id: Long = 0,
    val name: String = "",
    @Serializable(with = LocalDateSerializer::class) val date: LocalDate = LocalDate.now(),
    val teamId: Long? = null,
    val rounds: List<RoundDraft> = emptyList(),
) {
    fun validate(): FieldErrors = buildMap {
        if (name.isBlank()) put(Field.NAME, FieldError.NAME_REQUIRED)
        if (teamId == null) put(Field.TEAM, FieldError.TEAM_REQUIRED)
        if (rounds.isEmpty()) put(Field.ROUNDS, FieldError.ROUNDS_REQUIRED)
    }
}

@Serializable
data class GameDraft(
    val id: Long = 0,
    val tournamentId: Long? = null,
    val roundId: Long? = null,
    val playerId: Long? = null,
    val playerFactionKey: String? = null,
    val playerDetachments: List<String> = emptyList(),
    val playerDisposition: Disposition? = null,
    val opponentName: String = "",
    val opponentFactionKey: String? = null,
    val opponentDetachments: List<String> = emptyList(),
    val opponentDisposition: Disposition? = null,
    val initialPredictionId: Long? = null,
) {
    fun validate(): FieldErrors = buildMap {
        if (roundId == null) put(Field.ROUND, FieldError.ROUND_REQUIRED)
        if (playerId == null) put(Field.PLAYER, FieldError.PLAYER_REQUIRED)
        if (playerFactionKey == null) put(Field.PLAYER_FACTION, FieldError.PLAYER_FACTION_REQUIRED)
        if (opponentFactionKey == null) put(Field.OPPONENT_FACTION, FieldError.OPPONENT_FACTION_REQUIRED)
    }
}

@Serializable
data class OutcomeDraft(val playerScore: String = "", val opponentScore: String = "") {
    fun validate(): FieldErrors = buildMap {
        validateScore(playerScore)?.let { put(Field.PLAYER_SCORE, it) }
        validateScore(opponentScore)?.let { put(Field.OPPONENT_SCORE, it) }
    }

    /** Team points for the scores entered so far, or null while either score is invalid. */
    fun teamPoints(): Pair<Int, Int>? {
        val player = playerScore.toIntOrNull()?.takeIf { it in SCORE_RANGE } ?: return null
        val opponent = opponentScore.toIntOrNull()?.takeIf { it in SCORE_RANGE } ?: return null
        return WtcScoring.teamPoints(player, opponent)
    }

    private fun validateScore(value: String): FieldError? {
        val score = value.trim().toIntOrNull() ?: return FieldError.SCORE_REQUIRED
        return if (score in SCORE_RANGE) null else FieldError.SCORE_OUT_OF_RANGE
    }

    companion object {
        /** Victory points in a game of 40k sit well inside this range. */
        val SCORE_RANGE = 0..200
    }
}
