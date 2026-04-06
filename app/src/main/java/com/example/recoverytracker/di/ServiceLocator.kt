package com.example.recoverytracker.di

import android.content.Context
import androidx.room.Room
import com.example.recoverytracker.data.local.RecoveryDatabase
import com.example.recoverytracker.data.repository.RecoveryRepository
import com.example.recoverytracker.data.repository.RecoveryRepositoryImpl

object ServiceLocator {
    @Volatile
    private var repository: RecoveryRepository? = null

    fun provideRecoveryRepository(context: Context): RecoveryRepository {
        return repository ?: synchronized(this) {
            repository ?: buildRepository(context.applicationContext).also { repository = it }
        }
    }

    private fun buildRepository(appContext: Context): RecoveryRepository {
        val database = Room.databaseBuilder(
            appContext,
            RecoveryDatabase::class.java,
            "recovery_tracker.db"
        ).build()

        return RecoveryRepositoryImpl(
            context = appContext,
            dao = database.dailyRecoverySummaryDao()
        )
    }
}
