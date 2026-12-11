package app.nox.vpn.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.nox.vpn.domain.ProfileConfigParser
import app.nox.vpn.domain.ProfileImportException
import app.nox.vpn.domain.ImportProblem
import app.nox.vpn.domain.Profile
import app.nox.vpn.domain.ProfileRepository
import app.nox.vpn.domain.ProfileSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypted local profiles plus one atomic API-session/server-cache record. */
class LocalProfileRepository(context: Context, private val parser: ProfileConfigParser) : ProfileRepository {
    private val file = File(context.noBackupFilesDir, "profiles.enc")
    private val lock = Mutex()
    private var directory: JSONObject = JSONObject()
    private var loaded = false
    private val mutableProfiles = MutableStateFlow<List<Profile>>(emptyList())
    private val mutableSelected = MutableStateFlow<String?>(null)
    override val profiles = mutableProfiles.asStateFlow()
    override val selectedId = mutableSelected.asStateFlow()
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return (store.getKey("nox.profiles", null) as? SecretKey) ?: KeyGenerator
            .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder("nox.profiles",
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            }.generateKey()
    }

    override suspend fun load() = withContext(Dispatchers.IO) {
        lock.withLock {
            loaded = false
            if (!file.exists()) {
                loaded = true
                return@withLock
            }
            val encrypted = JSONObject(file.readText())
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128,
                Base64.decode(encrypted.getString("iv"), Base64.NO_WRAP)))
            val root = JSONObject(String(cipher.doFinal(Base64.decode(encrypted.getString("data"), Base64.NO_WRAP))))
            val items = root.getJSONArray("profiles")
            mutableProfiles.value = (0 until items.length()).map {
                val p = items.getJSONObject(it)
                Profile(p.getString("id"), p.getString("name"), p.getString("protocol"), p.getString("config"),
                    parser.parse(p.getString("config")).cores,
                    runCatching { ProfileSource.valueOf(p.optString("source")) }.getOrDefault(ProfileSource.Clipboard),
                    p.optString("country"), p.optString("location"))
            }
            directory = root.optJSONObject("directory") ?: JSONObject()
            mutableSelected.value = root.optString("selected").takeIf { id -> profiles.value.any { it.id == id } }
                ?: profiles.value.firstOrNull()?.id
            loaded = true
        }
    }

    override suspend fun import(text: String): Profile = withContext(Dispatchers.IO) {
        lock.withLock {
            val raw = text.trim()
            if (raw.isEmpty()) throw ProfileImportException(ImportProblem.Empty)
            if (raw.length > 512_000) throw ProfileImportException(ImportProblem.TooLarge)
            profiles.value.firstOrNull { it.source == ProfileSource.Clipboard && it.config == raw }?.let {
                persist(profiles.value, it.id)
                return@withLock it
            }
            if (profiles.value.count { it.source == ProfileSource.Clipboard } >= 50)
                throw ProfileImportException(ImportProblem.LimitReached)
            val parsed = parser.parse(raw)
            val profile = Profile(UUID.randomUUID().toString(), parsed.name.take(64), parsed.protocol, raw, parsed.cores)
            persist(profiles.value + profile, profile.id)
            profile
        }
    }

    override suspend fun select(id: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            require(profiles.value.any { it.id == id })
            persist(profiles.value, id)
        }
    }
    override suspend fun remove(id: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            require(profiles.value.none { it.id == id && it.source == ProfileSource.Api })
            val remaining = profiles.value.filterNot { it.id == id }
            persist(remaining, if (selectedId.value == id) remaining.firstOrNull()?.id else selectedId.value)
        }
    }
    internal suspend fun directorySnapshot(): JSONObject = withContext(Dispatchers.IO) {
        lock.withLock { JSONObject(directory.toString()) }
    }

    /** Session credentials and their server cache are committed in ONE encrypted atomic file. */
    internal suspend fun replaceDirectory(
        servers: List<Profile>,
        metadata: JSONObject,
        selectRemote: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        lock.withLock {
            require(servers.size <= 50 && servers.all { it.source == ProfileSource.Api })
            require(servers.map { it.id }.distinct().size == servers.size)
            val items = profiles.value.filter { it.source == ProfileSource.Clipboard } + servers
            val selected = if (selectRemote) servers.firstOrNull()?.id ?: items.firstOrNull()?.id
                else selectedId.value?.takeIf { id -> items.any { it.id == id } }
                    ?: servers.firstOrNull()?.id ?: items.firstOrNull()?.id
            persist(items, selected, metadata)
        }
    }

    private fun persist(items: List<Profile>, selected: String?, metadata: JSONObject = directory) {
        check(loaded) { "Profile storage must be successfully loaded before writing" }
        val root = JSONObject().put("selected", selected.orEmpty()).put("profiles", JSONArray().apply {
            items.forEach { put(JSONObject().put("id", it.id).put("name", it.name)
                .put("protocol", it.protocol).put("config", it.config).put("source", it.source.name)
                .put("country", it.countryCode).put("location", it.location)) }
        }).put("directory", metadata)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val bytes = cipher.doFinal(root.toString().toByteArray())
        val envelope = JSONObject().put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)).toString().toByteArray()
        val atomic = android.util.AtomicFile(file)
        val stream = atomic.startWrite()
        try { stream.write(envelope); atomic.finishWrite(stream) }
        catch (e: Exception) { atomic.failWrite(stream); throw e }
        mutableProfiles.value = items
        mutableSelected.value = selected
        directory = JSONObject(metadata.toString())
    }
}
