package app.nox.vpn.data

import app.nox.vpn.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException

class ApiServerDirectoryRepository(
    private val cache: LocalProfileRepository,
    private val parser: ProfileConfigParser,
    private val defaultEndpoint: String = "",
) : ServerDirectoryRepository {
    private val client = DirectoryHttpClient()
    private val mutex = Mutex()
    private val mutable = MutableStateFlow(DirectoryState(endpoint = defaultEndpoint))
    override val state = mutable.asStateFlow()
    private var session = JSONObject()

    override suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            session = cache.directorySnapshot()
            val endpoint = session.optString("endpoint").ifBlank { defaultEndpoint }
            val nickname = session.optString("nickname").takeIf { it.isNotBlank() }
            if (nickname != null && (session.optLong("expires_at") <= System.currentTimeMillis() / 1000 ||
                session.optString("token").isBlank())) {
                clearSession(endpoint)
                mutable.value = mutable.value.copy(problem = DirectoryProblem.Unauthorized)
            } else {
                mutable.value = DirectoryState(
                    endpoint = endpoint, nickname = nickname,
                    displayName = session.optString("display_name"),
                    syncedAt = session.optLong("synced_at").takeIf { it > 0 },
                    localMode = session.optBoolean("local_mode"),
                )
            }
        }
    }

    override suspend fun open(endpoint: String, nickname: String) = perform {
        val base = client.endpoint(endpoint)
        val canonical = Nickname.canonical(nickname)
        val response = try {
            client.request(base, "/v1/profile/open", "POST", body = JSONObject().put("nickname", canonical))
        } catch (error: DirectoryException) {
            if (error.problem == DirectoryProblem.ProfileNotFound &&
                mutable.value.nickname == canonical && mutable.value.endpoint == base) {
                throw DirectoryException(DirectoryProblem.Unauthorized)
            }
            throw error
        }
        val token = response.getString("session_token")
        val expires = response.getLong("expires_at")
        val now = System.currentTimeMillis() / 1000
        if (token.length !in 32..256 || !token.matches(Regex("^[A-Za-z0-9_-]+$")) ||
            expires !in (now + 1)..(now + 31 * 86400)) throw DirectoryException(DirectoryProblem.InvalidResponse)
        commit(response, base, canonical, token, expires, selectRemote = true)
    }

    override suspend fun refresh() = perform {
        val nickname = mutable.value.nickname ?: return@perform
        if (session.optLong("expires_at") <= System.currentTimeMillis() / 1000) {
            throw DirectoryException(DirectoryProblem.Unauthorized)
        }
        val base = client.endpoint(mutable.value.endpoint)
        val response = client.request(base, "/v1/me/servers", token = session.getString("token"))
        commit(response, base, nickname, session.getString("token"), session.getLong("expires_at"), false)
    }

    private suspend fun commit(response: JSONObject, endpoint: String, nickname: String,
        token: String, expires: Long, selectRemote: Boolean) {
        val account = response.getJSONObject("profile")
        if (account.getString("nickname") != nickname) throw DirectoryException(DirectoryProblem.InvalidResponse)
        val rows = response.getJSONArray("servers")
        if (rows.length() > 50) throw DirectoryException(DirectoryProblem.InvalidResponse)
        val servers = (0 until rows.length()).map { index ->
            val row = rows.getJSONObject(index)
            val identifier = row.getString("id")
            val raw = row.getString("config").trim()
            val name = row.getString("name").trim()
            if (identifier.length !in 1..64 || !identifier.matches(Regex("^[A-Za-z0-9_-]+$")) ||
                raw.length !in 1..65_536 || name.length !in 1..64) {
                throw DirectoryException(DirectoryProblem.InvalidResponse)
            }
            val parsed = try { parser.parse(raw) }
                catch (_: Exception) { throw DirectoryException(DirectoryProblem.InvalidResponse) }
            val country = row.optString("country_code")
            val location = row.optString("location")
            if (country.isNotEmpty() && !country.matches(Regex("^[A-Z]{2}$")) || location.length > 64)
                throw DirectoryException(DirectoryProblem.InvalidResponse)
            Profile("api:$identifier", name, parsed.protocol, raw, parsed.cores,
                ProfileSource.Api, country, location)
        }
        if (servers.map { it.id }.distinct().size != servers.size) throw DirectoryException(DirectoryProblem.InvalidResponse)
        val display = account.optString("display_name").take(64).ifBlank { nickname }
        val now = System.currentTimeMillis()
        val metadata = JSONObject().put("endpoint", endpoint).put("nickname", nickname)
            .put("display_name", display).put("token", token).put("expires_at", expires).put("synced_at", now)
        cache.replaceDirectory(servers, metadata, selectRemote)
        session = metadata
        mutable.value = DirectoryState(endpoint, nickname, display, syncedAt = now)
    }

    override suspend fun logout() = perform {
        val endpoint = mutable.value.endpoint
        if (session.has("token")) {
            runCatching { client.request(endpoint, "/v1/profile/session", "DELETE",
                token = session.getString("token"), timeout = 3_000) }
        }
        clearSession(endpoint)
    }

    override suspend fun useLocalMode() = perform {
        val metadata = JSONObject().put("endpoint", mutable.value.endpoint).put("local_mode", true)
        cache.replaceDirectory(emptyList(), metadata)
        session = metadata
        mutable.value = DirectoryState(endpoint = mutable.value.endpoint, localMode = true)
    }

    private suspend fun clearSession(endpoint: String) {
        val metadata = JSONObject().put("endpoint", endpoint)
        cache.replaceDirectory(emptyList(), metadata)
        session = metadata
        mutable.value = DirectoryState(endpoint = endpoint)
    }

    private suspend fun perform(action: suspend () -> Unit) = withContext(Dispatchers.IO) {
        mutex.withLock {
            mutable.value = mutable.value.copy(loading = true, problem = null)
            try { action() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                val problem = when (error) {
                    is DirectoryException -> error.problem
                    is IOException -> DirectoryProblem.Network
                    is org.json.JSONException -> DirectoryProblem.InvalidResponse
                    else -> DirectoryProblem.Storage
                }
                if (problem == DirectoryProblem.Unauthorized) {
                    try { clearSession(mutable.value.endpoint) }
                    catch (_: Exception) {
                        session = JSONObject().put("endpoint", mutable.value.endpoint)
                        mutable.value = DirectoryState(endpoint = mutable.value.endpoint, problem = DirectoryProblem.Storage)
                        return@withLock
                    }
                }
                mutable.value = mutable.value.copy(problem = problem)
            } finally { mutable.value = mutable.value.copy(loading = false) }
        }
    }
}
