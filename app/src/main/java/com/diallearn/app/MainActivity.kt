package com.diallearn.app

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.LayoutInflater
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.diallearn.app.databinding.ActivityMainBinding
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: PrefsManager
    private lateinit var voice: VoiceCoach
    private var parentAuthenticated = false
    private var isUpdatingUi = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = PrefsManager(this)
        voice = VoiceCoach(this)

        bindControls()

        // Protect parent settings once initial setup is active
        if (prefs.isProtectionEnabled && prefs.hasCompletedFirstSetup) {
            binding.root.alpha = 0.05f
            ParentGateHelper.authenticate(
                activity = this,
                title = "Parent Settings",
                subtitle = "Verify to edit DialLearn settings",
                onSuccess = {
                    parentAuthenticated = true
                    binding.root.alpha = 1f
                },
                onCancel = { finish() }
            )
        } else {
            parentAuthenticated = true
        }
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
    }

    private fun bindControls() {
        binding.switchMaster.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingUi) return@setOnCheckedChangeListener
            if (isChecked && !isAccessibilityEnabled()) {
                binding.switchMaster.isChecked = false
                Toast.makeText(this, "First enable Accessibility Service below", Toast.LENGTH_LONG).show()
                return@setOnCheckedChangeListener
            }
            if (isChecked && prefs.lockedPackages.isEmpty()) {
                binding.switchMaster.isChecked = false
                Toast.makeText(this, "Select at least 1 app to lock first", Toast.LENGTH_LONG).show()
                startActivity(Intent(this, AppPickerActivity::class.java))
                return@setOnCheckedChangeListener
            }
            prefs.isProtectionEnabled = isChecked
            if (isChecked) {
                prefs.hasCompletedFirstSetup = true
                prefs.forceRelockNow()
            } else {
                AudioSilenceManager.restoreMediaAudio(this)
            }
            QuickToggleWidget.updateAllWidgets(this)
            refreshStatusTexts()
        }

        binding.btnPinWidget.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = getSystemService(AppWidgetManager::class.java)
                val provider = ComponentName(this, QuickToggleWidget::class.java)
                if (mgr.isRequestPinAppWidgetSupported) {
                    mgr.requestPinAppWidget(provider, null, null)
                    Toast.makeText(this, "Tap Add to place the stealth 1-tap widget on Home", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, "Long-press your Home screen -> Widgets -> DialLearn", Toast.LENGTH_LONG).show()
                }
            } else {
                Toast.makeText(this, "Long-press your Home screen -> Widgets -> DialLearn", Toast.LENGTH_LONG).show()
            }
        }

        binding.btnPreviewLock.setOnClickListener {
            val intent = Intent(this, LockScreenActivity::class.java).apply {
                putExtra(LockScreenActivity.EXTRA_IS_PREVIEW, true)
            }
            startActivity(intent)
        }

        binding.btnPermAccessibility.setOnClickListener {
            AppBlockerService.parentBypassUntilMs = System.currentTimeMillis() + 60_000L
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.btnPermOverlay.setOnClickListener {
            AppBlockerService.parentBypassUntilMs = System.currentTimeMillis() + 60_000L
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        binding.btnPermBattery.setOnClickListener {
            AppBlockerService.parentBypassUntilMs = System.currentTimeMillis() + 60_000L
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }

        binding.btnTestVoice.setOnClickListener {
            voice.speakTestSample()
            if (!voice.isTeluguSupported() && prefs.voiceMode != PrefsManager.VOICE_ENGLISH) {
                Toast.makeText(this, "Telugu voice pack not installed yet. Tap 'TTS Pack' to install.", Toast.LENGTH_LONG).show()
            }
        }

        binding.btnInstallTts.setOnClickListener {
            AppBlockerService.parentBypassUntilMs = System.currentTimeMillis() + 60_000L
            try {
                startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
            } catch (_: Exception) {
                startActivity(Intent("com.android.settings.TTS_SETTINGS"))
            }
        }

        binding.btnChooseApps.setOnClickListener {
            startActivity(Intent(this, AppPickerActivity::class.java))
        }

        binding.btnAddNumber.setOnClickListener {
            showPhoneEditorDialog(null)
        }

        binding.switchEmergencyCards.setOnCheckedChangeListener { _, checked ->
            if (isUpdatingUi) return@setOnCheckedChangeListener
            prefs.emergencyCardsEnabled = checked
        }

        binding.switchRotateNumbers.setOnCheckedChangeListener { _, checked ->
            if (isUpdatingUi) return@setOnCheckedChangeListener
            prefs.rotateFamilyNumbers = checked
        }

        binding.seekInterval.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val mins = progress + 1
                binding.tvIntervalLabel.text = "Auto-Lock Every: $mins minute${if (mins == 1) "" else "s"} (strict wall-clock)"
                if (fromUser) {
                    prefs.lockIntervalMinutes = mins
                    refreshStatusTexts()
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        binding.rgLearningMode.setOnCheckedChangeListener { _, checkedId ->
            if (isUpdatingUi) return@setOnCheckedChangeListener
            prefs.learningMode = when (checkedId) {
                R.id.rbGuided -> PrefsManager.MODE_GUIDED
                R.id.rbHint -> PrefsManager.MODE_HINT
                else -> PrefsManager.MODE_MEMORY
            }
        }

        binding.rgVoiceMode.setOnCheckedChangeListener { _, checkedId ->
            if (isUpdatingUi) return@setOnCheckedChangeListener
            prefs.voiceMode = when (checkedId) {
                R.id.rbVoiceEnglish -> PrefsManager.VOICE_ENGLISH
                else -> PrefsManager.VOICE_TELUGU_ENG_DIGITS
            }
        }

        binding.rgWidgetMode.setOnCheckedChangeListener { _, checkedId ->
            if (isUpdatingUi) return@setOnCheckedChangeListener
            prefs.widgetToggleMode = when (checkedId) {
                R.id.rbWidgetCorner -> PrefsManager.WIDGET_SECRET_CORNER
                R.id.rbWidgetBiometric -> PrefsManager.WIDGET_BIOMETRIC
                else -> PrefsManager.WIDGET_DIRECT
            }
            QuickToggleWidget.updateAllWidgets(this)
            refreshWidgetHint()
        }

        binding.rgGrouping.setOnCheckedChangeListener { _, checkedId ->
            if (isUpdatingUi) return@setOnCheckedChangeListener
            prefs.groupingMode = if (checkedId == R.id.rbGroup55) {
                PrefsManager.GROUP_5_5
            } else {
                PrefsManager.GROUP_3_3_4
            }
        }

        binding.switchToddlerFriendly.setOnCheckedChangeListener { _, checked ->
            if (isUpdatingUi) return@setOnCheckedChangeListener
            prefs.toddlerFriendlyErrors = checked
        }

        binding.switchProtectSettings.setOnCheckedChangeListener { _, checked ->
            if (isUpdatingUi) return@setOnCheckedChangeListener
            prefs.protectSettingsApp = checked
        }
    }

    private fun refreshUi() {
        isUpdatingUi = true
        binding.switchMaster.isChecked = prefs.isProtectionEnabled
        refreshStatusTexts()
        refreshWidgetHint()

        // Permission checkmarks
        val accOk = isAccessibilityEnabled()
        val ovOk = Settings.canDrawOverlays(this)
        val batOk = isBatteryUnrestricted()

        binding.btnPermAccessibility.text = if (accOk) "✓ 1. Accessibility Service Active" else "1. Enable Accessibility Service (Required)"
        binding.btnPermOverlay.text = if (ovOk) "✓ 2. Display Over Other Apps Allowed" else "2. Allow Display Over Other Apps (Required)"
        binding.btnPermBattery.text = if (batOk) "✓ 3. Battery Unrestricted" else "3. Disable Battery Optimization (Recommended)"

        val count = prefs.lockedPackages.size
        binding.tvLockedAppsCount.text = if (count == 0) {
            "0 apps selected — tap Select Apps"
        } else {
            "$count app${if (count == 1) "" else "s"} locked"
        }

        binding.seekInterval.progress = (prefs.lockIntervalMinutes - 1).coerceIn(0, 14)
        binding.tvIntervalLabel.text = "Auto-Lock Every: ${prefs.lockIntervalMinutes} minute${if (prefs.lockIntervalMinutes == 1) "" else "s"} (strict wall-clock)"

        when (prefs.learningMode) {
            PrefsManager.MODE_GUIDED -> binding.rbGuided.isChecked = true
            PrefsManager.MODE_HINT -> binding.rbHint.isChecked = true
            else -> binding.rbMemory.isChecked = true
        }
        if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) {
            binding.rbVoiceEnglish.isChecked = true
        } else {
            binding.rbVoiceBilingual.isChecked = true
        }
        when (prefs.widgetToggleMode) {
            PrefsManager.WIDGET_SECRET_CORNER -> binding.rbWidgetCorner.isChecked = true
            PrefsManager.WIDGET_BIOMETRIC -> binding.rbWidgetBiometric.isChecked = true
            else -> binding.rbWidgetDirect.isChecked = true
        }
        if (prefs.groupingMode == PrefsManager.GROUP_5_5) {
            binding.rbGroup55.isChecked = true
        } else {
            binding.rbGroup334.isChecked = true
        }

        binding.switchEmergencyCards.isChecked = prefs.emergencyCardsEnabled
        binding.switchRotateNumbers.isChecked = prefs.rotateFamilyNumbers
        binding.switchToddlerFriendly.isChecked = prefs.toddlerFriendlyErrors
        binding.switchProtectSettings.isChecked = prefs.protectSettingsApp

        binding.tvProgressSummary.text = prefs.getProgressSummary()
        renderPhoneCards()
        isUpdatingUi = false
    }

    private fun refreshStatusTexts() {
        val enabled = prefs.isProtectionEnabled
        binding.tvMasterStatus.text = if (enabled) "Child Lock: ON" else "Child Lock: OFF"
        binding.tvMasterHint.text = "Locks selected apps strictly every ${prefs.lockIntervalMinutes} min${if (prefs.lockIntervalMinutes == 1) "" else "s"}"
    }

    private fun refreshWidgetHint() {
        binding.tvWidgetDesc.text = when (prefs.widgetToggleMode) {
            PrefsManager.WIDGET_SECRET_CORNER -> "Secret Corner: main body dead; 1 tap on top-right corner dot toggles"
            PrefsManager.WIDGET_BIOMETRIC -> "Fingerprint 1-Tap: tap widget -> instant fingerprint toggle"
            else -> "Stealth 1-Tap: single tap anywhere on subtle home badge toggles"
        }
    }

    private fun renderPhoneCards() {
        binding.phoneCardsContainer.removeAllViews()
        val cards = prefs.getFamilyCards()
        for (card in cards) {
            val row = LayoutInflater.from(this).inflate(R.layout.item_phone_card, binding.phoneCardsContainer, false)
            row.findViewById<TextView>(R.id.tvRowEmoji).text = card.emoji
            row.findViewById<TextView>(R.id.tvRowName).text = card.displayTitle()
            val formatted = if (card.number.length == 10) {
                "${card.number.substring(0, 5)} - ${card.number.substring(5)}"
            } else card.number
            row.findViewById<TextView>(R.id.tvRowNumber).text = formatted
            row.findViewById<TextView>(R.id.btnRowEdit).setOnClickListener {
                showPhoneEditorDialog(card)
            }
            binding.phoneCardsContainer.addView(row)
        }
    }

    private fun showPhoneEditorDialog(existing: PhoneCard?) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_edit_phone, null)
        val etEmoji = view.findViewById<EditText>(R.id.etEmoji)
        val etNameTe = view.findViewById<EditText>(R.id.etNameTe)
        val etNameEn = view.findViewById<EditText>(R.id.etNameEn)
        val etPhone = view.findViewById<EditText>(R.id.etPhoneNumber)

        if (existing != null) {
            etEmoji.setText(existing.emoji)
            etNameTe.setText(existing.labelTe)
            etNameEn.setText(existing.labelEn)
            etPhone.setText(existing.number)
        }

        val builder = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Add Phone Number" else "Edit Phone Number")
            .setView(view)
            .setPositiveButton("Save") { _, _ ->
                val digits = etPhone.text.toString().filter { it.isDigit() }
                if (digits.length != 10) {
                    Toast.makeText(this, "Please enter a valid 10-digit number", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val emoji = etEmoji.text.toString().trim().ifBlank { "👨" }
                val te = etNameTe.text.toString().trim().ifBlank { "నాన్న" }
                val en = etNameEn.text.toString().trim().ifBlank { "Dad" }

                val list = prefs.getFamilyCards()
                val updated = PhoneCard(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    emoji = emoji,
                    labelTe = te,
                    labelEn = en,
                    number = digits,
                    meaningTe = "$te ఫోన్ నంబర్ కొట్టు!",
                    meaningEn = "Type $en's phone number!"
                )
                if (existing != null) {
                    val idx = list.indexOfFirst { it.id == existing.id }
                    if (idx >= 0) list[idx] = updated else list.add(updated)
                } else {
                    list.add(updated)
                }
                prefs.saveFamilyCards(list)
                renderPhoneCards()
            }
            .setNegativeButton("Cancel", null)

        if (existing != null && prefs.getFamilyCards().size > 1) {
            builder.setNeutralButton("Delete") { _, _ ->
                val list = prefs.getFamilyCards().filter { it.id != existing.id }
                prefs.saveFamilyCards(list)
                renderPhoneCards()
            }
        }
        builder.show()
    }

    private fun isAccessibilityEnabled(): Boolean {
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.contains(packageName) &&
            enabledServices.contains(AppBlockerService::class.java.simpleName)
    }

    private fun isBatteryUnrestricted(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    override fun onDestroy() {
        voice.shutdown()
        super.onDestroy()
    }
}
