package com.xicilus.questmate.core

import java.util.Base64
import java.util.TimeZone
import java.util.UUID
import org.json.JSONObject

/**
 * Discord client values and request headers.
 * Device values (OS, build, architecture) come from [DeviceProfile], the locale from [DiscordLocale].
 */
object DiscordConfig {
    const val API_BASE = "https://discord.com/api/v9"
    const val GATEWAY = "wss://gateway.discord.gg"

    /** Gateway transport: ETF + zstd-stream like the desktop client. false = plain JSON text. */
    const val GATEWAY_ETF = true

    // Client values come from ClientConfig (bundled file, or a newer downloaded one).
    private val client: ClientConfig.DiscordClient get() = ClientConfig.current.discord
    private val clientVersion: String get() = client.clientVersion
    private val buildNumber: Int get() = client.buildNumber
    private val nativeBuild: Int get() = client.nativeBuild
    private val electronVersion: String get() = client.electronVersion
    val chromeVersion: String get() = client.chromeVersion
    private val static: ClientConfig.Static get() = ClientConfig.current.static

    /** Gateway identify capabilities bitfield. */
    val capabilities: Int get() = client.capabilities

    /** Client heartbeat version sent in the op 40 QoS heartbeat. */
    val qosVersion: Int get() = client.qosVersion

    /** Which Discord client a session was minted with — calls must match it or Discord drops the session. */
    enum class Identity { DESKTOP, WEB }

    val agent: String
        get() = "Mozilla/5.0 (${static.uaPlatform}) AppleWebKit/${static.webkit} (KHTML, like Gecko) " +
            "discord/$clientVersion Chrome/$chromeVersion Electron/$electronVersion Safari/${static.safari}"

    /** Plain Chrome UA — what discord.com's web client sends. */
    val webAgent: String
        get() = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/${static.webkit} (KHTML, like Gecko) " +
            "Chrome/$chromeVersion Safari/${static.safari}"

    fun agent(identity: Identity): String = if (identity == Identity.DESKTOP) agent else webAgent

    // One launch per app process, like one Discord window.
    private val launchId = UUID.randomUUID().toString()
    private val launchSignature = UUID.randomUUID().toString()
    private val heartbeatSessionId = UUID.randomUUID().toString()

    /** Adds the device-only fields of the picked [DeviceProfile] (OS, build, architecture). */
    private fun JSONObject.device(p: DeviceProfile): JSONObject = this
        .put("os", DeviceProfile.OS_NAME)
        .put("os_version", p.osVersion)
        .put("os_sdk_version", p.osSdkVersion)
        .put("os_arch", DeviceProfile.ARCH)
        .put("app_arch", DeviceProfile.ARCH)

    fun props(): JSONObject = JSONObject()
        .device(DeviceProfile.current)
        .put("browser", "Discord Client")
        .put("release_channel", static.releaseChannel)
        .put("client_version", clientVersion)
        .put("system_locale", DiscordLocale.current)
        .put("has_client_mods", false)
        .put("client_launch_id", launchId)
        .put("browser_user_agent", agent)
        .put("browser_version", chromeVersion)
        .put("client_build_number", buildNumber)
        .put("native_build_number", nativeBuild)
        .put("client_event_source", JSONObject.NULL)
        .put("launch_signature", launchSignature)
        .put("client_heartbeat_session_id", heartbeatSessionId)
        .put("client_app_state", "focused")

    /** discord.com's own web-app build number for X-Super-Properties (separate from the desktop client's). */
    const val WEB_BUILD_NUMBER = 698700

    private val chromeMajor: String get() = chromeVersion.substringBefore('.')

    /** X-Super-Properties for the discord.com web client. */
    fun webProps(): JSONObject = JSONObject()
        .put("os", "Windows")
        .put("browser", "Chrome")
        .put("device", "")
        .put("system_locale", DiscordLocale.current)
        .put("has_client_mods", false)
        .put("client_launch_id", launchId)
        .put("browser_user_agent", webAgent)
        .put("browser_version", "$chromeMajor.0.0.0")
        .put("os_version", "10")
        .put("referrer", "")
        .put("referring_domain", "")
        .put("referrer_current", "")
        .put("referring_domain_current", "")
        .put("release_channel", static.releaseChannel)
        .put("client_build_number", WEB_BUILD_NUMBER)
        .put("client_event_source", JSONObject.NULL)
        .put("launch_signature", launchSignature)
        .put("client_heartbeat_session_id", heartbeatSessionId)
        .put("client_app_state", "focused")

    fun props(identity: Identity): JSONObject = if (identity == Identity.DESKTOP) props() else webProps()

    /** Properties for the gateway identify only (the REST headers keep using [props]). */
    fun gatewayProps(installationId: String?, identity: Identity = Identity.DESKTOP): JSONObject =
        if (identity == Identity.DESKTOP) {
            gatewayProps(installationId)
        } else {
            webProps().apply { if (installationId != null) put("installation_id", installationId) }
        }

    /** Properties for the gateway identify only (the REST headers keep using [props]). */
    fun gatewayProps(installationId: String?): JSONObject = JSONObject()
        .device(DeviceProfile.current)
        .put("browser", "Discord Client")
        .put("release_channel", static.releaseChannel)
        .put("client_version", clientVersion)
        .put("os_version_is_release", true)
        .put("os_build_revision", DeviceProfile.current.osBuildRevision)
        .put("system_locale", DiscordLocale.current)
        .put("has_client_mods", false)
        .put("client_launch_id", launchId)
        .put("browser_user_agent", agent)
        .put("browser_version", electronVersion)
        .put("client_build_number", buildNumber)
        .put("native_build_number", nativeBuild)
        .put("client_event_source", JSONObject.NULL)
        .put("launch_signature", launchSignature)
        .put("client_app_state", "focused")
        .put("is_fast_connect", false)
        .put("gateway_connect_reasons", "AppSkeleton")
        .apply { if (installationId != null) put("installation_id", installationId) }

    const val ORIGIN = "https://discord.com"
    const val REFERER_HOME = "$ORIGIN/channels/@me"
    const val REFERER_QUESTS = "$ORIGIN/quest-home"

    /**
     * Chromium's GREASE brand for a major version (152 -> "Not?A_Brand" / "24"). Same formula Chromium uses:
     * the filler characters and the version are picked from fixed lists by the major version number.
     */
    fun greaseBrand(major: Int): Pair<String, String> {
        val chars = listOf(" ", "(", ":", "-", ".", "/", ")", ";", "=", "?", "_")
        val versions = listOf("8", "99", "24")
        val name = "Not${chars[major % chars.size]}A${chars[(major + 1) % chars.size]}Brand"
        return name to versions[major % versions.size]
    }

    /** The Sec-CH-UA value for the configured Chrome version. */
    val secChUa: String
        get() {
            val major = chromeVersion.substringBefore('.').toIntOrNull() ?: 0
            val (brand, ver) = greaseBrand(major)
            return "\"$brand\";v=\"$ver\", \"Chromium\";v=\"$major\""
        }

    /** Chrome's client hints include the "Google Chrome" brand; the Electron client doesn't send it. */
    val webSecChUa: String
        get() {
            val major = chromeVersion.substringBefore('.').toIntOrNull() ?: 0
            val (brand, ver) = greaseBrand(major)
            return "\"$brand\";v=\"$ver\", \"Chromium\";v=\"$major\", \"Google Chrome\";v=\"$major\""
        }

    fun secChUa(identity: Identity): String = if (identity == Identity.DESKTOP) secChUa else webSecChUa

    /** Chromium reports the older IANA names for a few zones (Asia/Calcutta, not Asia/Kolkata); Android uses the new ones. */
    private val TZ_ALIASES = mapOf(
        "Asia/Kolkata" to "Asia/Calcutta",
        "Asia/Kathmandu" to "Asia/Katmandu",
        "Asia/Ho_Chi_Minh" to "Asia/Saigon",
        "Asia/Yangon" to "Asia/Rangoon",
        "Europe/Kyiv" to "Europe/Kiev"
    )

    val timezone: String
        get() = TimeZone.getDefault().id.let { TZ_ALIASES[it] ?: it }

    /**
     * Headers of a same-origin fetch() from the desktop client. Accept-Encoding is added in [Http.api].
     * Origin is only sent on non-GET requests and Content-Type only with a body, like Chromium does.
     */
    fun publicHeaders(
        method: String = "GET",
        referer: String = REFERER_HOME,
        identity: Identity = Identity.DESKTOP
    ): Map<String, String> {
        val m = linkedMapOf(
            "Accept" to "*/*",
            "Accept-Language" to DiscordLocale.acceptLanguage,
            "Priority" to static.priority,
            "Referer" to referer,
            "sec-ch-ua" to secChUa(identity),
            "sec-ch-ua-mobile" to "?0",
            "sec-ch-ua-platform" to "\"${DeviceProfile.CH_PLATFORM}\"",
            "Sec-Fetch-Dest" to "empty",
            "Sec-Fetch-Mode" to "cors",
            "Sec-Fetch-Site" to "same-origin",
            "User-Agent" to agent(identity),
            "X-Debug-Options" to static.debugOptions,
            "X-Discord-Locale" to DiscordLocale.current,
            "X-Discord-Timezone" to timezone,
            "X-Super-Properties" to Base64.getEncoder().encodeToString(props(identity).toString().toByteArray(Charsets.UTF_8))
        )
        if (!method.equals("GET", ignoreCase = true)) m["Origin"] = ORIGIN
        return m
    }

    fun headers(
        token: String,
        method: String,
        referer: String,
        installationId: String?,
        identity: Identity = Identity.DESKTOP
    ): Map<String, String> =
        linkedMapOf("Authorization" to token) + publicHeaders(method, referer, identity) +
            (if (installationId != null) mapOf("X-Installation-Id" to installationId) else emptyMap())
}
