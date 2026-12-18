package app.nox.vpn.engine

import android.content.Context
import android.content.pm.PackageManager
import android.net.VpnService

/** Snapshot once per connection; editing settings never tears down an active tunnel. */
object SplitTunnel {
    private const val FILE = "split_tunnel"
    fun excluded(context: Context): Set<String> =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getStringSet("excluded", emptySet())
            .orEmpty().toSet()

    fun save(context: Context, packages: Set<String>) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putStringSet("excluded", packages.toSet()).apply()
    }

    fun apply(builder: VpnService.Builder, packages: Set<String>) {
        packages.sorted().forEach { name ->
            try {
                builder.addDisallowedApplication(name)
            } catch (_: PackageManager.NameNotFoundException) {
                // Uninstalled since selection. Keep the remaining exclusions.
            }
        }
    }
}
