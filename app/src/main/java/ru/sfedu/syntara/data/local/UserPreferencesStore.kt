package ru.sfedu.syntara.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ru.sfedu.syntara.domain.model.AiProvider
import ru.sfedu.syntara.domain.model.CefrLevel
import ru.sfedu.syntara.domain.model.SpeechAccent
import ru.sfedu.syntara.domain.model.ThemePreference

class UserPreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themePreference = MutableStateFlow(readTheme())
    val themePreference: StateFlow<ThemePreference> = _themePreference.asStateFlow()

    private val _dailyGoalWords = MutableStateFlow(prefs.getInt(KEY_DAILY_GOAL, DEFAULT_DAILY_GOAL))
    val dailyGoalWords: StateFlow<Int> = _dailyGoalWords.asStateFlow()

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean(KEY_DYNAMIC_COLOR, false))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _userLevel = MutableStateFlow(CefrLevel.fromCode(prefs.getString(KEY_USER_LEVEL, CefrLevel.A2.code)))
    val userLevel: StateFlow<CefrLevel> = _userLevel.asStateFlow()

    private val _placementCompleted = MutableStateFlow(prefs.getBoolean(KEY_PLACEMENT_COMPLETED, false))
    val placementCompleted: StateFlow<Boolean> = _placementCompleted.asStateFlow()

    private val _speechAccent = MutableStateFlow(SpeechAccent.fromCode(prefs.getString(KEY_SPEECH_ACCENT, SpeechAccent.US.code)))
    val speechAccent: StateFlow<SpeechAccent> = _speechAccent.asStateFlow()

    private val _installedRemotePacks = MutableStateFlow(readInstalledRemotePacks())
    val installedRemotePacks: StateFlow<Map<String, Int>> = _installedRemotePacks.asStateFlow()

    private val _aiProvider = MutableStateFlow(AiProvider.fromCode(prefs.getString(KEY_AI_PROVIDER, AiProvider.FREE_AUTO.code)))
    val aiProvider: StateFlow<AiProvider> = _aiProvider.asStateFlow()

    private val _aiApiKey = MutableStateFlow(prefs.getString(KEY_AI_API_KEY, "").orEmpty())
    val aiApiKey: StateFlow<String> = _aiApiKey.asStateFlow()

    fun setThemePreference(preference: ThemePreference) {
        prefs.edit().putString(KEY_THEME, preference.name).apply()
        _themePreference.value = preference
    }

    fun setDailyGoalWords(goal: Int) {
        val clamped = goal.coerceIn(5, 100)
        prefs.edit().putInt(KEY_DAILY_GOAL, clamped).apply()
        _dailyGoalWords.value = clamped
    }

    fun setDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
        _dynamicColor.value = enabled
    }

    fun setUserLevel(level: CefrLevel, markPlacementCompleted: Boolean = true) {
        prefs.edit()
            .putString(KEY_USER_LEVEL, level.code)
            .apply {
                if (markPlacementCompleted) {
                    putBoolean(KEY_PLACEMENT_COMPLETED, true)
                }
            }
            .apply()
        _userLevel.value = level
        if (markPlacementCompleted) {
            _placementCompleted.value = true
        }
    }

    fun getContentPackVersion(): Int = prefs.getInt(KEY_CONTENT_PACK_VERSION, 0)

    fun setContentPackVersion(version: Int) {
        prefs.edit().putInt(KEY_CONTENT_PACK_VERSION, version).apply()
    }

    fun setSpeechAccent(accent: SpeechAccent) {
        prefs.edit().putString(KEY_SPEECH_ACCENT, accent.code).apply()
        _speechAccent.value = accent
    }

    fun markRemotePackInstalled(packId: String, version: Int) {
        val updated = _installedRemotePacks.value.toMutableMap().apply {
            this[packId.trim()] = version
        }
        val serialized = updated.entries.joinToString(";") { "${it.key}:${it.value}" }
        prefs.edit().putString(KEY_INSTALLED_REMOTE_PACKS, serialized).apply()
        _installedRemotePacks.value = updated
    }

    fun setAiProvider(provider: AiProvider) {
        prefs.edit().putString(KEY_AI_PROVIDER, provider.code).apply()
        _aiProvider.value = provider
    }

    fun setAiApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        prefs.edit().putString(KEY_AI_API_KEY, cleaned).apply()
        _aiApiKey.value = cleaned
    }

    fun getWidgetCardId(): Long = prefs.getLong(KEY_WIDGET_CARD_ID, -1L)

    fun setWidgetCardId(cardId: Long) {
        prefs.edit().putLong(KEY_WIDGET_CARD_ID, cardId).apply()
    }

    private fun readInstalledRemotePacks(): Map<String, Int> {
        val raw = prefs.getString(KEY_INSTALLED_REMOTE_PACKS, "").orEmpty()
        if (raw.isBlank()) return emptyMap()
        return raw.split(";")
            .mapNotNull { entry ->
                val parts = entry.split(":")
                if (parts.size == 2) {
                    val id = parts[0].trim()
                    val ver = parts[1].trim().toIntOrNull()
                    if (id.isNotEmpty() && ver != null) id to ver else null
                } else null
            }
            .toMap()
    }

    private fun readTheme(): ThemePreference {
        val raw = prefs.getString(KEY_THEME, ThemePreference.SYSTEM.name)
        return runCatching { ThemePreference.valueOf(raw ?: ThemePreference.SYSTEM.name) }
            .getOrDefault(ThemePreference.SYSTEM)
    }

    companion object {
        private const val PREFS_NAME = "syntara_user_prefs"
        private const val KEY_THEME = "theme_preference"
        private const val KEY_DAILY_GOAL = "daily_goal_words"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_USER_LEVEL = "user_cefr_level"
        private const val KEY_PLACEMENT_COMPLETED = "placement_completed"
        private const val KEY_CONTENT_PACK_VERSION = "content_pack_version"
        private const val KEY_SPEECH_ACCENT = "speech_accent"
        private const val KEY_INSTALLED_REMOTE_PACKS = "installed_remote_packs"
        private const val KEY_AI_PROVIDER = "ai_provider"
        private const val KEY_AI_API_KEY = "ai_api_key"
        private const val KEY_WIDGET_CARD_ID = "widget_current_card_id"
        private const val DEFAULT_DAILY_GOAL = 15
    }
}
