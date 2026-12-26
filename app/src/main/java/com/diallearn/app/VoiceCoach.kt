package com.diallearn.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Offline Telugu & English voice coach routed on USAGE_ALARM so the child
 * clearly hears every spoken digit even while blocked apps' STREAM_MUSIC is muted to 0.
 * Default mode (VOICE_TELUGU_ENG_DIGITS): Telugu prompts + English-only number sounds (0-9).
 */
class VoiceCoach(
    private val context: Context,
    private val onReady: (() -> Unit)? = null
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var teluguAvailable = false
    private val prefs = PrefsManager(context)

    private val englishDigits = mapOf(
        '0' to "Zero",
        '1' to "One",
        '2' to "Two",
        '3' to "Three",
        '4' to "Four",
        '5' to "Five",
        '6' to "Six",
        '7' to "Seven",
        '8' to "Eight",
        '9' to "Nine"
    )

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ready = true
            tts?.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            tts?.setSpeechRate(0.86f)
            tts?.setPitch(1.04f)

            val teCheck = tts?.isLanguageAvailable(Locale("te", "IN")) ?: TextToSpeech.LANG_NOT_SUPPORTED
            teluguAvailable = teCheck >= TextToSpeech.LANG_AVAILABLE
            applyPreferredLocale(forceEnglish = false)
            onReady?.invoke()
        }
    }

    fun isTeluguSupported(): Boolean = teluguAvailable

    private fun applyPreferredLocale(forceEnglish: Boolean) {
        val engine = tts ?: return
        val mode = prefs.voiceMode
        val locale = if (forceEnglish || mode == PrefsManager.VOICE_ENGLISH || !teluguAvailable) {
            Locale("en", "IN")
        } else {
            Locale("te", "IN")
        }
        val res = engine.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.US)
        }
    }

    private fun speakInternal(text: String, flush: Boolean = true, forceEnglish: Boolean = false) {
        if (!ready) return
        ensureAudibleAlarmStream()
        applyPreferredLocale(forceEnglish)
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM)
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 0.9f)
        }
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        tts?.speak(text, mode, params, "dl_${System.nanoTime()}")
    }

    private fun ensureAudibleAlarmStream() {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (am.getStreamVolume(AudioManager.STREAM_ALARM) == 0) {
                val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                am.setStreamVolume(AudioManager.STREAM_ALARM, (max * 0.6f).toInt().coerceAtLeast(1), 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun digitsAsEnglish(num: String): String {
        return num.mapNotNull { englishDigits[it] }.joinToString(", ")
    }

    fun speakPrompt(card: PhoneCard) {
        val mode = prefs.voiceMode
        if (mode == PrefsManager.VOICE_ENGLISH || !teluguAvailable) {
            val text = if (card.isEmergency) {
                "Dial ${digitsAsEnglish(card.number)} for ${card.labelEn}!"
            } else {
                "Type ${card.labelEn}'s phone number!"
            }
            speakInternal(text, flush = true, forceEnglish = true)
        } else {
            if (card.isEmergency) {
                speakInternal(card.meaningTe, flush = true, forceEnglish = false)
                speakInternal(digitsAsEnglish(card.number), flush = false, forceEnglish = true)
            } else {
                speakInternal("${card.labelTe} ఫోన్ నంబర్ కొట్టు!", flush = true, forceEnglish = false)
            }
        }
    }

    /**
     * Always speaks typed numbers in English ONLY (Zero to Nine).
     */
    fun speakDigit(digit: Char) {
        val spoken = englishDigits[digit] ?: digit.toString()
        speakInternal(spoken, flush = true, forceEnglish = true)
    }

    /**
     * Always speaks hint numbers in English ONLY.
     */
    fun speakHintChunk(chunk: String) {
        speakInternal(digitsAsEnglish(chunk), flush = true, forceEnglish = true)
    }

    fun speakTryAgain() {
        val mode = prefs.voiceMode
        if (mode == PrefsManager.VOICE_ENGLISH || !teluguAvailable) {
            speakInternal("Oops, try again!", flush = true, forceEnglish = true)
        } else {
            speakInternal("తప్పు! మళ్ళీ కొట్టు!", flush = true, forceEnglish = false)
        }
    }

    fun speakSuccess(card: PhoneCard) {
        val mode = prefs.voiceMode
        if (mode == PrefsManager.VOICE_ENGLISH || !teluguAvailable) {
            val msg = if (card.isEmergency) {
                "Great job! ${card.labelEn} is ${digitsAsEnglish(card.number)}!"
            } else {
                "Great job! That is ${card.labelEn}'s phone number!"
            }
            speakInternal(msg, flush = true, forceEnglish = true)
        } else {
            val msg = if (card.isEmergency) {
                "శభాష్! ${card.labelTe} నంబర్ నేర్చుకున్నావు!"
            } else {
                "శభాష్! ఇది ${card.labelTe} ఫోన్ నంబర్!"
            }
            speakInternal(msg, flush = true, forceEnglish = false)
        }
    }

    fun speakTestSample() {
        if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH || !teluguAvailable) {
            speakInternal("Hello! One, two, three. DialLearn voice is ready!", flush = true, forceEnglish = true)
        } else {
            speakInternal("నమస్కారం! నాన్న ఫోన్ నంబర్ కొట్టు!", flush = true, forceEnglish = false)
            speakInternal("One, Two, Three!", flush = false, forceEnglish = true)
        }
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
