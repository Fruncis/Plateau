package com.plateau.app.di

import android.content.Context
import androidx.room.Room
import com.plateau.app.data.local.PlateauDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Singleton
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

const val DB_NAME = "plateau.db"

// Niente fallbackToDestructiveMigration: un cambio di schema senza migrazione deve rompersi, non cancellare i dati.
fun buildDatabase(context: Context, name: String = DB_NAME): PlateauDatabase =
    Room.databaseBuilder(context.applicationContext, PlateauDatabase::class.java, name).build()

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): PlateauDatabase = buildDatabase(context)
}
