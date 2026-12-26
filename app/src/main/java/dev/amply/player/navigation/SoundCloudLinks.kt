package dev.amply.player.navigation

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

object SoundCloudLinks {

    val hosts = setOf(
        "soundcloud.com",
        "m.soundcloud.com",
        "www.soundcloud.com",
        "on.soundcloud.com"
    )

    private val ignoredPaths = setOf(
        "",
        "signin",
        "login",
        "logout",
        "you",
        "settings",
        "upload",
        "search"
    )

    fun extractUrlFromIntent(intent: Intent?): String? {
        if (intent == null) return null
        if (intent.action == Intent.ACTION_SEND) {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return null
            val url = Regex("""https?://\S+""").find(shared)?.value
                ?.trimEnd('.', ',', ';', '!', '?', ')', '"', '\'')
                ?: return null
            return normalizeTrackOrPlaylistUrl(url)
        }
        val raw = intent.data?.toString() ?: return null
        return normalizeTrackOrPlaylistUrl(raw)
    }

    fun normalizeTrackOrPlaylistUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val candidate = if (trimmed.startsWith("soundcloud://")) {
            trimmed.replace("soundcloud://", "https://soundcloud.com/")
        } else {
            trimmed
        }
        val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (host !in hosts) return null

        val segments = uri.pathSegments.orEmpty().map { it.lowercase() }
        if (segments.isEmpty()) return null
        if (host != "on.soundcloud.com" && segments.first() in ignoredPaths) return null

        return candidate
            .replace("m.soundcloud.com", "soundcloud.com")
            .replace("www.soundcloud.com", "soundcloud.com")
    }

    fun openHandlingSettings(context: Context) {
        val packageUri = Uri.parse("package:${context.packageName}")
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, packageUri)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
