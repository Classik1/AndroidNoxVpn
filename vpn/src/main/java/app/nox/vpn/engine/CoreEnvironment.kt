package app.nox.vpn.engine

import android.content.Context
import com.hiddify.core.libbox.Libbox
import com.hiddify.core.libbox.SetupOptions
import java.io.File
import java.util.UUID

object CoreEnvironment {
    private var prepared = false
    @Synchronized fun prepare(context: Context) {
        if (prepared) return
        val directory = File(context.noBackupFilesDir, "core").apply { mkdirs() }
        Libbox.setup(SetupOptions().apply {
            basePath = directory.absolutePath
            workingPath = directory.absolutePath
            tempPath = context.cacheDir.absolutePath
            commandServerListenPort = 0
            commandServerSecret = UUID.randomUUID().toString()
            fixAndroidStack = true
        })
        prepared = true
    }
}
