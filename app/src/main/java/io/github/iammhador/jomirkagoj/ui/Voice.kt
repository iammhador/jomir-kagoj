package io.github.iammhador.jomirkagoj.ui

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.*
import java.io.IOException
import java.util.Locale

/**
 * The Listen button. A recorded file (assets/audio/<lang>/<key>.ogg) is played when there is one.
 * Otherwise the phone's own voice reads the text, but only a voice that works offline.
 */
class Voice(private val context: Context) {
    var speaking by mutableStateOf<String?>(null); private set
    /** True after a try on a phone that has no offline voice for the language. */
    var missing by mutableStateOf(false)
    private var player: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ready = false
    private var waiting: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())
    private var turn = 0

    fun toggle(key: String, text: String, lang: String) {
        if (speaking == key) { stop(); return }
        stop(); speaking = key; missing = false
        val file = open("audio/$lang/$key.ogg")
        if (file != null) play(file) else read(text, lang)
    }

    fun stop() {
        turn++; waiting = null; speaking = null
        player?.release(); player = null
        tts?.stop()
    }
    fun close() { stop(); tts?.shutdown(); tts = null; ready = false }

    private fun open(path: String): AssetFileDescriptor? = try { context.assets.openFd(path) } catch (e: IOException) { null }

    private fun play(f: AssetFileDescriptor) = try {
        player = MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            f.use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            setOnCompletionListener { this@Voice.stop() }
            prepare(); start()
        }
    } catch (e: IOException) { stop() }

    private fun read(text: String, lang: String) {
        val mine = turn
        val go = { if (turn == mine) say(text, lang) }
        if (ready) { go(); return }
        waiting = go
        if (tts == null) tts = TextToSpeech(context) { status -> main.post {
            ready = status == TextToSpeech.SUCCESS
            if (ready) { waiting?.invoke(); waiting = null } else { tts?.shutdown(); tts = null; none() }
        } }
    }

    private fun none() { speaking = null; missing = true }

    private fun say(text: String, lang: String) {
        val t = tts ?: return none()
        if (!choose(t, lang)) return none()
        t.setSpeechRate(0.9f)
        val mine = turn
        val parts = text.split(Regex("(?<=[।.?!\\n])\\s+")).filter { it.isNotBlank() }
        if (parts.isEmpty()) return stop()
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { if (id == "$mine:${parts.lastIndex}") main.post { if (turn == mine) stop() } }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { main.post { if (turn == mine) { stop(); missing = true } } }
        })
        parts.forEachIndexed { i, p -> t.speak(p, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, Bundle(), "$mine:$i") }
    }

    private fun choose(t: TextToSpeech, lang: String): Boolean = try {
        val voices = t.voices.orEmpty().filter { it.locale.language == lang || it.locale.isO3Language == Locale(lang).isO3Language }
        val good = voices.filter { !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
            .sortedWith(compareBy({ it.locale.country != "BD" }, { -it.quality }))
        when {
            good.isNotEmpty() -> t.setVoice(good.first()) == TextToSpeech.SUCCESS
            voices.isNotEmpty() -> false
            else -> t.setLanguage(if (lang == "bn") Locale("bn", "BD") else Locale.ENGLISH) >= TextToSpeech.LANG_AVAILABLE
        }
    } catch (e: Exception) { false } // some phone makers' engines throw here
}
