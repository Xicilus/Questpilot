package com.xicilus.questmate.core

import com.xicilus.questmate.AppInfo
import com.xicilus.questmate.data.Store
import java.awt.Desktop
import java.io.IOException
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

data class UpdateInfo(val version: String, val url: String, val size: Long)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Error(val message: String) : UpdateState
}

/** Checks the project's latest GitHub release. Desktop builds are downloaded through the browser. */
object Updater {
    private const val CHECK_EVERY_MS = 6L * 60 * 60 * 1000
    private val API_URL =
        "https://api.github.com/repos/" + AppInfo.REPO_URL.removePrefix("https://github.com/") + "/releases/latest"

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    fun currentVersion(): String = AppInfo.VERSION

    /** Shows a previously found update right away (and forgets it once it is no longer newer). */
    fun restore(store: Store) {
        val info = store.updateInfo ?: return
        if (isNewer(info.version, currentVersion())) {
            if (_state.value == UpdateState.Idle) _state.value = UpdateState.Available(info)
        } else {
            store.setUpdateInfo(null)
        }
    }

    suspend fun check(store: Store, manual: Boolean) {
        when (_state.value) {
            is UpdateState.Checking -> return
            else -> {}
        }
        if (!manual && System.currentTimeMillis() - store.lastUpdateCheck < CHECK_EVERY_MS) return

        val before = _state.value
        _state.value = UpdateState.Checking
        val (info, error) = fetchLatest()
        if (error != null) {
            _state.value = if (manual) UpdateState.Error(error) else before
            return
        }
        store.setLastUpdateCheck(System.currentTimeMillis())
        if (info != null && isNewer(info.version, currentVersion())) {
            // Notify once per newly seen version — repeat checks of the same release stay quiet.
            val newlyFound = store.updateInfo?.version != info.version
            store.setUpdateInfo(info)
            _state.value = UpdateState.Available(info)
            if (newlyFound) {
                Notifier.alert("Update available", "QuestPilot v${info.version} is out — open the app and click Update Now.")
            }
        } else {
            store.setUpdateInfo(null)
            _state.value = UpdateState.UpToDate
        }
    }

    /** Opens the release's download in the default browser. */
    fun download(info: UpdateInfo) {
        runCatching {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(URI(info.url))
            } else {
                java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(
                    java.awt.datatransfer.StringSelection(info.url), null
                )
            }
        }
    }

    /** Latest release as (info, error). No release yet counts as "nothing newer", not an error. */
    private suspend fun fetchLatest(): Pair<UpdateInfo?, String?> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "QuestMate-Desktop")
                .build()
            Http.client.newCall(req).execute().use { resp ->
                if (resp.code == 404) return@use null to null
                if (!resp.isSuccessful) return@use null to "Update check failed (HTTP ${resp.code})"
                val json = JSONObject(resp.body?.string().orEmpty())
                val version = json.optString("tag_name").removePrefix("v").trim()
                val assets = json.optJSONArray("assets")
                var url: String? = null
                var size = 0L
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        val name = a.optString("name")
                        // A desktop build: a packaged archive/installer for this platform.
                        if (name.contains("desktop", ignoreCase = true) ||
                            name.endsWith(".zip", ignoreCase = true) ||
                            name.endsWith(".msi", ignoreCase = true) ||
                            name.endsWith(".dmg", ignoreCase = true) ||
                            name.endsWith(".AppImage", ignoreCase = true)
                        ) {
                            url = a.optString("browser_download_url")
                            size = a.optLong("size")
                            break
                        }
                    }
                }
                if (version.isEmpty()) return@use null to null
                // No desktop asset yet: point at the release page so the user can see what's published.
                val page = json.optString("html_url").takeIf { it.isNotEmpty() }
                if (url == null) {
                    url = page ?: return@use null to null
                }
                if (!isTrustedHost(url)) return@use null to "Unexpected download address"
                UpdateInfo(version, url, size) to null
            }
        } catch (e: IOException) {
            null to (e.message ?: "Network error")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null to "Couldn't read the update info"
        }
    }

    private fun isTrustedHost(url: String): Boolean {
        val host = runCatching { java.net.URI(url) }.getOrNull()
            ?.takeIf { it.scheme == "https" }?.host ?: return false
        return host == "github.com" || host.endsWith(".github.com") || host.endsWith(".githubusercontent.com")
    }

    /** True if [a] is a higher version than [b] (numeric, dot separated; a leading "v" is ignored). */
    fun isNewer(a: String, b: String): Boolean {
        // Anything after the first '-' or '+' (pre-release / build suffix) is not part of the version.
        fun parts(v: String) = v.trim().removePrefix("v").substringBefore('-').substringBefore('+')
            .split('.').map { it.toIntOrNull() ?: 0 }
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }
}
