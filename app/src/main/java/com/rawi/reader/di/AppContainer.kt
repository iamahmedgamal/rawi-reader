package com.rawi.reader.di

import android.content.Context
import androidx.room.Room
import com.rawi.reader.data.BookRepository
import com.rawi.reader.data.db.AppDatabase
import com.rawi.reader.data.model.EngineType
import com.rawi.reader.data.prefs.SettingsStore
import com.rawi.reader.importer.OcrWorker
import com.rawi.reader.playback.PlaybackController
import com.rawi.reader.tts.AudarEngine
import com.rawi.reader.tts.NoOpDiacritizer
import com.rawi.reader.tts.PiperEngine
import com.rawi.reader.tts.ShakirEngine
import com.rawi.reader.tts.SystemTtsEngine
import com.rawi.reader.tts.TtsEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency container (no Hilt — keeps the build small and the
 * graph explicit). One instance per application.
 */
class AppContainer(private val context: Context) {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase by lazy {
        Room.databaseBuilder(context, AppDatabase::class.java, "rawi.db")
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .build()
    }

    /** Reads scanned PDFs page by page in the background, after import. */
    val ocrWorker: OcrWorker by lazy { OcrWorker(context, database, applicationScope) }

    val repository: BookRepository by lazy { BookRepository(context, database, ocrWorker) }

    val settings: SettingsStore by lazy { SettingsStore(context) }

    /** Diacritizer: NoOp in v1 (see Diacritizer.kt for the full story). */
    val diacritizer = NoOpDiacritizer

    val engines: Map<EngineType, TtsEngine> by lazy {
        mapOf(
            EngineType.SHAKIR to ShakirEngine(context),
            EngineType.SYSTEM to SystemTtsEngine(context),
            EngineType.PIPER to PiperEngine(context),
            EngineType.AUDAR to AudarEngine(context)
        )
    }

    val playbackController: PlaybackController by lazy {
        PlaybackController(context, engines, repository, settings, applicationScope)
    }
}
