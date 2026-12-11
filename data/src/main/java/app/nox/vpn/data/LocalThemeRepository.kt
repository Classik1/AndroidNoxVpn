package app.nox.vpn.data

import android.content.Context
import app.nox.vpn.domain.AppTheme
import app.nox.vpn.domain.ThemeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class LocalThemeRepository(context: Context) : ThemeRepository {
    private val preferences = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(
        runCatching { AppTheme.valueOf(preferences.getString("theme", null).orEmpty()) }
            .getOrDefault(AppTheme.System)
    )
    override val theme = mutable.asStateFlow()
    override fun select(theme: AppTheme) {
        preferences.edit().putString("theme", theme.name).apply()
        mutable.value = theme
    }
}
