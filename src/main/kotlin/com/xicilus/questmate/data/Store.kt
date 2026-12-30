package com.xicilus.questmate.data

import com.xicilus.questmate.core.Redactor
import com.xicilus.questmate.core.RunBus
import com.xicilus.questmate.core.UpdateInfo
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * All persistence, in the user's config directory (`%APPDATA%\QuestMate` on Windows, `~/.questmate`
 * elsewhere): `prefs.json` for settings/history, `secrets.bin` (AES-256-GCM) for the token, webhook
 * URL and qos_token, and `run.log` for the log.
 */
class Store(dir: File? = null) {
    private val dir: File = dir ?: defaultDir()
    private val prefsFile = File(dir, "prefs.json")
    private val secretsFile = File(dir, "secrets.bin")
    private val logFile = File(dir, "run.log")

    private val prefs = loadPrefs()
    private val secrets = loadSecrets()

    private val _settings = MutableStateFlow(loadSettings())
    private val _profile = MutableStateFlow(loadProfile())
    private val _history = MutableStateFlow(QuestRecord.listFromJson(prefs.optString("history").takeIf { it.isNotEmpty() }))
    private val _disclaimerAccepted = MutableStateFlow(prefs.optBoolean("disclaimer", false))
    private val _hasWebhook = MutableStateFlow(secrets.optString("webhook").isNotEmpty())
    private val _accounts = MutableStateFlow(loadAccounts())

    val settings: StateFlow<Settings> = _settings.asStateFlow()
    val profile: StateFlow<Profile?> = _profile.asStateFlow()
    val accounts: StateFlow<List<Profile>> = _accounts.asStateFlow()
    val history: StateFlow<List<QuestRecord>> = _history.asStateFlow()
    val disclaimerAccepted: StateFlow<Boolean> = _disclaimerAccepted.asStateFlow()
    val hasWebhook: StateFlow<Boolean> = _hasWebhook.asStateFlow()

    init {
        RunBus.verbose = _settings.value.verboseLog
        Redactor.register(secrets.optString("token").takeIf { it.isNotEmpty() })
        Redactor.register(secrets.optString("webhook").takeIf { it.isNotEmpty() })
        Redactor.register(secrets.optString("qos_token").takeIf { it.isNotEmpty() })
    }

    val savedLog: List<String>
        get() {
            val text = runCatching { if (logFile.exists()) logFile.readText() else null }.getOrNull()
                ?: prefs.optString("log", "")
            return text.split('\n').filter { it.isNotBlank() }
        }

    // ── Preferences file ────────────────────────────────────────────────────
    private fun loadPrefs(): JSONObject {
        return runCatching {
            if (prefsFile.exists()) JSONObject(prefsFile.readText()) else JSONObject()
        }.getOrDefault(JSONObject())
    }

    private fun savePrefs() {
        runCatching {
            dir.mkdirs()
            prefsFile.writeText(prefs.toString(2))
        }
    }

    private fun put(key: String, value: Any?) {
        if (value == null) prefs.remove(key) else prefs.put(key, value)
        savePrefs()
    }

    // ── Secrets file (AES-256-GCM, key kept next to it) ─────────────────────
    private fun loadSecrets(): JSONObject {
        return runCatching {
            val raw = secretsFile.readBytes()
            val key = loadKey()
            val iv = raw.copyOfRange(0, 12)
            val ct = raw.copyOfRange(12, raw.size)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            JSONObject(String(c.doFinal(ct), Charsets.UTF_8))
        }.getOrDefault(JSONObject())
    }

    private fun saveSecrets() {
        runCatching {
            dir.mkdirs()
            val key = loadKey()
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            val ct = c.doFinal(secrets.toString().toByteArray(Charsets.UTF_8))
            secretsFile.writeBytes(iv + ct)
        }
    }

    private fun loadKey(): ByteArray {
        val keyFile = File(dir, "secrets.key")
        if (keyFile.exists()) return keyFile.readBytes()
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        dir.mkdirs()
        keyFile.writeBytes(key)
        return key
    }

    private fun secret(key: String): String? = secrets.optString(key).takeIf { it.isNotEmpty() }

    private fun setSecret(key: String, value: String?) {
        Redactor.register(value)
        if (value.isNullOrEmpty()) secrets.remove(key) else secrets.put(key, value)
        saveSecrets()
    }

    // ── Settings ────────────────────────────────────────────────────────────
    private fun loadSettings(): Settings {
        val d = Settings()
        fun bool(k: String, def: Boolean) = if (prefs.has(k)) prefs.optBoolean(k) else def
        fun int(k: String, def: Int) = if (prefs.has(k)) prefs.optInt(k) else def
        fun str(k: String) = prefs.optString(k, "").takeIf { it.isNotEmpty() }
        return Settings(
            theme = runCatching { ThemeMode.valueOf(str("theme") ?: d.theme.name) }.getOrDefault(d.theme),
            autoRun = bool("autoRun", d.autoRun),
            intervalHours = int("intervalHours", d.intervalHours).takeIf { it in RunInterval.OPTIONS } ?: d.intervalHours,
            orbsOnly = bool("orbsOnly", d.orbsOnly),
            notify = bool("notify", d.notify),
            checkUpdates = bool("checkUpdates", d.checkUpdates),
            verboseLog = bool("verboseLog", d.verboseLog),
            backgroundImage = str("backgroundImage"),
            gradient = str("gradient"),
            accent = str("accent"),
            runInBackground = bool("runInBackground", d.runInBackground),
            frosted = bool("frosted", d.frosted),
            liquidGlass = bool("liquidGlass", d.liquidGlass),
            glassOutline = bool("glassOutline", d.glassOutline),
            glassBlurOnly = bool("glassBlurOnly", d.glassBlurOnly),
            optimizeWallpaper = bool("optimizeWallpaper", d.optimizeWallpaper),
            glassTint = int("glassTint", d.glassTint).coerceIn(0, 80),
            glassNoBlur = bool("glassNoBlur", d.glassNoBlur),
            videoHeight = int("videoHeight", d.videoHeight)
        )
    }

    fun saveSettings(s: Settings) {
        _settings.value = s
        put("theme", s.theme.name)
        put("autoRun", s.autoRun)
        put("intervalHours", s.intervalHours)
        put("orbsOnly", s.orbsOnly)
        put("notify", s.notify)
        put("checkUpdates", s.checkUpdates)
        put("verboseLog", s.verboseLog)
        put("backgroundImage", s.backgroundImage)
        put("gradient", s.gradient)
        put("accent", s.accent)
        put("runInBackground", s.runInBackground)
        put("frosted", s.frosted)
        put("liquidGlass", s.liquidGlass)
        put("glassOutline", s.glassOutline)
        put("glassBlurOnly", s.glassBlurOnly)
        put("optimizeWallpaper", s.optimizeWallpaper)
        put("glassTint", s.glassTint)
        put("glassNoBlur", s.glassNoBlur)
        put("videoHeight", s.videoHeight)
        RunBus.verbose = s.verboseLog
    }

    // ── Account ─────────────────────────────────────────────────────────────
    private fun loadProfile(): Profile? {
        val id = prefs.optString("profile_id").takeIf { it.isNotEmpty() } ?: return null
        val name = prefs.optString("profile_name").takeIf { it.isNotBlank() && it != "null" } ?: id
        val avatar = prefs.optString("profile_avatar").takeIf { it.isNotBlank() && it != "null" }
        return Profile(id, name, avatar)
    }

    val token: String? get() = secret("token")

    /** The saved token for a specific account — runs use this so they never depend on the active profile. */
    fun tokenFor(profileId: String?): String? =
        profileId?.let { secret("token_$it") } ?: token

    /** The last qos_token Discord sent in READY; kept per account so sessions resume independently. */
    fun qosToken(accountId: String?): String? =
        accountId?.let { secret("qos_token_$it") ?: secret("qos_token") } ?: secret("qos_token")

    fun setQosToken(accountId: String?, v: String?) {
        if (accountId != null) setSecret("qos_token_$accountId", v) else setSecret("qos_token", v)
    }

    /** The installation_id Discord issued to this install; kept across sign-outs. */
    var installationId: String?
        get() = prefs.optString("installation_id").takeIf { it.isNotEmpty() }
        set(v) = put("installation_id", v?.takeIf { it.isNotEmpty() })

    // ── Saved accounts (multi-account) ─────────────────────────────────────
    private fun loadAccounts(): List<Profile> {
        val arr = prefs.optJSONArray("accounts")
        val list = if (arr == null) emptyList() else (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            Profile(id, o.optString("name").ifBlank { id },
                o.optString("avatar").takeIf { it.isNotBlank() && it != "null" })
        }
        // Migration: installs that signed in before multi-account existed have an active profile
        // but no accounts list — seed it so the switcher shows the current account.
        if (list.isEmpty()) {
            val id = prefs.optString("profile_id").takeIf { it.isNotEmpty() } ?: return emptyList()
            val name = prefs.optString("profile_name").takeIf { it.isNotBlank() && it != "null" } ?: id
            val avatar = prefs.optString("profile_avatar").takeIf { it.isNotBlank() && it != "null" }
            return listOf(Profile(id, name, avatar))
        }
        return list
    }

    private fun saveAccountsList(list: List<Profile>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.username)
                .put("avatar", it.avatar ?: JSONObject.NULL))
        }
        put("accounts", arr)
        savePrefs()
        _accounts.value = list
    }

    fun saveAccount(token: String, profile: Profile) {
        Redactor.register(token)
        setSecret("token", token)
        setSecret("token_${profile.id}", token)
        setQosToken(profile.id, null)
        put("profile_id", profile.id)
        put("profile_name", profile.username)
        put("profile_avatar", profile.avatar ?: JSONObject.NULL)
        // A fresh sign-in is a new session: lift any gateway pause left by an older, refused token.
        prefs.remove("gateway_blocked_${profile.id}")
        savePrefs()
        _profile.value = profile
        saveAccountsList(_accounts.value.filter { it.id != profile.id } + profile)
    }

    /** Merges fresh Discord profile fields (name/avatar) into a saved account without touching its token. */
    fun refreshAccount(id: String, username: String, avatar: String?) {
        var changed = false
        val list = _accounts.value.map {
            if (it.id == id && (it.username != username || it.avatar != avatar)) {
                changed = true
                it.copy(username = username, avatar = avatar)
            } else it
        }
        if (changed) saveAccountsList(list)
        val p = _profile.value
        if (p?.id == id && (p.username != username || p.avatar != avatar)) {
            _profile.value = p.copy(username = username, avatar = avatar)
            put("profile_name", username)
            put("profile_avatar", avatar ?: JSONObject.NULL)
            savePrefs()
        }
    }

    /** Switches the active account to a previously signed-in one. False if its token is gone. */
    fun switchAccount(profile: Profile): Boolean {
        val t = secret("token_${profile.id}")?.takeIf { it.isNotEmpty() } ?: return false
        Redactor.register(t)
        setSecret("token", t)
        put("profile_id", profile.id)
        put("profile_name", profile.username)
        put("profile_avatar", profile.avatar ?: JSONObject.NULL)
        savePrefs()
        _profile.value = profile
        return true
    }

    /** Forgets an account. If it was the active one, this signs out. */
    fun removeAccount(profile: Profile) {
        secrets.remove("token_${profile.id}")
        secrets.remove("qos_token_${profile.id}")
        saveSecrets()
        prefs.remove("last_run_at_${profile.id}")
        savePrefs()
        val wasActive = _profile.value?.id == profile.id
        saveAccountsList(_accounts.value.filter { it.id != profile.id })
        if (wasActive) clearToken()
    }

    /** The token was refused by Discord (changed password, logged out everywhere...): ask for a new sign-in. */
    fun clearToken() {
        setQosToken(_profile.value?.id, null)
        setSecret("token", null)
        setSecret("qos_token", null)
        prefs.remove("profile_id")
        prefs.remove("profile_name")
        savePrefs()
        _profile.value = null
    }

    /** Drops one account's token after Discord rejects it. If it's the active profile, signs out fully. */
    fun clearTokenFor(profile: Profile) {
        if (_profile.value?.id == profile.id) {
            clearToken()
            return
        }
        secrets.remove("token_${profile.id}")
        secrets.remove("qos_token_${profile.id}")
        saveSecrets()
        saveAccountsList(_accounts.value.filter { it.id != profile.id })
    }

    // ── Disclaimer ──────────────────────────────────────────────────────────
    fun acceptDisclaimer() {
        put("disclaimer", true)
        _disclaimerAccepted.value = true
    }

    // ── Webhook (secret: never shown again, never logged) ───────────────────
    fun webhook(): String? = secret("webhook")

    fun setWebhook(url: String) {
        setSecret("webhook", url)
        _hasWebhook.value = true
    }

    fun removeWebhook() {
        setSecret("webhook", null)
        _hasWebhook.value = false
    }

    // ── History & log ───────────────────────────────────────────────────────
    fun addRecord(r: QuestRecord) {
        val next = (listOf(r) + _history.value).take(60)
        _history.value = next
        put("history", QuestRecord.listToJson(next))
    }

    fun clearHistory() {
        _history.value = emptyList()
        prefs.remove("history")
        savePrefs()
    }

    fun saveLog(lines: List<String>) {
        runCatching { logFile.writeText(lines.takeLast(RunBus.MAX_LINES).joinToString("\n")) }
        prefs.remove("log")
        savePrefs()
    }

    // ── Client config & device profile (see ClientConfig, DeviceProfile) ────
    val clientConfig: String? get() = prefs.optString("client_config").takeIf { it.isNotEmpty() }
    val clientConfigCheckedAt: Long get() = prefs.optLong("client_config_checked", 0L)

    fun saveClientConfig(text: String) = put("client_config", text)

    fun setClientConfigCheckedAt(t: Long) = put("client_config_checked", t)

    /**
     * After Discord refuses gateway auth (4004) repeatedly for an account, stop trying gateway
     * sign-in for it — each refused identify can get the token killed. Quests still run over REST.
     */
    fun gatewayBlockedUntil(profileId: String?): Long =
        profileId?.let { prefs.optLong("gateway_blocked_$it", 0L) } ?: 0L

    fun setGatewayBlockedUntil(profileId: String?, until: Long) {
        if (profileId != null) put("gateway_blocked_$profileId", until)
    }

    val deviceProfile: String? get() = prefs.optString("device_profile").takeIf { it.isNotEmpty() }

    fun saveDeviceProfile(v: String) = put("device_profile", v)

    // ── Region (Discord's /auth/location-metadata) ──────────────────────────
    val ipCountry: String? get() = prefs.optString("ip_country").takeIf { it.isNotEmpty() }
    val ipCountryAt: Long get() = prefs.optLong("ip_country_at", 0L)

    fun setIpCountry(code: String, at: Long) {
        put("ip_country", code)
        put("ip_country_at", at)
    }

    // ── Updates ─────────────────────────────────────────────────────────────
    val lastUpdateCheck: Long get() = prefs.optLong("update_checked", 0L)
    fun setLastUpdateCheck(t: Long) = put("update_checked", t)

    /** The newer release found by the last check, if any. */
    val updateInfo: UpdateInfo?
        get() {
            val v = prefs.optString("update_ver").takeIf { it.isNotEmpty() } ?: return null
            val u = prefs.optString("update_url").takeIf { it.isNotEmpty() } ?: return null
            return UpdateInfo(v, u, prefs.optLong("update_size", 0L))
        }

    fun setUpdateInfo(i: UpdateInfo?) {
        if (i == null) {
            prefs.remove("update_ver")
            prefs.remove("update_url")
            prefs.remove("update_size")
            savePrefs()
        } else {
            put("update_ver", i.version)
            put("update_url", i.url)
            put("update_size", i.size)
        }
    }

    /** When the last quest run finished (epoch ms); the automatic schedule counts from here. Per account. */
    fun lastRunAt(profileId: String?): Long =
        profileId?.let { prefs.optLong("last_run_at_$it", -1L) }?.takeIf { it >= 0 }
            ?: prefs.optLong("last_run_at", 0L)

    fun setLastRunAt(profileId: String?, v: Long) {
        if (profileId != null) put("last_run_at_$profileId", v) else put("last_run_at", v)
    }

    companion object {
        fun defaultDir(): File {
            val base = System.getenv("APPDATA")?.let { File(it) }
                ?: System.getProperty("user.home")?.let { File(it, ".questmate") }
                ?: File(System.getProperty("java.io.tmpdir"), "questmate")
            return File(base, "QuestMate")
        }
    }
}
