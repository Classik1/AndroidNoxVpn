package app.nox.vpn.domain

data class ParsedProfile(val name: String, val protocol: String, val cores: List<VpnCore>)
enum class ImportProblem { Empty, TooLarge, LimitReached, Invalid, Unsupported }
class ProfileImportException(val problem: ImportProblem) : IllegalArgumentException(problem.name)

/** Parsing belongs to the engine adapter, not to storage or presentation. */
fun interface ProfileConfigParser {
    fun parse(input: String): ParsedProfile
}
