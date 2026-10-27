package ru.sfedu.syntara.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ru.sfedu.syntara.domain.model.ThemePreference

class UserPreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themePreference = MutableStateFlow(readTheme())
    val themePreference: StateFlow<ThemePreference> = _themePreference.asStateFlow()

    private val _dailyGoalWords = MutableStateFlow(prefs.getInt(KEY_DAILY_GOAL, DEFAULT_DAILY_GOAL))
    val dailyGoalWords: StateFlow<Int> = _dailyGoalWords.asStateFlow()

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean(KEY_DYNAMIC_COLOR, false))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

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
        private const val DEFAULT_DAILY_GOAL = 15
    }
}
