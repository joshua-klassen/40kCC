package io.github.joshuaklassen.fortykcc.ui

import io.github.joshuaklassen.fortykcc.data.prefs.UserPreferences
import io.github.joshuaklassen.fortykcc.data.prefs.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.rules.ExternalResource
import java.util.concurrent.Executors

/**
 * ViewModel tests run against a real in-memory Room database, whose flows emit on background
 * threads. A real single-thread "main" dispatcher plus wall-clock timeouts keeps them deterministic
 * without virtual-time surprises.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule : ExternalResource() {
    private lateinit var dispatcher: ExecutorCoroutineDispatcher

    override fun before() {
        dispatcher = Executors.newSingleThreadExecutor { Thread(it, "test-main") }.asCoroutineDispatcher()
        Dispatchers.setMain(dispatcher)
    }

    override fun after() {
        Dispatchers.resetMain()
        dispatcher.close()
    }
}

/** Waits (up to 5 s of real time) for the first value matching [predicate]. */
suspend fun <T> Flow<T>.awaitMatching(predicate: (T) -> Boolean): T = withTimeout(5_000) { first(predicate) }

class FakeUserPreferencesRepository(initial: UserPreferences = UserPreferences()) : UserPreferencesRepository {
    private val state = MutableStateFlow(initial)
    override val preferences: Flow<UserPreferences> = state

    override suspend fun setDynamicColor(enabled: Boolean) = state.update { it.copy(dynamicColor = enabled) }
    override suspend fun setLiveSelection(tournamentId: Long?, roundId: Long?) =
        state.update { it.copy(liveTournamentId = tournamentId, liveRoundId = roundId) }
}
