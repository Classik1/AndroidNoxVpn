package app.nox.vpn.feature.main

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.nox.vpn.domain.*
import app.nox.vpn.uikit.NoxThemeMode

internal fun AppTheme.toUiTheme() = when (this) {
    AppTheme.System -> NoxThemeMode.System
    AppTheme.Light -> NoxThemeMode.Light
    AppTheme.Dark -> NoxThemeMode.Dark
    AppTheme.Midnight -> NoxThemeMode.Midnight
}

@Composable
internal fun coreLabel(core: VpnCore) = stringResource(when (core) {
    VpnCore.Hiddify -> R.string.core_hiddify
    VpnCore.Xray -> R.string.core_xray
})

@Composable
internal fun themeLabel(theme: AppTheme) = stringResource(when (theme) {
    AppTheme.System -> R.string.theme_system
    AppTheme.Light -> R.string.theme_light
    AppTheme.Dark -> R.string.theme_dark
    AppTheme.Midnight -> R.string.theme_midnight
})

@Composable
internal fun Profile.displayName() = name.ifBlank { stringResource(R.string.profile_default) }

@Composable
internal fun NoxMessage.text(): String = stringResource(when (this) {
    NoxMessage.ProfileImported -> R.string.message_imported
    NoxMessage.StorageReadFailed -> R.string.message_storage_failed
    NoxMessage.SelectFailed -> R.string.message_select_failed
    NoxMessage.DeleteFailed -> R.string.message_delete_failed
    NoxMessage.LaunchDenied -> R.string.message_launch_denied
    NoxMessage.PermissionDenied -> R.string.message_permission_denied
    is NoxMessage.ImportFailed -> when (problem) {
        ImportProblem.Empty -> R.string.message_clipboard_empty
        ImportProblem.TooLarge -> R.string.message_config_large
        ImportProblem.LimitReached -> R.string.message_profile_limit
        ImportProblem.Invalid -> R.string.message_config_invalid
        ImportProblem.Unsupported -> R.string.message_config_unsupported
    }
})

@Composable
internal fun DirectoryProblem.text() = stringResource(when (this) {
    DirectoryProblem.EndpointMissing -> R.string.directory_error_endpoint_missing
    DirectoryProblem.EndpointInvalid -> R.string.directory_error_endpoint_invalid
    DirectoryProblem.NicknameInvalid -> R.string.directory_error_nickname
    DirectoryProblem.ProfileNotFound -> R.string.directory_error_profile
    DirectoryProblem.Unauthorized -> R.string.directory_error_session
    DirectoryProblem.RateLimited -> R.string.directory_error_rate
    DirectoryProblem.Network -> R.string.directory_error_network
    DirectoryProblem.InvalidResponse -> R.string.directory_error_response
    DirectoryProblem.Storage -> R.string.directory_error_storage
})
