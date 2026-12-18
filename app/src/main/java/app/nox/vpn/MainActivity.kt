package app.nox.vpn

import android.Manifest
import android.content.ClipboardManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.view.WindowCompat
import app.nox.vpn.domain.AppTheme
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import app.nox.vpn.feature.main.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val container = (application as NoxApplication).container
        lifecycleScope.launch {
            val update = try { ReleaseUpdater(this@MainActivity).checkAutomatic() }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { null }
            if (update != null && !isFinishing) android.app.AlertDialog.Builder(this@MainActivity)
                .setTitle(getString(R.string.update_available, update.version))
                .setMessage(R.string.update_prompt)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.tools_open) { _, _ ->
                    startActivity(android.content.Intent(this@MainActivity, AppToolsActivity::class.java))
                }.show()
        }
        setContent {
            val factory = remember {
                viewModelFactory { initializer {
                    NoxViewModel(container.profiles, container.vpn, container.themes, container.coreSettings, container.directory)
                } }
            }
            val vm: NoxViewModel = viewModel(factory = factory)
            val state by vm.state.collectAsStateWithLifecycle()
            val dark = when (state.theme) {
                AppTheme.System -> isSystemInDarkTheme()
                AppTheme.Light -> false
                else -> true
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            val notification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
            val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                if (it.resultCode == RESULT_OK) {
                    vm.connect()
                    if (Build.VERSION.SDK_INT >= 33) notification.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else vm.permissionDenied()
            }
            NoxScreen(state, onImport = {
                val clipboard = getSystemService(ClipboardManager::class.java)
                val text = clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
                vm.import(text)
            }, onConnect = {
                val intent = VpnService.prepare(this)
                if (intent != null) permission.launch(intent) else {
                    vm.connect()
                    if (Build.VERSION.SDK_INT >= 33) notification.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }, onDisconnect = vm::disconnect, onSelect = vm::select, onRemove = vm::remove,
                onDismissMessage = vm::dismissMessage, onTheme = vm::selectTheme,
                onCoreSettingsChange = vm::updateCoreSettings, onResetCoreSettings = vm::resetCoreSettings,
                onOpenProfile = vm::openProfile, onRefreshServers = vm::refreshServers,
                 onLogoutProfile = vm::logoutProfile, onUseLocalMode = vm::useLocalMode,
                 onOpenTools = { startActivity(android.content.Intent(this, AppToolsActivity::class.java)) })
        }
    }
}
