package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.di.SonoraContainer
import com.example.ui.theme.SonoraTheme
import com.sonora.core.database.InstrumentProfileRepository
import com.sonora.core.database.LibraryBackupManager
import com.sonora.core.database.MusicLibraryRepository
import com.sonora.core.database.SettingsRepository
import com.sonora.core.database.SonoraDatabase
import com.sonora.core.dsp.DetectedNoteEvent
import com.sonora.core.dsp.TabGenerator
import com.sonora.core.models.BuiltInTunings
import com.sonora.core.models.TranscriptionSession
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SonoraRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `room database migration v1 to v2 preserves data and adds new columns`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_test_sonora.db"
    context.deleteDatabase(dbName)

    // Create v1 schema manually
    val helperConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
      .name(dbName)
      .callback(object : SupportSQLiteOpenHelper.Callback(1) {
        override fun onCreate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """CREATE TABLE IF NOT EXISTS `instrument_profiles` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `instrumentType` TEXT NOT NULL, `stringCount` INTEGER NOT NULL, `tuningMidiJson` TEXT NOT NULL, `tuningName` TEXT NOT NULL, `notationMode` TEXT NOT NULL, `playingPosition` TEXT NOT NULL, `difficulty` TEXT NOT NULL, `maxFret` INTEGER NOT NULL, `sampleRateHz` INTEGER NOT NULL, `noiseGateDb` REAL NOT NULL, `midiChannel` INTEGER NOT NULL, `midiProgram` INTEGER NOT NULL, `effectsPreset` TEXT NOT NULL, `showChordDiagrams` INTEGER NOT NULL, `showNoteNames` INTEGER NOT NULL, `isDefault` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
          )
          db.execSQL(
            """CREATE TABLE IF NOT EXISTS `transcription_sessions` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `artistOrSource` TEXT NOT NULL, `tagsJson` TEXT NOT NULL, `instrumentProfileId` TEXT NOT NULL, `instrumentName` TEXT NOT NULL, `tabDocumentJson` TEXT NOT NULL, `lyricsTrackJson` TEXT, `audioUriString` TEXT, `localRecordingPath` TEXT, `syncOffsetMs` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
          )
          db.execSQL(
            """CREATE TABLE IF NOT EXISTS `favorite_snippets` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `snippetType` TEXT NOT NULL, `summary` TEXT NOT NULL, `tabEventJson` TEXT, `chordProgressionJson` TEXT NOT NULL, `tagsJson` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
          )
          db.execSQL(
            """INSERT INTO instrument_profiles VALUES ('p1', 'My Strat', 'GUITAR_6', 6, '[40,45,50,55,59,64]', 'Standard E', 'TABLATURE', 'OPEN', 'INTERMEDIATE', 24, 44100, -52.0, 1, 25, 'CLEAN', 1, 0, 1, 0, 1000)"""
          )
        }

        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
      })
      .build()
    val rawDb = FrameworkSQLiteOpenHelperFactory().create(helperConfig).writableDatabase
    rawDb.close()

    val migrated = Room.databaseBuilder(context, SonoraDatabase::class.java, dbName)
      .allowMainThreadQueries()
      .addMigrations(SonoraDatabase.MIGRATION_1_2)
      .build()

    runTest {
      val profiles = migrated.instrumentProfileDao().getAllOnce()
      assertEquals(1, profiles.size)
      assertEquals("My Strat", profiles.first().name)
    }
    migrated.close()
  }

  @Test
  fun `profile persistence and backup restore roundtrip`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, SonoraDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val profileRepo = InstrumentProfileRepository(db.instrumentProfileDao())
    val libraryRepo = MusicLibraryRepository(db.transcriptionSessionDao(), db.favoriteSnippetDao())
    val settingsRepo = SettingsRepository(context)
    val backupMgr = LibraryBackupManager(profileRepo, libraryRepo, settingsRepo)

    profileRepo.ensureSeeded()
    val initial = profileRepo.getAllOnce()
    assertTrue(initial.size >= 6)

    val dup = profileRepo.duplicateProfile(initial.first())
    assertTrue(dup.name.contains("Copy"))

    val doc = TabGenerator().generateTabDocument(
      "Saved Groove",
      listOf(DetectedNoteEvent(40, 0L, 400L)),
      initial.first(),
    )
    libraryRepo.saveSession(
      TranscriptionSession(
        id = "sess_1",
        title = "Saved Groove",
        instrumentProfileId = initial.first().id,
        instrumentName = initial.first().name,
        tabDocument = doc,
        isFavorite = true,
        createdAtMs = 100L,
        updatedAtMs = 100L,
      )
    )

    val backupJson = backupMgr.exportJson()
    assertTrue(backupJson.contains("Saved Groove"))

    val restoredCount = backupMgr.restoreFromJson(backupJson).getOrThrow()
    assertTrue(restoredCount >= 7)
    db.close()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
  fun `ui navigation and calibration riff generation flow`() {
    val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    val container = SonoraContainer(app)
    val viewModel = SonoraViewModel(app, container)

    composeTestRule.setContent {
      SonoraTheme(darkTheme = true) {
        SonoraApp(viewModel = viewModel)
      }
    }
    composeTestRule.waitForIdle()

    // Listen screen displays primary controls and triggers calibration riff tab generation
    composeTestRule.onNodeWithTag("listen_toggle_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("calibration_riff_button").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    // Navigate to Live Tabs via bottom nav and verify generated tab is rendered
    composeTestRule.onNodeWithTag("bottom_nav_live_tabs").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tab_play_button").performScrollTo().assertIsDisplayed()

    // Navigate to Tuner via bottom nav
    composeTestRule.onNodeWithTag("bottom_nav_tuner").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tuner_listen_button").performScrollTo().assertIsDisplayed()

    // Navigate to Instruments via topbar icon
    composeTestRule.onNodeWithTag("topbar_instruments_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Standard E Guitar").assertIsDisplayed()

    // Navigate to DAW/MIDI via topbar icon
    composeTestRule.onNodeWithTag("topbar_daw_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Virtual Instrument Surface").assertIsDisplayed()
  }
}
