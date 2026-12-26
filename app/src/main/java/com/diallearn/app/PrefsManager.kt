package com.diallearn.app

import android.content.Context
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class PrefsManager(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("diallearn_prefs", Context.MODE_PRIVATE)

    companion object {
        const val MODE_GUIDED = 0
        const val MODE_HINT = 1
        const val MODE_MEMORY = 2

        const val VOICE_TELUGU_FULL = 0
        const val VOICE_TELUGU_ENG_DIGITS = 1
        const val VOICE_ENGLISH = 2

        const val GROUP_5_5 = 0
        const val GROUP_3_3_4 = 1

        const val WIDGET_SECRET_CORNER = 0
        const val WIDGET_BIOMETRIC = 1
        const val WIDGET_DIRECT = 2

        val EMERGENCY_CARDS = listOf(
            PhoneCard(
                id = "em_police",
                emoji = "🚓",
                labelTe = "పోలీస్",
                labelEn = "Police",
                number = "100",
                meaningTe = "పోలీస్ సహాయం కోసం నంబర్ కొట్టు!",
                meaningEn = "Dial 100 for Police help!",
                isEmergency = true
            ),
            PhoneCard(
                id = "em_ambulance",
                emoji = "🚑",
                labelTe = "ఆంబులెన్స్",
                labelEn = "Ambulance",
                number = "108",
                meaningTe = "ఆంబులెన్స్ సహాయం కోసం నంబర్ కొట్టు!",
                meaningEn = "Dial 108 for Ambulance!",
                isEmergency = true
            ),
            PhoneCard(
                id = "em_fire",
                emoji = "🚒",
                labelTe = "ఫైర్ ఇంజిన్",
                labelEn = "Fire Engine",
                number = "101",
                meaningTe = "ఫైర్ ఇంజిన్ సహాయం కోసం నంబర్ కొట్టు!",
                meaningEn = "Dial 101 for Fire help!",
                isEmergency = true
            )
        )
    }

    var isProtectionEnabled: Boolean
        get() = prefs.getBoolean("protection_enabled", false)
        set(value) {
            prefs.edit().putBoolean("protection_enabled", value).apply()
            if (!value) {
                unlockExpiryElapsedMs = 0L
            }
        }

    var lockIntervalMinutes: Int
        get() = prefs.getInt("lock_interval_min", 2).coerceIn(1, 15)
        set(value) = prefs.edit().putInt("lock_interval_min", value.coerceIn(1, 15)).apply()

    var learningMode: Int
        get() = prefs.getInt("learning_mode", MODE_GUIDED)
        set(value) = prefs.edit().putInt("learning_mode", value).apply()

    var voiceMode: Int
        get() = prefs.getInt("voice_mode", VOICE_TELUGU_ENG_DIGITS)
        set(value) = prefs.edit().putInt("voice_mode", value).apply()

    var groupingMode: Int
        get() = prefs.getInt("grouping_mode", GROUP_5_5)
        set(value) = prefs.edit().putInt("grouping_mode", value).apply()

    var widgetToggleMode: Int
        get() = prefs.getInt("widget_toggle_mode", WIDGET_SECRET_CORNER)
        set(value) = prefs.edit().putInt("widget_toggle_mode", value).apply()

    var toddlerFriendlyErrors: Boolean
        get() = prefs.getBoolean("toddler_friendly_errors", true)
        set(value) = prefs.edit().putBoolean("toddler_friendly_errors", value).apply()

    var protectSettingsApp: Boolean
        get() = prefs.getBoolean("protect_settings_app", true)
        set(value) = prefs.edit().putBoolean("protect_settings_app", value).apply()

    var emergencyCardsEnabled: Boolean
        get() = prefs.getBoolean("emergency_cards_enabled", true)
        set(value) = prefs.edit().putBoolean("emergency_cards_enabled", value).apply()

    var rotateFamilyNumbers: Boolean
        get() = prefs.getBoolean("rotate_family_numbers", false)
        set(value) = prefs.edit().putBoolean("rotate_family_numbers", value).apply()

    var hasCompletedFirstSetup: Boolean
        get() = prefs.getBoolean("first_setup_done", false)
        set(value) = prefs.edit().putBoolean("first_setup_done", value).apply()

    var lockedPackages: Set<String>
        get() = prefs.getStringSet("locked_packages", emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet("locked_packages", value).apply()

    var unlockExpiryElapsedMs: Long
        get() = prefs.getLong("unlock_expiry_elapsed_ms", 0L)
        set(value) = prefs.edit().putLong("unlock_expiry_elapsed_ms", value).apply()

    var lastBlockedPackage: String
        get() = prefs.getString("last_blocked_pkg", "") ?: ""
        set(value) = prefs.edit().putString("last_blocked_pkg", value).apply()

    fun isCurrentlyUnlocked(): Boolean {
        val expiry = unlockExpiryElapsedMs
        return expiry > 0L && SystemClock.elapsedRealtime() < expiry
    }

    fun startUnlockWindow() {
        val durationMs = lockIntervalMinutes * 60_000L
        unlockExpiryElapsedMs = SystemClock.elapsedRealtime() + durationMs
    }

    fun forceRelockNow() {
        unlockExpiryElapsedMs = 0L
    }

    fun getFamilyCards(): MutableList<PhoneCard> {
        val raw = prefs.getString("family_cards_json", null)
        if (raw.isNullOrBlank()) {
            val defaultList = mutableListOf(
                PhoneCard(
                    id = UUID.randomUUID().toString(),
                    emoji = "👨",
                    labelTe = "నాన్న",
                    labelEn = "Dad",
                    number = "9876543210",
                    meaningTe = "నాన్న ఫోన్ నంబర్ కొట్టు!",
                    meaningEn = "Type Dad's phone number!"
                )
            )
            saveFamilyCards(defaultList)
            return defaultList
        }
        val list = mutableListOf<PhoneCard>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    PhoneCard(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        emoji = obj.optString("emoji", "👨"),
                        labelTe = obj.optString("labelTe", "నాన్న"),
                        labelEn = obj.optString("labelEn", "Dad"),
                        number = obj.optString("number", "9876543210"),
                        meaningTe = obj.optString("meaningTe", ""),
                        meaningEn = obj.optString("meaningEn", ""),
                        isEmergency = false
                    )
                )
            }
        } catch (_: Exception) {
        }
        if (list.isEmpty()) {
            list.add(
                PhoneCard(
                    id = UUID.randomUUID().toString(),
                    emoji = "👨",
                    labelTe = "నాన్న",
                    labelEn = "Dad",
                    number = "9876543210",
                    meaningTe = "నాన్న ఫోన్ నంబర్ కొట్టు!",
                    meaningEn = "Type Dad's phone number!"
                )
            )
        }
        return list
    }

    fun saveFamilyCards(cards: List<PhoneCard>) {
        val arr = JSONArray()
        for (c in cards) {
            val obj = JSONObject().apply {
                put("id", c.id)
                put("emoji", c.emoji)
                put("labelTe", c.labelTe)
                put("labelEn", c.labelEn)
                put("number", c.number)
                put("meaningTe", c.meaningTe)
                put("meaningEn", c.meaningEn)
            }
            arr.put(obj)
        }
        prefs.edit().putString("family_cards_json", arr.toString()).apply()
    }

    fun pickNextCard(): PhoneCard {
        val counter = prefs.getInt("card_pick_counter", 0)
        prefs.edit().putInt("card_pick_counter", counter + 1).apply()

        if (emergencyCardsEnabled && counter > 0 && counter % 4 == 3) {
            val emIndex = (counter / 4) % EMERGENCY_CARDS.size
            return EMERGENCY_CARDS[emIndex]
        }

        val family = getFamilyCards()
        if (!rotateFamilyNumbers || family.size == 1) {
            return family.first()
        }
        val idx = prefs.getInt("family_rotate_idx", 0) % family.size
        prefs.edit().putInt("family_rotate_idx", idx + 1).apply()
        return family[idx]
    }

    fun recordUnlockSuccess(usedHint: Boolean) {
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val savedDate = prefs.getString("stat_date", "")
        val todayCount = if (savedDate == todayKey) prefs.getInt("stat_today", 0) + 1 else 1
        val totalCount = prefs.getInt("stat_total", 0) + 1
        val streak = if (usedHint) 0 else prefs.getInt("stat_streak", 0) + 1

        prefs.edit()
            .putString("stat_date", todayKey)
            .putInt("stat_today", todayCount)
            .putInt("stat_total", totalCount)
            .putInt("stat_streak", streak)
            .apply()
    }

    fun getProgressSummary(): String {
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val savedDate = prefs.getString("stat_date", "")
        val today = if (savedDate == todayKey) prefs.getInt("stat_today", 0) else 0
        val total = prefs.getInt("stat_total", 0)
        val streak = prefs.getInt("stat_streak", 0)
        return "Today: $today unlocks · Total: $total · No-Hint Streak: $streak"
    }
}
