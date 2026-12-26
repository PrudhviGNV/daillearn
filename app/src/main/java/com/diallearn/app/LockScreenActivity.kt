package com.diallearn.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.TranslateAnimation
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.diallearn.app.databinding.ActivityLockScreenBinding

class LockScreenActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_BLOCKED_PKG = "extra_blocked_pkg"
        const val EXTRA_IS_PREVIEW = "extra_is_preview"
    }

    private lateinit var binding: ActivityLockScreenBinding
    private lateinit var prefs: PrefsManager
    private lateinit var voice: VoiceCoach
    private lateinit var currentCard: PhoneCard

    private val handler = Handler(Looper.getMainLooper())
    private val enteredDigits = StringBuilder()
    private val slotViews = mutableListOf<TextView>()
    private val keyViews = mutableMapOf<Char, TextView>()

    private var blockedPackage: String = ""
    private var isPreview: Boolean = false
    private var usedHintThisRound: Boolean = false
    private var hintRevealUntilIndex: Int = -1
    private var isUnlocked: Boolean = false

    private val parentLongPressRunnable = Runnable {
        ParentGateHelper.authenticate(
            activity = this,
            title = "Parent Unlock",
            subtitle = "Skip this lock screen",
            onSuccess = {
                AppBlockerService.parentBypassUntilMs = System.currentTimeMillis() + 30_000L
                AudioSilenceManager.restoreMediaAudio(this)
                isUnlocked = true
                finish()
            }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLockScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = PrefsManager(this)
        blockedPackage = intent.getStringExtra(EXTRA_BLOCKED_PKG) ?: prefs.lastBlockedPackage
        isPreview = intent.getBooleanExtra(EXTRA_IS_PREVIEW, false)

        if (!isPreview) {
            AudioSilenceManager.silenceBlockedApps(this)
        }

        // Prevent child from pressing Back to bypass lock
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isPreview) {
                    finish()
                } else {
                    voice.speakPrompt(currentCard)
                }
            }
        })

        currentCard = prefs.pickNextCard()
        voice = VoiceCoach(this) {
            handler.postDelayed({
                if (!isFinishing && !isUnlocked) {
                    voice.speakPrompt(currentCard)
                }
            }, 250L)
        }

        setupHeader()
        buildDigitSlots()
        setupKeypad()
        setupParentLongPress()
        refreshDigitUi()
    }

    override fun onResume() {
        super.onResume()
        AppBlockerService.isLockScreenVisible = true
        if (!isPreview && !isUnlocked) {
            AudioSilenceManager.silenceBlockedApps(this)
        }
    }

    override fun onPause() {
        super.onPause()
        AppBlockerService.isLockScreenVisible = false
    }

    private fun setupHeader() {
        binding.tvCardEmoji.text = currentCard.emoji
        binding.tvCardTitle.text = currentCard.displayTitle()
        binding.tvCardMeaning.text = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) {
            currentCard.meaningEn.ifBlank { "Type ${currentCard.labelEn}'s number!" }
        } else {
            currentCard.meaningTe.ifBlank { "${currentCard.labelTe} ఫోన్ నంబర్ కొట్టు!" }
        }

        binding.tvFeedback.text = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) {
            "Type the ${currentCard.number.length}-digit number"
        } else {
            "${currentCard.number.length} అంకెల నంబర్ కొట్టు"
        }

        binding.btnHint.visibility = if (prefs.learningMode == PrefsManager.MODE_HINT) {
            View.VISIBLE
        } else {
            View.GONE
        }

        binding.btnHint.setOnClickListener {
            triggerHint()
        }
    }

    private fun buildDigitSlots() {
        binding.digitRowsContainer.removeAllViews()
        slotViews.clear()

        val totalLen = currentCard.number.length
        val rows: List<List<Int>> = when {
            totalLen <= 5 -> listOf((0 until totalLen).toList())
            prefs.groupingMode == PrefsManager.GROUP_5_5 -> {
                listOf((0 until 5).toList(), (5 until totalLen).toList())
            }
            else -> {
                // 3-3-4 displayed cleanly on 2 rows: [0..2, gap, 3..5] and [6..9]
                listOf((0 until 6).toList(), (6 until totalLen).toList())
            }
        }

        val boxWidthDp = if (totalLen <= 4) 64 else if (rows.first().size == 6) 44 else 52
        val boxHeightDp = if (totalLen <= 4) 72 else 56
        val textSp = if (totalLen <= 4) 34f else 26f

        for ((rowIdx, indices) in rows.withIndex()) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (rowIdx > 0) topMargin = dp(10)
                }
            }

            for (pos in indices) {
                if (prefs.groupingMode == PrefsManager.GROUP_3_3_4 && rowIdx == 0 && pos == 3) {
                    val dash = TextView(this).apply {
                        text = "-"
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                        setTextColor(ContextCompat.getColor(this@LockScreenActivity, R.color.text_secondary))
                        setPadding(dp(4), 0, dp(4), 0)
                    }
                    rowLayout.addView(dash)
                }

                val tv = TextView(this).apply {
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(dp(boxWidthDp), dp(boxHeightDp)).apply {
                        marginStart = dp(4)
                        marginEnd = dp(4)
                    }
                }
                slotViews.add(tv)
                rowLayout.addView(tv)
            }
            binding.digitRowsContainer.addView(rowLayout)
        }
    }

    private fun setupKeypad() {
        val pairs = listOf(
            '0' to binding.key0,
            '1' to binding.key1,
            '2' to binding.key2,
            '3' to binding.key3,
            '4' to binding.key4,
            '5' to binding.key5,
            '6' to binding.key6,
            '7' to binding.key7,
            '8' to binding.key8,
            '9' to binding.key9
        )
        for ((digit, view) in pairs) {
            keyViews[digit] = view
            view.setOnClickListener {
                onDigitPressed(digit, view)
            }
        }

        binding.keyBack.setOnClickListener {
            vibrateShort(20)
            if (enteredDigits.isNotEmpty()) {
                enteredDigits.deleteCharAt(enteredDigits.length - 1)
                refreshDigitUi()
            }
        }

        binding.keySpeak.setOnClickListener {
            vibrateShort(25)
            voice.speakPrompt(currentCard)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupParentLongPress() {
        binding.btnParentLongPress.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    handler.postDelayed(parentLongPressRunnable, 3000L)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(parentLongPressRunnable)
                    true
                }
                else -> false
            }
        }
    }

    private fun onDigitPressed(digit: Char, keyView: View) {
        if (isUnlocked) return
        val target = currentCard.number
        if (enteredDigits.length >= target.length) return

        // Subtle bouncy press feedback
        keyView.animate().scaleX(0.92f).scaleY(0.92f).setDuration(60).withEndAction {
            keyView.animate().scaleX(1f).scaleY(1f).setDuration(80).start()
        }.start()
        vibrateShort(25)

        val currentIndex = enteredDigits.length
        val expected = target[currentIndex]

        if (prefs.toddlerFriendlyErrors && digit != expected) {
            // Toddler-friendly: gently reject ONLY the wrong tap, keep progress intact
            voice.speakTryAgain()
            flashSlotError(currentIndex)
            binding.tvFeedback.text = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) {
                "Oops! Try again"
            } else {
                "మళ్ళీ ప్రయత్నించు!"
            }
            return
        }

        // Always speak every typed digit aloud immediately
        voice.speakDigit(digit)
        enteredDigits.append(digit)
        refreshDigitUi()

        if (enteredDigits.length == target.length) {
            if (enteredDigits.toString() == target) {
                onUnlockSuccess()
            } else {
                // Strict mode full-check mismatch
                voice.speakTryAgain()
                shakeView(binding.digitRowsContainer)
                binding.tvFeedback.text = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) {
                    "Not quite! Try again"
                } else {
                    "సరిగ్గా లేదు! మళ్ళీ కొట్టు!"
                }
                handler.postDelayed({
                    enteredDigits.clear()
                    refreshDigitUi()
                }, 650L)
            }
        }
    }

    private fun triggerHint() {
        usedHintThisRound = true
        val start = enteredDigits.length
        val target = currentCard.number
        if (start >= target.length) return
        val end = (start + 3).coerceAtMost(target.length)
        val chunk = target.substring(start, end)
        hintRevealUntilIndex = end - 1
        voice.speakHintChunk(chunk)
        refreshDigitUi()

        handler.postDelayed({
            hintRevealUntilIndex = -1
            refreshDigitUi()
        }, 2800L)
    }

    private fun refreshDigitUi() {
        val target = currentCard.number
        val nextIdx = enteredDigits.length
        val isGuided = prefs.learningMode == PrefsManager.MODE_GUIDED

        for (i in slotViews.indices) {
            val tv = slotViews[i]
            when {
                i < nextIdx -> {
                    // Always visible digit (never masked as dots)
                    tv.text = enteredDigits[i].toString()
                    tv.setTextColor(ContextCompat.getColor(this, R.color.success_green))
                    tv.setBackgroundResource(R.drawable.bg_digit_filled)
                }
                i == nextIdx -> {
                    tv.setBackgroundResource(R.drawable.bg_digit_active)
                    if (isGuided || i <= hintRevealUntilIndex) {
                        tv.text = target[i].toString()
                        tv.setTextColor(ContextCompat.getColor(this, R.color.text_ghost))
                    } else {
                        tv.text = ""
                    }
                }
                else -> {
                    tv.setBackgroundResource(R.drawable.bg_digit_empty)
                    if (isGuided || i <= hintRevealUntilIndex) {
                        tv.text = target[i].toString()
                        tv.setTextColor(ContextCompat.getColor(this, R.color.text_ghost))
                    } else {
                        tv.text = ""
                    }
                }
            }
        }

        // Glow the next keypad key in Guided mode
        val glowChar = if (isGuided && nextIdx < target.length) target[nextIdx] else null
        for ((ch, kv) in keyViews) {
            kv.setBackgroundResource(
                if (ch == glowChar) R.drawable.bg_key_glow else R.drawable.bg_key_normal
            )
        }
    }

    private fun onUnlockSuccess() {
        isUnlocked = true
        prefs.recordUnlockSuccess(usedHintThisRound)

        if (!isPreview) {
            prefs.startUnlockWindow()
        }

        playHappyChime()
        voice.speakSuccess(currentCard)

        binding.tvCelebrateTitle.text = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) {
            "Great Job!"
        } else {
            "శభాష్!"
        }
        binding.tvCelebrateSubtitle.text = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) {
            "${formatNumber(currentCard.number)}\n${currentCard.labelEn}'s Number"
        } else {
            "${formatNumber(currentCard.number)}\nఇది ${currentCard.labelTe} ఫోన్ నంబర్!"
        }

        binding.celebrationOverlay.alpha = 0f
        binding.celebrationOverlay.visibility = View.VISIBLE
        binding.celebrationOverlay.animate().alpha(1f).setDuration(220).start()

        handler.postDelayed({
            if (!isPreview) {
                AudioSilenceManager.restoreMediaAudio(this)
                if (blockedPackage.isNotBlank() && blockedPackage != packageName) {
                    try {
                        val relaunch = packageManager.getLaunchIntentForPackage(blockedPackage)
                        if (relaunch != null) {
                            relaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(relaunch)
                        }
                    } catch (_: Exception) {
                    }
                }
            } else {
                Toast.makeText(this, "Preview unlocked!", Toast.LENGTH_SHORT).show()
            }
            finish()
        }, 1800L)
    }

    private fun formatNumber(num: String): String {
        if (num.length != 10) return num
        return if (prefs.groupingMode == PrefsManager.GROUP_5_5) {
            "${num.substring(0, 5)} - ${num.substring(5)}"
        } else {
            "${num.substring(0, 3)} - ${num.substring(3, 6)} - ${num.substring(6)}"
        }
    }

    private fun flashSlotError(index: Int) {
        if (index !in slotViews.indices) return
        val tv = slotViews[index]
        tv.setBackgroundResource(R.drawable.bg_digit_error)
        shakeView(tv)
        vibrateShort(70)
        handler.postDelayed({ refreshDigitUi() }, 420L)
    }

    private fun shakeView(v: View) {
        val anim = TranslateAnimation(-12f, 12f, 0f, 0f).apply {
            duration = 55
            repeatCount = 4
            repeatMode = TranslateAnimation.REVERSE
        }
        v.startAnimation(anim)
    }

    private fun playHappyChime() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_ALARM, 75)
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 260)
            handler.postDelayed({ tg.release() }, 400L)
        } catch (_: Exception) {
        }
    }

    private fun vibrateShort(ms: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vib?.vibrate(ms)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        voice.shutdown()
        super.onDestroy()
    }
}
