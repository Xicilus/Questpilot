package com.xicilus.questmate.core

import java.io.File
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

/**
 * Reads the session token straight out of the installed Discord desktop app's local storage.
 *
 * Discord (Electron/Chromium) keeps the web session token in `Local Storage/leveldb`, encrypted with
 * AES-256-GCM. The key is Chromium's os_crypt key: DPAPI-protected in `Local State`, unprotectable by
 * the same Windows user — which is us, so no Discord process needs to run and no debug port is needed.
 * The token we recover belongs to the real desktop client, so every quest type accepts it.
 */
object DiscordBridge {

    private val TOKEN_BLOB = Regex("dQw4w9WgXcQ:([A-Za-z0-9+/=]+)")
    private val TOKEN_SHAPE = Regex("[A-Za-z0-9_-]{15,}\\.[A-Za-z0-9_-]{4,}\\.[A-Za-z0-9_-]{15,}")

    /** All plausible session tokens found in Discord's leveldb, newest storage files first. */
    fun tokens(onStatus: (String) -> Unit = {}): List<String> {
        val roaming = System.getenv("APPDATA") ?: return emptyList()
        // Stable, PTB and Canary each keep their own storage under %APPDATA%.
        val dirs = listOf("discord", "discordptb", "discordcanary")
            .map { File(roaming, it) }
            .filter { File(it, "Local State").isFile && File(it, "Local Storage/leveldb").isDirectory }
        if (dirs.isEmpty()) {
            onStatus("Discord desktop storage not found — is Discord installed and signed in?")
            return emptyList()
        }
        val keyByDir = dirs.mapNotNull { d -> masterKey(File(d, "Local State"))?.let { d to it } }
        if (keyByDir.isEmpty()) {
            onStatus("Couldn't unlock Discord's local storage (DPAPI failed)")
            return emptyList()
        }
        val out = LinkedHashSet<String>()
        for ((dir, key) in keyByDir) {
            val leveldb = File(dir, "Local Storage/leveldb")
            val files = leveldb.listFiles()
                ?.filter { it.isFile && (it.name.endsWith(".log") || it.name.endsWith(".ldb")) }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
            for (f in files) {
                val text = runCatching { f.readBytes().toString(Charsets.ISO_8859_1) }.getOrNull() ?: continue
                for (m in TOKEN_BLOB.findAll(text)) {
                    decryptToken(m.groupValues[1], key)?.let { out.add(it) }
                }
            }
        }
        if (out.isEmpty()) onStatus("No saved Discord session found — sign in to the Discord app first")
        return out.toList()
    }

    /** os_crypt.encrypted_key from Local State, DPAPI-unprotected into the raw AES key. */
    private fun masterKey(localState: File): ByteArray? {
        val enc = runCatching {
            JSONObject(localState.readText()).getJSONObject("os_crypt").getString("encrypted_key")
        }.getOrNull() ?: return null
        val blob = runCatching { Base64.getDecoder().decode(enc) }.getOrNull() ?: return null
        if (blob.size <= 5 || String(blob, 0, 5, Charsets.ISO_8859_1) != "DPAPI") return null
        return dpapiUnprotect(blob.copyOfRange(5, blob.size))
    }

    /** CryptUnprotectData via PowerShell — always present on Windows, same user context = allowed. */
    private fun dpapiUnprotect(data: ByteArray): ByteArray? {
        val b64 = Base64.getEncoder().encodeToString(data)
        val script = "Add-Type -AssemblyName System.Security; " +
            "[Convert]::ToBase64String([Security.Cryptography.ProtectedData]::Unprotect(" +
            "[Convert]::FromBase64String('$b64'),\$null,'CurrentUser'))"
        return runCatching {
            val p = ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command", script)
                .redirectErrorStream(true).start()
            val out = p.inputStream.readBytes().toString(Charsets.UTF_8).trim()
            p.waitFor()
            if (p.exitValue() == 0 && out.isNotEmpty()) Base64.getDecoder().decode(out) else null
        }.getOrNull()
    }

    /** AES-256-GCM decrypt of one dQw4w9WgXcQ blob; returns the token-shaped plaintext or null. */
    private fun decryptToken(b64: String, key: ByteArray): String? = runCatching {
        val raw = Base64.getDecoder().decode(b64)
        if (raw.size < 32) return null
        // Layout: 3-byte version tag ("v10"), 12-byte nonce, ciphertext+tag.
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(128, raw.copyOfRange(3, 15))
        )
        val plain = cipher.doFinal(raw.copyOfRange(15, raw.size))
        val text = String(plain, Charsets.UTF_8)
        TOKEN_SHAPE.find(text)?.value
    }.getOrNull()
}
