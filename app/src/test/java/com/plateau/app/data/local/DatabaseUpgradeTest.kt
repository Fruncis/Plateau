package com.plateau.app.data.local

import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.plateau.app.di.buildDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DatabaseUpgradeTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    // Costruttore con file esplicito: quello per nome si inceppa sui percorsi Windows sotto Robolectric
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        context.getDatabasePath("upgrade-test"),
        AndroidSQLiteDriver(),
        PlateauDatabase::class
    )

    @Test
    fun existingDataSurvivesOpeningWithAppBuilder() = runBlocking {
        helper.createDatabase(1).apply {
            execSQL(
                "INSERT INTO user_profile (id, sex, birthYear, heightCm, level, equipment) " +
                    "VALUES ('profile', 'M', 1995, 178.0, 2, '[]')"
            )
            execSQL(
                "INSERT INTO body_photos (id, date, pose, filePath, qualityScore, goalAtCapture) " +
                    "VALUES ('p1', 1000, 'front', '/x.jpg', 0.9, 'BULK')"
            )
            close()
        }

        val db = buildDatabase(context, "upgrade-test")
        try {
            assertEquals(1995, db.userProfileDao().getProfileOnce()?.birthYear)
            assertEquals(1, db.bodyPhotoDao().getAllOnce().size)
        } finally {
            db.close()
        }
    }
}
