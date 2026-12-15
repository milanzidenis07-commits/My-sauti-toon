package com.example.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.model.ScriptCharacter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class ScriptVoicePlayer(context: Context) {
    private val appContext = context.applicationContext
    private val initDeferred = CompletableDeferred<Boolean>()
    private val pendingUtterances = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val ttsMutex = Mutex()

    @Volatile
    private var isReleased = false

    private val tts: TextToSpeech = TextToSpeech(appContext) { status ->
        val ok = status == TextToSpeech.SUCCESS
        if (!ok) {
            Log.w(TAG, "TextToSpeech initialization failed with status=$status")
        }
        initDeferred.complete(ok)
    }.apply {
        setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                if (utteranceId != null) {
                    pendingUtterances.remove(utteranceId)?.complete(true)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId != null) {
                    pendingUtterances.remove(utteranceId)?.complete(false)
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                Log.w(TAG, "TTS utterance error code=$errorCode id=$utteranceId")
                if (utteranceId != null) {
                    pendingUtterances.remove(utteranceId)?.complete(false)
                }
            }
        })
    }

    suspend fun ensureReady(): Boolean {
        if (isReleased) return false
        return withTimeoutOrNull(4000L) { initDeferred.await() } ?: false
    }

    private fun configureVoice(character: ScriptCharacter, speedMultiplier: Float = 1f) {
        val preferredLocales = if (character.languageCode == "sw") {
            listOf(Locale("sw"), Locale("sw", "KE"), Locale("sw", "TZ"), Locale.US, Locale.getDefault())
        } else {
            listOf(Locale.US, Locale.UK, Locale.getDefault())
        }
        for (locale in preferredLocales) {
            val res = try {
                tts.isLanguageAvailable(locale)
            } catch (_: Exception) {
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (res >= TextToSpeech.LANG_AVAILABLE) {
                tts.language = locale
                break
            }
        }
        tts.setPitch(character.voicePitch.toFloat().coerceIn(0.5f, 1.8f))
        tts.setSpeechRate((character.voiceRate.toFloat() * speedMultiplier).coerceIn(0.5f, 2.0f))
    }

    suspend fun speakPreview(character: ScriptCharacter, sampleText: String) {
        val ready = ensureReady()
        if (!ready) return
        ttsMutex.withLock {
            withContext(Dispatchers.Main) {
                if (isReleased) return@withContext
                configureVoice(character, 1f)
                val utteranceId = "preview_${UUID.randomUUID()}"
                tts.speak(sampleText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            }
        }
    }

    suspend fun speakLineAndAwait(
        text: String,
        character: ScriptCharacter,
        speedMultiplier: Float = 1f,
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        val estimatedMs = estimateDurationMs(cleanText, character.voiceRate * speedMultiplier)
        val ready = ensureReady()
        if (!ready || isReleased) {
            delay(estimatedMs)
            return
        }

        val utteranceId = "line_${UUID.randomUUID()}"
        val doneSignal = CompletableDeferred<Boolean>()
        pendingUtterances[utteranceId] = doneSignal

        val started = ttsMutex.withLock {
            withContext(Dispatchers.Main) {
                if (isReleased) {
                    false
                } else {
                    configureVoice(character, speedMultiplier)
                    val result = tts.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                    result == TextToSpeech.SUCCESS
                }
            }
        }

        if (!started) {
            pendingUtterances.remove(utteranceId)
            delay(estimatedMs)
            return
        }

        val completed = withTimeoutOrNull(estimatedMs + 3500L) {
            doneSignal.await()
        }
        pendingUtterances.remove(utteranceId)
        if (completed == null || completed == false) {
            // If TTS engine didn't fire onDone cleanly on this device, ensure minimum readable beat
            if (completed == false) delay(estimatedMs.coerceAtMost(2400L))
        }
    }

    suspend fun synthesizeLineToWav(
        text: String,
        character: ScriptCharacter,
        outFile: File,
    ): Boolean {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return false
        val ready = ensureReady()
        if (!ready || isReleased) return false

        val utteranceId = "synth_${UUID.randomUUID()}"
        val doneSignal = CompletableDeferred<Boolean>()
        pendingUtterances[utteranceId] = doneSignal

        val queued = ttsMutex.withLock {
            withContext(Dispatchers.Main) {
                if (isReleased) {
                    false
                } else {
                    configureVoice(character, 1f)
                    val params = Bundle()
                    tts.synthesizeToFile(cleanText, params, outFile, utteranceId) == TextToSpeech.SUCCESS
                }
            }
        }
        if (!queued) {
            pendingUtterances.remove(utteranceId)
            return false
        }

        val result = withTimeoutOrNull(8000L) { doneSignal.await() } ?: false
        pendingUtterances.remove(utteranceId)
        return result && outFile.exists() && outFile.length() > 44L
    }

    fun stop() {
        pendingUtterances.values.forEach { it.complete(true) }
        pendingUtterances.clear()
        try {
            if (!isReleased) {
                tts.stop()
            }
        } catch (_: Exception) {
        }
    }

    fun release() {
        isReleased = true
        stop()
        try {
            tts.shutdown()
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "ScriptVoicePlayer"

        fun estimateDurationMs(text: String, effectiveRate: Double): Long {
            val words = text.trim().split(Regex("\\s+")).count { it.isNotBlank() }.coerceAtLeast(1)
            val baseMs = (words * 420.0 / effectiveRate.coerceIn(0.6, 1.8)).toLong()
            return baseMs.coerceIn(1300L, 10000L)
        }
    }
}
