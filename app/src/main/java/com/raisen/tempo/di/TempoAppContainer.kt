package com.raisen.tempo.di

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import com.raisen.tempo.data.local.TempoDatabase
import com.raisen.tempo.data.repository.RoomTempoRepository
import com.raisen.tempo.data.repository.TempoRepository
import com.raisen.tempo.domain.engine.TempoEngine
import com.raisen.tempo.domain.time.SystemTempoClock
import com.raisen.tempo.domain.time.TempoClock
import com.raisen.tempo.feature.tempo.TempoViewModel
import com.raisen.tempo.notification.AndroidPlaybackServiceController
import com.raisen.tempo.notification.PlaybackServiceController
import com.raisen.tempo.notification.TempoNotificationChannels

class TempoAppContainer(context: Context) {

    init {
        TempoNotificationChannels.ensureCreated(context.applicationContext)
    }

    private val database: TempoDatabase = Room.databaseBuilder(
        context.applicationContext,
        TempoDatabase::class.java,
        TempoDatabase.DATABASE_NAME
    )
        .addMigrations(
            TempoDatabase.MIGRATION_1_2,
            TempoDatabase.MIGRATION_2_3,
            TempoDatabase.MIGRATION_3_4,
            TempoDatabase.MIGRATION_4_5,
            TempoDatabase.MIGRATION_5_6,
            TempoDatabase.MIGRATION_6_7
        )
        .addCallback(TempoDatabase.SEED_CALLBACK)
        .build()

    val clock: TempoClock = SystemTempoClock
    val engine: TempoEngine = TempoEngine(clock = clock)
    val repository: TempoRepository = RoomTempoRepository(database.tempoDao())
    val playbackServiceController: PlaybackServiceController =
        AndroidPlaybackServiceController(context)

    val tempoViewModelFactory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(TempoViewModel::class.java)) {
                return TempoViewModel(
                    repository = repository,
                    engine = engine,
                    clock = clock,
                    playbackServiceController = playbackServiceController
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
