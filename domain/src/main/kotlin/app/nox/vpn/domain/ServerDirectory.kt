package app.nox.vpn.domain

import kotlinx.coroutines.flow.StateFlow

enum class DirectoryProblem {
    EndpointMissing, EndpointInvalid, NicknameInvalid, ProfileNotFound,
    Unauthorized, RateLimited, Network, InvalidResponse, Storage,
}
class DirectoryException(val problem: DirectoryProblem) : Exception(problem.name)

data class DirectoryState(
    val endpoint: String = "",
    val nickname: String? = null,
    val displayName: String = "",
    val loading: Boolean = false,
    val problem: DirectoryProblem? = null,
    val syncedAt: Long? = null,
    val localMode: Boolean = false,
)

interface ServerDirectoryRepository {
    val state: StateFlow<DirectoryState>
    suspend fun load()
    suspend fun open(endpoint: String, nickname: String)
    suspend fun refresh()
    suspend fun logout()
    suspend fun useLocalMode()
}

object Nickname {
    fun canonical(value: String): String {
        val result = value.trim().lowercase()
        if (!Regex("^[a-z0-9_][a-z0-9_.-]{2,31}$").matches(result)) {
            throw DirectoryException(DirectoryProblem.NicknameInvalid)
        }
        return result
    }
}
