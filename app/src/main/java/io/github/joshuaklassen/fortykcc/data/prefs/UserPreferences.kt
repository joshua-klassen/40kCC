package io.github.joshuaklassen.fortykcc.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class UserPreferences(
    val dynamicColor: Boolean = false,
    val liveTournamentId: Long? = null,
    val liveRoundId: Long? = null,
)

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>
    suspend fun setDynamicColor(enabled: Boolean)
    suspend fun setLiveSelection(tournamentId: Long?, roundId: Long?)
}

@Singleton
class DataStoreUserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : UserPreferencesRepository {
    override val preferences: Flow<UserPreferences> = dataStore.data.map { prefs ->
        UserPreferences(
            dynamicColor = prefs[DYNAMIC_COLOR] ?: false,
            liveTournamentId = prefs[LIVE_TOURNAMENT],
            liveRoundId = prefs[LIVE_ROUND],
        )
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[DYNAMIC_COLOR] = enabled }
    }

    override suspend fun setLiveSelection(tournamentId: Long?, roundId: Long?) {
        dataStore.edit { prefs ->
            if (tournamentId == null) prefs.remove(LIVE_TOURNAMENT) else prefs[LIVE_TOURNAMENT] = tournamentId
            if (roundId == null) prefs.remove(LIVE_ROUND) else prefs[LIVE_ROUND] = roundId
        }
    }

    private companion object {
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val LIVE_TOURNAMENT = longPreferencesKey("live_tournament_id")
        val LIVE_ROUND = longPreferencesKey("live_round_id")
    }
}
