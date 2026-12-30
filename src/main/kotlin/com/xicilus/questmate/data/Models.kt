package com.xicilus.questmate.data

import org.json.JSONArray
import org.json.JSONObject

enum class ThemeMode { SYSTEM, DARK, LIGHT }

data class Settings(
    val theme: ThemeMode = ThemeMode.DARK,
    /** Run on its own, every [intervalHours] hours (one of [RunInterval.OPTIONS]). */
    val autoRun: Boolean = true,
    val intervalHours: Int = RunInterval.RECOMMENDED,
    /** Only do quests that pay Orbs. */
    val orbsOnly: Boolean = true,
    val notify: Boolean = true,
    val checkUpdates: Boolean = true,
    /** Record requests, connection steps and progress in the log. Tokens are never logged either way. */
    val verboseLog: Boolean = true,
    /** Optional path to a custom background image shown behind the dashboard. */
    val backgroundImage: String? = null,
    /** Three hex colours like "6470F3,A558E8,EB459E", or null for no gradient. */
    val gradient: String? = null,
    /** Accent colour as hex, or null for the default purple. */
    val accent: String? = null,
    /** Closing or minimizing hides the window in the system tray. */
    val runInBackground: Boolean = false,
    /** Frosted cards and sidebar over a custom background image. */
    val frosted: Boolean = false,
    /** Panels bend and blur the background behind them. */
    val liquidGlass: Boolean = false,
    /** The lit rim around liquid glass panels. */
    val glassOutline: Boolean = true,
    /** Liquid glass as plain blur, with no colour tint. */
    val glassBlurOnly: Boolean = false,
    /** Load wallpapers bigger than the screen at screen size. */
    val optimizeWallpaper: Boolean = true,
    /** Tint strength in percent for clear ("Remove tint") glass. */
    val glassTint: Int = 16,
    /** Takes the blur off too, when the tint is removed. */
    val glassNoBlur: Boolean = false,
    /** The most lines a video wallpaper is shown at: 480, 720, 1080 or 2160. */
    val videoHeight: Int = 2160
)

/** The Discord account that is signed in. The token itself never leaves the encrypted store. */
data class Profile(val id: String, val username: String, val avatar: String? = null) {
    /**
     * The account's Discord avatar image: the custom avatar when Discord reports one, else the
     * deterministic default embed avatar for this user id.
     */
    fun avatarUrl(): String {
        val hash = avatar?.takeIf { it.isNotBlank() }
        return if (hash != null) {
            "https://cdn.discordapp.com/avatars/$id/$hash.png?size=128"
        } else {
            val idx = (id.toLongOrNull()?.shr(22) ?: 0L) % 6
            "https://cdn.discordapp.com/embed/avatars/${idx}.png"
        }
    }
}

/**
 * The name to show for a Discord user object: the first usable name field, else the id.
 * JSON nulls are skipped explicitly, because optString turns them into the text "null".
 */
fun JSONObject.userDisplayName(): String =
    listOf("global_name", "display_name", "nick", "username", "name", "id")
        .firstNotNullOfOrNull { key -> if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() } }
        .orEmpty()

/** One finished quest, for the Activity tab. */
data class QuestRecord(val at: Long, val user: String, val name: String, val reward: String?) {
    fun toJson(): JSONObject = JSONObject()
        .put("at", at)
        .put("user", user)
        .put("name", name)
        .put("reward", reward ?: JSONObject.NULL)

    companion object {
        fun fromJson(o: JSONObject) = QuestRecord(
            at = o.optLong("at"),
            user = o.optString("user"),
            name = o.optString("name"),
            reward = o.optString("reward").takeIf { it.isNotEmpty() && it != "null" }
        )

        fun listToJson(list: List<QuestRecord>): String = JSONArray().also { a -> list.forEach { a.put(it.toJson()) } }.toString()

        fun listFromJson(s: String?): List<QuestRecord> {
            if (s.isNullOrEmpty()) return emptyList()
            return runCatching {
                val a = JSONArray(s)
                (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
            }.getOrDefault(emptyList())
        }
    }
}

/** How often the automatic run happens. The Settings slider snaps to these. */
object RunInterval {
    val OPTIONS = listOf(12, 24, 48, 72, 96, 120, 144, 168)
    const val RECOMMENDED = 72

    fun label(hours: Int): String = if (hours <= 24) "$hours hours" else "${hours / 24} days"

    fun short(hours: Int): String = if (hours < 24) "${hours}h" else "${hours / 24}d"
}
