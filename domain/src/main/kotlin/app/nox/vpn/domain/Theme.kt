package app.nox.vpn.domain

import kotlinx.coroutines.flow.StateFlow

enum class AppTheme { System, Light, Dark, Midnight }

interface ThemeRepository {
    val theme: StateFlow<AppTheme>
    fun select(theme: AppTheme)
}
