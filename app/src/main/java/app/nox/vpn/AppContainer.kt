package app.nox.vpn

import android.content.Context
import app.nox.vpn.data.LocalProfileRepository
import app.nox.vpn.data.LocalThemeRepository
import app.nox.vpn.data.LocalCoreSettingsRepository
import app.nox.vpn.domain.CoreSettingsRepository
import app.nox.vpn.domain.ProfileRepository
import app.nox.vpn.domain.ThemeRepository
import app.nox.vpn.domain.VpnRepository
import app.nox.vpn.engine.AndroidVpnRepository
import app.nox.vpn.engine.NativeProfileConfigParser
import app.nox.vpn.data.ApiServerDirectoryRepository
import app.nox.vpn.domain.ServerDirectoryRepository

/** The only place that knows the concrete storage and native-engine adapters. */
class AppContainer(context: Context) {
    private val applicationContext = context.applicationContext
    private val parser = NativeProfileConfigParser()
    private val profileCache = LocalProfileRepository(applicationContext, parser)
    val profiles: ProfileRepository = profileCache
    val directory: ServerDirectoryRepository = ApiServerDirectoryRepository(profileCache, parser, BuildConfig.API_BASE_URL)
    val vpn: VpnRepository = AndroidVpnRepository(applicationContext)
    val themes: ThemeRepository = LocalThemeRepository(applicationContext)
    val coreSettings: CoreSettingsRepository = LocalCoreSettingsRepository(applicationContext)
}
