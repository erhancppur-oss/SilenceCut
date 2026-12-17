package com.maximasoft.silencecut

import android.app.Application
import android.content.Context
import com.maximasoft.silencecut.core.ads.AdsManager
import com.maximasoft.silencecut.core.audio.SilenceRemoverEngine
import com.maximasoft.silencecut.core.audio.decoder.MediaCodecDecoder
import com.maximasoft.silencecut.core.util.CurrentInput
import com.maximasoft.silencecut.core.util.Prefs
import com.maximasoft.silencecut.data.local.AppDatabase
import com.maximasoft.silencecut.data.media.AudioFileRepositoryImpl
import com.maximasoft.silencecut.data.repository.HistoryRepositoryImpl
import com.maximasoft.silencecut.domain.repository.AudioFileRepository
import com.maximasoft.silencecut.domain.repository.HistoryRepository
import com.maximasoft.silencecut.domain.usecase.ImportAudioUseCase
import com.maximasoft.silencecut.service.ProcessingService
import kotlinx.coroutines.MainScope

/** Hand-made service locator: no DI framework needed for one small module. */
class App : Application() {
    lateinit var prefs: Prefs private set
    lateinit var engine: SilenceRemoverEngine private set
    lateinit var audioFiles: AudioFileRepository private set
    lateinit var history: HistoryRepository private set
    lateinit var input: CurrentInput private set
    val ads by lazy { AdsManager(this, MainScope()) }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        val decoder = MediaCodecDecoder()
        engine = SilenceRemoverEngine(decoder)
        audioFiles = AudioFileRepositoryImpl(this, decoder, engine.outputExtension)
        history = HistoryRepositoryImpl(AppDatabase.build(this).history())
        input = CurrentInput(MainScope(), ImportAudioUseCase(audioFiles))
        ProcessingService.createChannels(this)
    }

    companion object {
        fun of(context: Context) = context.applicationContext as App
    }
}
