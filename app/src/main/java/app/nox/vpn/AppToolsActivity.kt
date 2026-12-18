package app.nox.vpn

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import app.nox.vpn.engine.SplitTunnel
import app.nox.vpn.uikit.NoxTheme
import app.nox.vpn.uikit.NoxThemeMode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppToolsActivity : ComponentActivity() {
    private data class InstalledApp(val name: String, val id: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val theme by (application as NoxApplication).container.themes.theme.collectAsStateWithLifecycle()
            NoxTheme(NoxThemeMode.valueOf(theme.name)) {
                val scope = rememberCoroutineScope()
                var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
                var loaded by remember { mutableStateOf(false) }
                var selected by remember { mutableStateOf(SplitTunnel.excluded(this)) }
                var query by rememberSaveable { mutableStateOf("") }
                var busy by remember { mutableStateOf(false) }
                var message by remember { mutableStateOf<String?>(null) }
                var release by remember { mutableStateOf<AppRelease?>(null) }
                val prefs = remember { getSharedPreferences("updates", MODE_PRIVATE) }
                var automatic by remember { mutableStateOf(prefs.getBoolean("automatic", true)) }
                LaunchedEffect(Unit) {
                    apps = withContext(Dispatchers.IO) {
                        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        @Suppress("DEPRECATION")
                        val visible = packageManager.queryIntentActivities(launcher, 0)
                            .associate { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
                        (visible.keys + selected).filter { it != packageName }.map { id ->
                            InstalledApp(visible[id] ?: id, id)
                        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
                    }
                    loaded = true
                }
                val filtered = remember(apps, query) {
                    apps.filter { it.name.contains(query, true) || it.id.contains(query, true) }
                }
                Surface(Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier.safeDrawingPadding().imePadding().fillMaxSize(),
                        contentPadding = PaddingValues(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            TextButton(onClick = { finish() }) { Text(stringResource(R.string.tools_back)) }
                            Text(stringResource(R.string.tools_title), style = MaterialTheme.typography.headlineSmall)
                        }
                        item {
                            Text(stringResource(R.string.updates_title), style = MaterialTheme.typography.titleLarge)
                            Row {
                                Text(stringResource(R.string.updates_automatic), Modifier.weight(1f))
                                Switch(automatic, onCheckedChange = {
                                    automatic = it
                                    prefs.edit().putBoolean("automatic", it).apply()
                                })
                            }
                            Text(stringResource(R.string.updates_current, BuildConfig.VERSION_NAME))
                            OutlinedButton(enabled = !busy, onClick = {
                                busy = true
                                release = null
                                message = null
                                scope.launch {
                                    try {
                                        release = ReleaseUpdater(this@AppToolsActivity).check()
                                        message = getString(if (release == null) R.string.updates_latest else R.string.updates_ready)
                                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                    catch (_: Exception) { message = getString(R.string.updates_error) }
                                    finally { busy = false }
                                }
                            }) { Text(stringResource(R.string.updates_check)) }
                            release?.let { available ->
                                Button(enabled = !busy, onClick = {
                                    if (!packageManager.canRequestPackageInstalls()) {
                                        startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                            Uri.parse("package:$packageName")))
                                    } else {
                                        busy = true
                                        message = null
                                        scope.launch {
                                            try {
                                                val file = ReleaseUpdater(this@AppToolsActivity).download(available)
                                                val uri = FileProvider.getUriForFile(this@AppToolsActivity, "$packageName.updates", file)
                                                startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                                            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                            catch (_: Exception) { message = getString(R.string.updates_error) }
                                            finally { busy = false }
                                        }
                                    }
                                }) { Text(stringResource(R.string.updates_install, available.version)) }
                            }
                            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                            message?.let { Text(it) }
                        }
                        item {
                            HorizontalDivider()
                            Text(stringResource(R.string.split_title), style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(R.string.split_description))
                            Text(stringResource(R.string.split_selected, selected.size))
                            OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.split_search)) },
                                modifier = Modifier.fillMaxWidth(), singleLine = true)
                            if (!loaded) LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        items(filtered, key = { it.id }, contentType = { "application" }) { app ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(app.name)
                                    Text(app.id, style = MaterialTheme.typography.bodySmall)
                                }
                                Checkbox(app.id in selected, onCheckedChange = { checked ->
                                    selected = if (checked) selected + app.id else selected - app.id
                                    SplitTunnel.save(this@AppToolsActivity, selected)
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}
