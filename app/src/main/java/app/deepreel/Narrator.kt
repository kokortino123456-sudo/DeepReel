package app.deepreel

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * Reads reels aloud with the phone's own text-to-speech voice. It asks Android for audio focus
 * while it talks, so music from other apps gets quieter instead of fighting the voice.
 */
class Narrator(context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val speechAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(speechAttrs)
        .setOnAudioFocusChangeListener({ change ->
            // Another app took over for good (a call, a video): stop talking.
            if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) stop()
        }, main)
        .build()
    private val releaseFocus = Runnable { audio.abandonAudioFocusRequest(focusRequest) }
    private var ready = false
    private var pending: Triple<String, String, Float>? = null
    private var length = 1

    /** null until the engine starts; false if the phone has no usable English voice. */
    var available by mutableStateOf<Boolean?>(null)
        private set

    /** The id of the reel being read right now, or null. */
    var speakingId by mutableStateOf<String?>(null)
        private set

    /** How far through the current reel the voice is, 0..1. */
    var progress by mutableFloatStateOf(0f)
        private set

    var onFinished: ((String) -> Unit)? = null

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        main.post { onInit(status) }
    }

    private fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            available = false
            return
        }
        val r = tts.setLanguage(Locale.US).let {
            if (it == TextToSpeech.LANG_MISSING_DATA || it == TextToSpeech.LANG_NOT_SUPPORTED) tts.setLanguage(Locale.ENGLISH) else it
        }
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            available = false
            return
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) {
                main.post { if (speakingId == utteranceId) progress = 0.02f }
            }

            override fun onRangeStart(utteranceId: String, start: Int, end: Int, frame: Int) {
                main.post { if (speakingId == utteranceId) progress = (end.toFloat() / length).coerceIn(0f, 1f) }
            }

            override fun onDone(utteranceId: String) {
                main.post {
                    if (speakingId == utteranceId) {
                        progress = 1f
                        speakingId = null
                        releaseFocusSoon()
                        onFinished?.invoke(utteranceId)
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String) {
                main.post { if (speakingId == utteranceId) speakingId = null }
            }

            override fun onError(utteranceId: String, errorCode: Int) {
                main.post { if (speakingId == utteranceId) speakingId = null }
            }
        })
        tts.setAudioAttributes(speechAttrs)
        ready = true
        available = true
        pending?.let { (id, text, rate) -> speak(id, text, rate) }
        pending = null
    }

    fun speak(id: String, text: String, rate: Float) {
        if (!ready) {
            pending = Triple(id, text, rate)
            speakingId = id
            return
        }
        main.removeCallbacks(releaseFocus)
        audio.requestAudioFocus(focusRequest)
        tts.setSpeechRate(rate)
        length = text.length.coerceAtLeast(1)
        speakingId = id
        progress = 0f
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    fun stop() {
        pending = null
        speakingId = null
        progress = 0f
        if (ready) tts.stop()
        releaseFocusSoon()
    }

    private fun releaseFocusSoon() {
        main.removeCallbacks(releaseFocus)
        main.postDelayed(releaseFocus, 1_500)
    }

    fun shutdown() {
        stop()
        main.removeCallbacks(releaseFocus)
        audio.abandonAudioFocusRequest(focusRequest)
        tts.shutdown()
    }
}
