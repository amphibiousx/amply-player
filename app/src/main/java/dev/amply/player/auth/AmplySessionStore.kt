package dev.amply.player.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypted persistence for SoundCloud OAuth token, optional refresh token, web cookies,
 * numeric user ID, and session-expiry status.
 *
 * Mirrors the TokenStore reliability pattern:
 * - Reactive [isLoggedIn] and [sessionExpired] StateFlows.
 * - Never wipes the local library when a session expires.
 * - [expireIfCurrent] guarantees a stale parallel 401 cannot log out a newly refreshed token.
 * - [replaceCookie] updates a single cookie (e.g. `datadome=...`) without clobbering `oauth_token`.
 */
class AmplySessionStore(context: Context) {

    data class StoredSession(
        val oauthToken: String,
        val rawCookies: String,
        val userId: Long,
        val refreshToken: String = ""
    )

    private val lock = Any()
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _isLoggedIn = MutableStateFlow(loadInternal() != null)
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private val _sessionExpired = MutableStateFlow(prefs.getBoolean(KEY_EXPIRED, false))
    val sessionExpired: StateFlow<Boolean> = _sessionExpired.asStateFlow()

    private val _sessionVersion = MutableStateFlow(0)
    val sessionVersion: StateFlow<Int> = _sessionVersion.asStateFlow()

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return@runCatching existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        generator.generateKey()
    }.onFailure { err ->
        Log.e(TAG, "Keystore key error", err)
    }.getOrNull()

    private fun encrypt(plain: String): String? {
        if (plain.isEmpty()) return ""
        val key = getOrCreateKey() ?: return null
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            "$ivB64:$dataB64"
        }.onFailure { err ->
            Log.e(TAG, "Encrypt error", err)
        }.getOrNull()
    }

    private fun decrypt(encoded: String?): String? {
        if (encoded.isNullOrEmpty()) return ""
        val parts = encoded.split(":")
        if (parts.size != 2) return null
        val key = getOrCreateKey() ?: return null
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        }.onFailure { err ->
            Log.w(TAG, "Decrypt failed (key rotated or corrupted)", err)
        }.getOrNull()
    }

    private fun loadInternal(): StoredSession? {
        val rawToken = prefs.getString(KEY_TOKEN, null) ?: return null
        val token = decrypt(rawToken)?.trim().orEmpty()
        if (token.isEmpty() || token == "deleted") return null
        val cookies = decrypt(prefs.getString(KEY_COOKIES, null)).orEmpty()
        val uid = prefs.getLong(KEY_USER_ID, 0L)
        val storedRefresh = decrypt(prefs.getString(KEY_REFRESH_TOKEN, null))?.trim().orEmpty()
        val refresh = storedRefresh.ifBlank { extractCookieValue(cookies, "oauth_refresh_token") }
        return StoredSession(
            oauthToken = token,
            rawCookies = cookies,
            userId = uid,
            refreshToken = refresh
        )
    }

    fun load(): StoredSession? = synchronized(lock) { loadInternal() }

    val accessToken: String?
        get() = synchronized(lock) { loadInternal()?.oauthToken }

    val refreshToken: String?
        get() = synchronized(lock) { loadInternal()?.refreshToken?.takeIf { it.isNotBlank() } }

    val webCookies: String?
        get() = synchronized(lock) { loadInternal()?.rawCookies?.takeIf { it.isNotBlank() } }

    fun save(
        oauthToken: String,
        rawCookies: String?,
        userId: Long,
        refreshToken: String? = null
    ) = synchronized(lock) {
        val cleanToken = oauthToken.trim()
        if (cleanToken.isEmpty() || cleanToken == "deleted") return@synchronized
        val encToken = encrypt(cleanToken) ?: return@synchronized
        val mergedCookies = mergeTokenIntoCookies(rawCookies.orEmpty(), cleanToken, refreshToken)
        val encCookies = encrypt(mergedCookies) ?: ""
        val editor = prefs.edit()
            .putString(KEY_TOKEN, encToken)
            .putString(KEY_COOKIES, encCookies)
            .putLong(KEY_USER_ID, userId.coerceAtLeast(0L))
            .remove(KEY_EXPIRED)
        if (refreshToken != null) {
            val encRefresh = encrypt(refreshToken.trim()).orEmpty()
            editor.putString(KEY_REFRESH_TOKEN, encRefresh)
        }
        editor.apply()
        _sessionExpired.value = false
        _isLoggedIn.value = true
        _sessionVersion.value = _sessionVersion.value + 1
    }

    fun saveCookies(cookies: String) = synchronized(lock) {
        val encCookies = encrypt(cookies) ?: return@synchronized
        prefs.edit().putString(KEY_COOKIES, encCookies).apply()
    }

    fun replaceCookie(pair: String) = synchronized(lock) {
        val trimmed = pair.substringBefore(";").trim()
        val name = trimmed.substringBefore("=").trim()
        if (name.isEmpty() || !trimmed.contains("=")) return@synchronized
        val currentCookies = decrypt(prefs.getString(KEY_COOKIES, null)).orEmpty()
        val kept = currentCookies.split(";")
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.substringBefore("=").trim() != name }
        val updated = (kept + trimmed).joinToString("; ")
        val encCookies = encrypt(updated) ?: return@synchronized
        prefs.edit().putString(KEY_COOKIES, encCookies).apply()
    }

    fun saveRefreshedSession(
        rejectedToken: String,
        newAccessToken: String,
        newRefreshToken: String?,
        userId: Long,
        setCookies: List<String> = emptyList(),
        fallbackCookies: String? = null
    ): String? = synchronized(lock) {
        val current = loadInternal()
        if (current != null && rejectedToken.isNotBlank() && current.oauthToken != rejectedToken) {
            // Another parallel request already refreshed the session; keep the newer token.
            return@synchronized current.oauthToken
        }
        val cleanAccess = newAccessToken.trim()
        if (cleanAccess.isEmpty() || cleanAccess == "deleted") return@synchronized null

        var cookies = fallbackCookies?.takeIf { it.isNotBlank() } ?: current?.rawCookies.orEmpty()
        setCookies.forEach { rawSetCookie ->
            val pair = rawSetCookie.substringBefore(";").trim()
            val name = pair.substringBefore("=").trim()
            if (name.isNotEmpty() && pair.contains("=")) {
                val kept = cookies.split(";")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && it.substringBefore("=").trim() != name }
                cookies = (kept + pair).joinToString("; ")
            }
        }
        val effectiveRefresh = newRefreshToken?.takeIf { it.isNotBlank() } ?: current?.refreshToken.orEmpty()
        val finalUid = userId.takeIf { it > 0L } ?: (current?.userId ?: 0L)
        save(
            oauthToken = cleanAccess,
            rawCookies = cookies,
            userId = finalUid,
            refreshToken = effectiveRefresh
        )
        cleanAccess
    }

    fun acknowledgeSessionExpiry() = synchronized(lock) {
        prefs.edit().remove(KEY_EXPIRED).apply()
        _sessionExpired.value = false
    }

    /**
     * Marks the session expired ONLY if the rejected token still matches the currently stored token.
     * Prevents stale in-flight 401s from wiping a fresh session acquired concurrently.
     * Never touches local library data.
     */
    fun expireIfCurrent(rejectedToken: String): Boolean = synchronized(lock) {
        val current = loadInternal()
        if (current != null && rejectedToken.isNotBlank() && current.oauthToken != rejectedToken) {
            return@synchronized false
        }
        prefs.edit().clear().putBoolean(KEY_EXPIRED, true).apply()
        _isLoggedIn.value = false
        _sessionExpired.value = true
        true
    }

    fun clear() = synchronized(lock) {
        prefs.edit().clear().apply()
        _sessionExpired.value = false
        _isLoggedIn.value = false
    }

    private fun mergeTokenIntoCookies(rawCookies: String, accessToken: String, refreshToken: String?): String {
        if (rawCookies.isBlank()) return ""
        val parts = rawCookies.split(";").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        fun replaceIfPresent(key: String, value: String) {
            val idx = parts.indexOfFirst { it.substringBefore("=").trim() == key }
            if (idx >= 0) parts[idx] = "$key=$value"
        }
        replaceIfPresent("oauth_token", accessToken)
        if (!refreshToken.isNullOrBlank()) {
            replaceIfPresent("oauth_refresh_token", refreshToken.trim())
        }
        return parts.joinToString("; ")
    }

    private fun extractCookieValue(rawCookies: String, key: String): String {
        if (rawCookies.isBlank()) return ""
        return rawCookies.split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("$key=") }
            ?.substringAfter("=")
            ?.trim()
            ?.takeIf { it.isNotBlank() && it != "deleted" }
            .orEmpty()
    }

    private companion object {
        const val TAG = "AmplySessionStore"
        const val PREFS_NAME = "amply_secure_session"
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "amply_sc_session_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_TOKEN = "enc_oauth_token"
        const val KEY_COOKIES = "enc_raw_cookies"
        const val KEY_REFRESH_TOKEN = "enc_refresh_token"
        const val KEY_USER_ID = "user_id"
        const val KEY_EXPIRED = "session_expired"
    }
}
