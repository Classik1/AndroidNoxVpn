package app.nox.vpn

import android.app.Application

class NoxApplication : Application() {
    val container by lazy { AppContainer(this) }
}
