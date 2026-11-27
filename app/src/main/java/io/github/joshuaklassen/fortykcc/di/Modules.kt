package io.github.joshuaklassen.fortykcc.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.joshuaklassen.fortykcc.BuildConfig
import io.github.joshuaklassen.fortykcc.data.db.AppDatabase
import io.github.joshuaklassen.fortykcc.data.db.PredictionSeed
import io.github.joshuaklassen.fortykcc.data.prefs.DataStoreUserPreferencesRepository
import io.github.joshuaklassen.fortykcc.data.prefs.UserPreferencesRepository
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceDataRepository
import io.github.joshuaklassen.fortykcc.data.reference.ResourceReferenceDataRepository
import io.github.joshuaklassen.fortykcc.data.repository.GameRepository
import io.github.joshuaklassen.fortykcc.data.repository.RoomGameRepository
import io.github.joshuaklassen.fortykcc.data.repository.RoomRosterRepository
import io.github.joshuaklassen.fortykcc.data.repository.RoomTournamentRepository
import io.github.joshuaklassen.fortykcc.data.repository.RosterRepository
import io.github.joshuaklassen.fortykcc.data.repository.TournamentRepository
import io.github.joshuaklassen.fortykcc.ui.UserMessageBus
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase {
        val builder = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .addCallback(PredictionSeed.callback)
        if (BuildConfig.DEBUG) {
            // Pre-release only: schema changes during development just reset the local database.
            // Release builds have no fallback, so a missing migration fails loudly instead of wiping data.
            builder.fallbackToDestructiveMigration(dropAllTables = true)
        }
        return builder.build()
    }

    @Provides fun rosterDao(db: AppDatabase) = db.rosterDao()
    @Provides fun tournamentDao(db: AppDatabase) = db.tournamentDao()
    @Provides fun gameDao(db: AppDatabase) = db.gameDao()
    @Provides fun predictionDao(db: AppDatabase) = db.predictionDao()

    @Provides
    @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("user_preferences") }

    @Provides
    @Singleton
    fun clock(): Clock = Clock.systemDefaultZone()

    @Provides
    @Singleton
    fun userMessageBus(): UserMessageBus = UserMessageBus()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds abstract fun roster(impl: RoomRosterRepository): RosterRepository
    @Binds abstract fun tournaments(impl: RoomTournamentRepository): TournamentRepository
    @Binds abstract fun games(impl: RoomGameRepository): GameRepository
    @Binds abstract fun reference(impl: ResourceReferenceDataRepository): ReferenceDataRepository
    @Binds abstract fun preferences(impl: DataStoreUserPreferencesRepository): UserPreferencesRepository
}
