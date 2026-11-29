package com.plateau.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.plateau.app.data.local.PlateauDatabase

/** Room in-memory per i test Robolectric. */
object TestDb {
    fun create(): PlateauDatabase = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        PlateauDatabase::class.java
    ).allowMainThreadQueries().build()
}
