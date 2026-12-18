package app.nox.vpn

internal object ReleaseVersion {
    fun isNewer(remote: String, local: String): Boolean {
        fun parts(value: String): List<Int>? {
            if (!value.matches(Regex("\\d+\\.\\d+\\.\\d+"))) return null
            return value.split('.').map { it.toIntOrNull() ?: return null }
        }
        val candidate = parts(remote.removePrefix("v")) ?: return false
        val installed = parts(local) ?: return false
        return candidate.zip(installed).firstOrNull { it.first != it.second }
            ?.let { it.first > it.second } ?: false
    }
}
