package dev.amply.player.data

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import dev.amply.player.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import dev.amply.player.auth.AmplyAuthInterceptor
import dev.amply.player.auth.AmplyClientIdProvider
import java.io.File
import java.io.FileOutputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class SoundCloudClient(
    val clientIdProvider: AmplyClientIdProvider = AmplyClientIdProvider(),
    onRefreshSessionBlocking: ((rejectedToken: String, clientId: String, accountRejected: Boolean) -> String?)? = null,
    onDataDomeDetected: ((challengeUrl: String, isWrite: Boolean) -> Unit)? = null,
    onWriteOutcome: ((code: Int, body: String?, afterSolve: Boolean) -> Unit)? = null,
    private val onTrackRestricted: ((trackId: String, reason: AmplyUnavailableReason) -> Unit)? = null
) {

    @Volatile
    var writeBridge: AmplyWebViewWriteBridge? = null

    private val authInterceptor = AmplyAuthInterceptor(
        clientIdProvider = clientIdProvider,
        onRefreshSessionBlocking = onRefreshSessionBlocking,
        onDataDomeDetected = onDataDomeDetected,
        onWriteOutcome = onWriteOutcome
    )

    private val client = OkHttpClient.Builder()
        .addInterceptor(authInterceptor)
        .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .build()

    private val userAgent = AmplyClientIdProvider.DEFAULT_UA

    private fun JSONObject.optCleanString(key: String, fallback: String = ""): String {
        if (isNull(key)) return fallback
        val value = optString(key, "").trim()
        return if (value.isEmpty() || value.equals("null", ignoreCase = true)) fallback else value
    }

    private val artworkSizeRegex = Regex(
        "-(?:large|small|tiny|mini|badge|t67x67|t120x120|t200x200|t300x300|crop)(?=\\.|\\?|$)",
        RegexOption.IGNORE_CASE
    )

    private fun normalizeArtwork(raw: String?, fallback: String? = null): String {
        val candidate = raw?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?: fallback?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?: return ""
        return candidate.replace(artworkSizeRegex, "-t500x500")
    }

    private fun isRateLimitOrServerTransient(err: Throwable?): Boolean {
        val msg = err?.message.orEmpty()
        return Regex("""HTTP\s+(429|502|503|504)\b""").containsMatchIn(msg)
    }

    private fun <T> executeWithBackoff(maxAttempts: Int = 4, block: () -> T): T {
        var lastError: Exception? = null
        for (attempt in 1..maxAttempts) {
            try {
                return block()
            } catch (err: Exception) {
                val isRateLimit = err.message?.contains("HTTP 429") == true
                val transient = isDnsOrOfflineError(err) || isTimeoutError(err) || isRateLimitOrServerTransient(err)
                if (!transient || attempt == maxAttempts) {
                    throw err
                }
                lastError = err
                val delayMs = if (isRateLimit) {
                    when (attempt) {
                        1 -> 1_200L
                        2 -> 2_500L
                        else -> 4_000L
                    }
                } else {
                    when (attempt) {
                        1 -> 600L
                        2 -> 1_500L
                        else -> 3_000L
                    }
                }
                try {
                    Thread.sleep(delayMs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw err
                }
            }
        }
        throw lastError ?: IllegalStateException("Network request failed")
    }

    private fun fetchString(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .header("Origin", "https://soundcloud.com")
            .header("Referer", "https://soundcloud.com/")
            .build()
        return executeWithBackoff {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code} for $url")
                }
                response.body?.string() ?: ""
            }
        }
    }

    private fun obtainClientId(forceRefresh: Boolean = false): String =
        clientIdProvider.getBlocking(forceRefresh = forceRefresh)

    data class SearchTracksResult(
        val tracks: List<Track>,
        val artistAvatarsById: Map<String, String> = emptyMap(),
        val artistAvatarsByName: Map<String, String> = emptyMap(),
        val artistIdsByName: Map<String, String> = emptyMap(),
        val nextHref: String? = null
    )

    data class SearchArtistItem(
        val id: String,
        val name: String,
        val username: String,
        val avatarUrl: String,
        val followersCount: Int,
        val permalinkUrl: String,
        val isVerified: Boolean
    )

    data class SearchArtistsResult(
        val items: List<SearchArtistItem>,
        val nextHref: String? = null
    )

    data class SearchPlaylistItem(
        val id: String,
        val title: String,
        val artist: String,
        val artworkUrl: String,
        val trackCount: Int,
        val isAlbum: Boolean
    )

    data class SearchPlaylistsResult(
        val items: List<SearchPlaylistItem>,
        val nextHref: String? = null
    )

    private fun restrictionCode(restriction: AmplyUnavailableReason?): String = when (restriction) {
        AmplyUnavailableReason.PREVIEW -> "preview"
        AmplyUnavailableReason.DRM -> "geo"
        AmplyUnavailableReason.DELETED,
        null -> "unavailable"
    }

    private fun parseSearchTracksJson(jsonText: String): SearchTracksResult {
        val root = JSONObject(jsonText)
        val collection = root.optJSONArray("collection") ?: return SearchTracksResult(emptyList())
        val tracks = mutableListOf<Track>()
        val avatarsById = linkedMapOf<String, String>()
        val avatarsByName = linkedMapOf<String, String>()
        val idsByName = linkedMapOf<String, String>()

        for (i in 0 until collection.length()) {
            val obj = collection.optJSONObject(i) ?: continue
            val rawId = obj.optLong("id", 0L)
            if (rawId <= 0L) continue
            val id = rawId.toString()
            val title = obj.optString("title", "Без названия")
            val durationMs = obj.optLong("duration", 0L)
            val genre = obj.optString("genre", "SoundCloud").ifBlank { "SoundCloud" }
            val permalink = obj.optString("permalink_url", "")
            val user = obj.optJSONObject("user")
            val artist = user?.optCleanString("username", "Неизвестный артист") ?: "Неизвестный артист"
            val artistId = user?.optLong("id", 0L)?.takeIf { it > 0L }?.toString().orEmpty()
            val rawArt = obj.optCleanString("artwork_url")
            val rawAvatar = user?.optCleanString("avatar_url").orEmpty()
            val normalizedAvatar = normalizeArtwork(rawAvatar)
            val artworkUrl = normalizeArtwork(rawArt, rawAvatar)

            // Store strictly real user profile avatar URLs (never track artwork!).
            if (artistId.isNotEmpty() && artist.isNotBlank() && !artist.equals("Неизвестный артист", true)) {
                idsByName.putIfAbsent(artist.trim().lowercase(), artistId)
            }
            if (normalizedAvatar.isNotBlank()) {
                if (artistId.isNotEmpty()) avatarsById.putIfAbsent(artistId, normalizedAvatar)
                if (artist.isNotBlank() && !artist.equals("Неизвестный артист", true)) {
                    avatarsByName.putIfAbsent(artist, normalizedAvatar)
                }
            }

            val media = obj.optJSONObject("media")
            val transcodings = media?.optJSONArray("transcodings")
            val restriction = AmplyUnavailableTrackStore.restrictionReasonFromJson(obj)
            if (restriction != null) {
                onTrackRestricted?.invoke(id, restriction)
            }
            val chosenTranscodingUrl = pickPreferredTranscoding(transcodings)
            val unavailable = chosenTranscodingUrl.isEmpty()

            tracks.add(
                Track(
                    id = id,
                    title = title,
                    artist = artist,
                    durationMs = durationMs,
                    genre = genre,
                    transcodingUrl = chosenTranscodingUrl,
                    artworkUrl = artworkUrl,
                    permalinkUrl = permalink,
                    isFromNetwork = true,
                    artistId = artistId,
                    isUnavailable = unavailable,
                    unavailableReason = if (unavailable) restrictionCode(restriction) else ""
                )
            )
        }
        return SearchTracksResult(
            tracks = tracks,
            artistAvatarsById = avatarsById,
            artistAvatarsByName = avatarsByName,
            artistIdsByName = idsByName,
            nextHref = extractNextHref(root)
        )
    }

    suspend fun searchTracksWithAvatars(query: String, limit: Int = 50): Result<SearchTracksResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val q = URLEncoder.encode(query.trim(), "UTF-8")
                if (q.isEmpty()) return@runCatching SearchTracksResult(emptyList())
                val rawUrl = "https://api-v2.soundcloud.com/search/tracks?q=$q&limit=$limit&linked_partitioning=1&app_locale=en"
                val jsonText = fetchStringWithClientIdRetry { cid -> appendClientIdIfMissing(rawUrl, cid) }
                parseSearchTracksJson(jsonText)
            }
        }

    suspend fun searchTracksPage(nextHref: String): Result<SearchTracksResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanUrl = nextHref.trim()
                if (cleanUrl.isEmpty()) return@runCatching SearchTracksResult(emptyList())
                val jsonText = fetchStringWithClientIdRetry { cid -> appendClientIdIfMissing(cleanUrl, cid) }
                parseSearchTracksJson(jsonText)
            }
        }

    private fun parseSearchUsersJson(jsonText: String): SearchArtistsResult {
        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("collection") ?: return SearchArtistsResult(emptyList())
        val items = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optLong("id", 0L).takeIf { it > 0L }?.toString() ?: continue
                val username = obj.optCleanString("username")
                val fullName = obj.optCleanString("full_name")
                val display = fullName.ifBlank { username }.trim()
                if (display.isEmpty()) continue
                add(
                    SearchArtistItem(
                        id = id,
                        name = display,
                        username = username.ifBlank { display },
                        avatarUrl = normalizeArtwork(obj.optCleanString("avatar_url")),
                        followersCount = obj.optInt("followers_count", 0).coerceAtLeast(0),
                        permalinkUrl = obj.optCleanString("permalink_url"),
                        isVerified = obj.optBoolean("verified", false)
                    )
                )
            }
        }
        return SearchArtistsResult(items = items, nextHref = extractNextHref(root))
    }

    suspend fun searchUsers(query: String, limit: Int = 50): Result<SearchArtistsResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val q = URLEncoder.encode(query.trim(), "UTF-8")
                if (q.isEmpty()) return@runCatching SearchArtistsResult(emptyList())
                val rawUrl = "https://api-v2.soundcloud.com/search/users?q=$q&limit=$limit&linked_partitioning=1&app_locale=en"
                val jsonText = fetchStringWithClientIdRetry { cid -> appendClientIdIfMissing(rawUrl, cid) }
                parseSearchUsersJson(jsonText)
            }
        }

    suspend fun searchUsersPage(nextHref: String): Result<SearchArtistsResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanUrl = nextHref.trim()
                if (cleanUrl.isEmpty()) return@runCatching SearchArtistsResult(emptyList())
                val jsonText = fetchStringWithClientIdRetry { cid -> appendClientIdIfMissing(cleanUrl, cid) }
                parseSearchUsersJson(jsonText)
            }
        }

    private fun parseSearchCollectionsJson(jsonText: String): SearchPlaylistsResult {
        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("collection") ?: return SearchPlaylistsResult(emptyList())
        val items = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optLong("id", 0L).takeIf { it > 0L }?.toString() ?: continue
                val title = obj.optCleanString("title")
                if (title.isEmpty()) continue
                val userObj = obj.optJSONObject("user")
                val artist = userObj?.optCleanString("username").orEmpty()
                val rawArt = obj.optCleanString("artwork_url")
                val fallbackArt = obj.optJSONArray("tracks")
                    ?.optJSONObject(0)
                    ?.optCleanString("artwork_url")
                    .orEmpty()
                val isAlbum = obj.optBoolean("is_album", false) ||
                    obj.optCleanString("set_type").equals("album", ignoreCase = true) ||
                    obj.optCleanString("kind").equals("album", ignoreCase = true)
                add(
                    SearchPlaylistItem(
                        id = id,
                        title = title,
                        artist = artist,
                        artworkUrl = normalizeArtwork(rawArt, fallbackArt),
                        trackCount = obj.optInt("track_count", 0).coerceAtLeast(0),
                        isAlbum = isAlbum
                    )
                )
            }
        }
        return SearchPlaylistsResult(items = items, nextHref = extractNextHref(root))
    }

    suspend fun searchCollections(query: String, limit: Int = 50): Result<SearchPlaylistsResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val q = URLEncoder.encode(query.trim(), "UTF-8")
                if (q.isEmpty()) return@runCatching SearchPlaylistsResult(emptyList())
                val rawUrl = "https://api-v2.soundcloud.com/search/playlists?q=$q&limit=$limit&linked_partitioning=1&app_locale=en"
                val jsonText = fetchStringWithClientIdRetry { cid -> appendClientIdIfMissing(rawUrl, cid) }
                parseSearchCollectionsJson(jsonText)
            }
        }

    suspend fun searchCollectionsPage(nextHref: String): Result<SearchPlaylistsResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanUrl = nextHref.trim()
                if (cleanUrl.isEmpty()) return@runCatching SearchPlaylistsResult(emptyList())
                val jsonText = fetchStringWithClientIdRetry { cid -> appendClientIdIfMissing(cleanUrl, cid) }
                parseSearchCollectionsJson(jsonText)
            }
        }

    suspend fun resolveByUrl(permalinkUrl: String): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = permalinkUrl.trim()
                if (!clean.startsWith("http")) {
                    throw IllegalArgumentException("Укажи корректную ссылку SoundCloud")
                }
                val encoded = URLEncoder.encode(clean, "UTF-8")
                var clientId = obtainClientId()
                val jsonText = try {
                    fetchString("https://api-v2.soundcloud.com/resolve?url=$encoded&client_id=$clientId")
                } catch (_: Exception) {
                    clientId = obtainClientId(forceRefresh = true)
                    fetchString("https://api-v2.soundcloud.com/resolve?url=$encoded&client_id=$clientId")
                }
                val root = JSONObject(jsonText)
                val tracks = mutableListOf<Track>()

                fun parseTrack(obj: JSONObject): Track? {
                    val rawId = obj.optLong("id", 0L)
                    if (rawId <= 0L) return null
                    val id = rawId.toString()
                    val title = obj.optString("title", "Без названия")
                    val durationMs = obj.optLong("duration", 0L)
                    val genre = obj.optString("genre", "SoundCloud").ifBlank { "SoundCloud" }
                    val permalink = obj.optString("permalink_url", clean)
                    val user = obj.optJSONObject("user")
                    val artist = user?.optCleanString("username", "Неизвестный артист") ?: "Неизвестный артист"
                    val artistId = user?.optLong("id", 0L)?.takeIf { it > 0L }?.toString().orEmpty()
                    val rawArt = obj.optCleanString("artwork_url")
                    val avatarArt = user?.optCleanString("avatar_url").orEmpty()
                    val artworkUrl = normalizeArtwork(rawArt, avatarArt)
                    val restriction = AmplyUnavailableTrackStore.restrictionReasonFromJson(obj)
                    if (restriction != null) {
                        onTrackRestricted?.invoke(id, restriction)
                    }
                    val transcodings = obj.optJSONObject("media")?.optJSONArray("transcodings") ?: return null
                    val url = pickPreferredTranscoding(transcodings)
                    if (url.isEmpty()) return null
                    return Track(id, title, artist, durationMs, genre, url, artworkUrl, permalink, true, artistId)
                }

                when (root.optString("kind")) {
                    "track" -> parseTrack(root)?.let(tracks::add)
                    "playlist" -> {
                        val arr = root.optJSONArray("tracks")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                arr.optJSONObject(i)?.let(::parseTrack)?.let(tracks::add)
                            }
                        }
                    }
                }
                tracks
            }
        }

    suspend fun resolveStreamUrl(
        transcodingUrl: String,
        oauthToken: String? = null,
        rawCookies: String? = null
    ): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (transcodingUrl.isBlank()) {
                    throw IllegalArgumentException("Пустая ссылка транскодинга")
                }
                val separator = if (transcodingUrl.contains("?")) "&" else "?"
                val jsonText = try {
                    val clientId = obtainClientId()
                    fetchString("$transcodingUrl${separator}client_id=$clientId")
                } catch (firstErr: Exception) {
                    if (isDnsOrOfflineError(firstErr)) throw firstErr
                    val refreshedRes = runCatching {
                        val clientId = obtainClientId(forceRefresh = true)
                        fetchString("$transcodingUrl${separator}client_id=$clientId")
                    }
                    refreshedRes.getOrElse {
                        if (!oauthToken.isNullOrBlank()) {
                            val (code, body) = executeAuthedGet(transcodingUrl, oauthToken, rawCookies)
                            if (code in 200..299 && body.isNotBlank()) body
                            else throw IllegalStateException("HTTP $code (${firstErr.message ?: "ошибка потока"})")
                        } else {
                            throw firstErr
                        }
                    }
                }
                val root = JSONObject(jsonText)
                root.optString("url").takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("SoundCloud не вернул ссылку на поток")
            }
        }

    private fun pickPreferredTranscoding(transcodings: org.json.JSONArray?): String {
        if (transcodings == null) return ""
        var progressiveFull = ""
        var hlsFull = ""
        var progressiveAny = ""
        var hlsAny = ""
        for (j in 0 until transcodings.length()) {
            val t = transcodings.optJSONObject(j) ?: continue
            val tUrl = t.optCleanString("url")
            if (tUrl.isEmpty()) continue
            val proto = t.optJSONObject("format")?.optCleanString("protocol")
            val isSnipped = t.optBoolean("snipped", false) || tUrl.contains("/preview/")
            if (proto == "progressive") {
                if (progressiveAny.isEmpty()) progressiveAny = tUrl
                if (!isSnipped && progressiveFull.isEmpty()) progressiveFull = tUrl
            } else if (proto == "hls") {
                if (hlsAny.isEmpty()) hlsAny = tUrl
                if (!isSnipped && hlsFull.isEmpty()) hlsFull = tUrl
            }
        }
        return progressiveFull
            .ifEmpty { hlsFull }
            .ifEmpty { progressiveAny }
            .ifEmpty { hlsAny }
    }

    private fun findProgressiveTranscoding(transcodings: org.json.JSONArray?): String {
        if (transcodings == null) return ""
        var progressiveFull = ""
        var progressiveAny = ""
        for (j in 0 until transcodings.length()) {
            val t = transcodings.optJSONObject(j) ?: continue
            val tUrl = t.optCleanString("url")
            if (tUrl.isEmpty()) continue
            val proto = t.optJSONObject("format")?.optCleanString("protocol")
            val isSnipped = t.optBoolean("snipped", false) || tUrl.contains("/preview/")
            if (proto == "progressive") {
                if (progressiveAny.isEmpty()) progressiveAny = tUrl
                if (!isSnipped && progressiveFull.isEmpty()) progressiveFull = tUrl
            }
        }
        return progressiveFull.ifEmpty { progressiveAny }
    }

    private suspend fun tryFindProgressiveUrl(
        track: Track,
        oauthToken: String?,
        rawCookies: String?
    ): String? {
        if (!track.permalinkUrl.startsWith("http")) return null
        return runCatching {
            val encoded = URLEncoder.encode(track.permalinkUrl.trim(), "UTF-8")
            val clientId = obtainClientId()
            val jsonText = fetchString("https://api-v2.soundcloud.com/resolve?url=$encoded&client_id=$clientId")
            val root = JSONObject(jsonText)
            val progTranscoding = findProgressiveTranscoding(root.optJSONObject("media")?.optJSONArray("transcodings"))
            if (progTranscoding.isEmpty()) return@runCatching null
            val resolved = resolveStreamUrl(progTranscoding, oauthToken, rawCookies).getOrNull()
            resolved?.takeIf { it.isNotBlank() && !it.contains(".m3u8", ignoreCase = true) }
        }.getOrNull()
    }

    private data class HlsPlaylistData(
        val initMapUrl: String?,
        val segmentUrls: List<String>
    )

    private fun parseHlsPlaylist(playlistUrl: String, playlistText: String): HlsPlaylistData {
        val baseUrl = playlistUrl.toHttpUrlOrNull()
            ?: throw IllegalStateException("Поток недоступен для скачивания.")
        val lines = playlistText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.none { it.startsWith("#EXTM3U") }) {
            throw IllegalStateException("Поток недоступен для скачивания.")
        }

        // Check master playlist -> pick highest bandwidth variant if present.
        var bestBandwidth = -1L
        var bestVariantUrl: String? = null
        var pendingBandwidth = -1L
        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                pendingBandwidth = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
                    .find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
            } else if (!line.startsWith("#") && pendingBandwidth >= 0L) {
                val resolved = baseUrl.resolve(line)?.toString()
                if (resolved != null && pendingBandwidth >= bestBandwidth) {
                    bestBandwidth = pendingBandwidth
                    bestVariantUrl = resolved
                }
                pendingBandwidth = -1L
            }
        }
        if (bestVariantUrl != null) {
            val childText = fetchString(bestVariantUrl)
            return parseHlsPlaylist(bestVariantUrl, childText)
        }

        // Reject encrypted / DRM HLS streams honestly.
        for (line in lines) {
            if (line.startsWith("#EXT-X-KEY:", ignoreCase = true)) {
                val method = Regex("""METHOD=([A-Z0-9\-]+)""", RegexOption.IGNORE_CASE)
                    .find(line)?.groupValues?.getOrNull(1).orEmpty()
                if (method.isNotEmpty() && !method.equals("NONE", ignoreCase = true)) {
                    throw IllegalStateException("Трек защищён DRM и недоступен для скачивания.")
                }
            }
        }

        var initMapUrl: String? = null
        val segments = mutableListOf<String>()
        for (line in lines) {
            if (line.startsWith("#EXT-X-MAP:", ignoreCase = true)) {
                val rawUri = Regex("""URI="([^"]+)"""", RegexOption.IGNORE_CASE)
                    .find(line)?.groupValues?.getOrNull(1)
                if (!rawUri.isNullOrBlank()) {
                    initMapUrl = baseUrl.resolve(rawUri)?.toString()
                }
            } else if (!line.startsWith("#")) {
                baseUrl.resolve(line)?.toString()?.let(segments::add)
            }
        }
        if (segments.isEmpty()) {
            throw IllegalStateException("Поток недоступен для скачивания.")
        }
        return HlsPlaylistData(initMapUrl = initMapUrl, segmentUrls = segments)
    }

    private fun looksLikeValidAudio(file: File): Boolean = runCatching {
        if (!file.exists() || file.length() < 4_096L) return false
        val header = ByteArray(16)
        val read = file.inputStream().use { it.read(header) }
        if (read < 4) return false
        val prefix = String(header, 0, read, Charsets.US_ASCII).trimStart()
        if (prefix.startsWith("#EXTM3U") || prefix.startsWith("<") || prefix.startsWith("{") || prefix.startsWith("[")) {
            return false
        }
        val b0 = header[0].toInt() and 0xFF
        val b1 = header[1].toInt() and 0xFF
        val b2 = header[2].toInt() and 0xFF
        val b3 = header[3].toInt() and 0xFF
        if (b0 == 'I'.code && b1 == 'D'.code && b2 == '3'.code) return true // ID3/MP3
        if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) return true // MP3/AAC ADTS frame sync
        if (b0 == 0x47) return true // MPEG-TS sync byte
        if (b0 == 'O'.code && b1 == 'g'.code && b2 == 'g'.code && b3 == 'S'.code) return true // Ogg/Opus
        if (b0 == 'f'.code && b1 == 'L'.code && b2 == 'a'.code && b3 == 'C'.code) return true // FLAC
        if (read >= 8 && header[4].toInt() == 'f'.code && header[5].toInt() == 't'.code &&
            header[6].toInt() == 'y'.code && header[7].toInt() == 'p'.code
        ) return true // MP4/M4A/fMP4
        false
    }.getOrDefault(false)

    private suspend fun downloadHlsToTempFile(playlistUrl: String, tempFile: File): String =
        withContext(Dispatchers.IO) {
            val playlistText = fetchString(playlistUrl)
            val parsed = parseHlsPlaylist(playlistUrl, playlistText)
            val isFmp4 = parsed.initMapUrl != null
            FileOutputStream(tempFile).use { out ->
                val orderedUrls = buildList {
                    parsed.initMapUrl?.let(::add)
                    addAll(parsed.segmentUrls)
                }
                for (segUrl in orderedUrls) {
                    currentCoroutineContext().ensureActive()
                    val req = Request.Builder()
                        .url(segUrl)
                        .header("User-Agent", userAgent)
                        .header("Origin", "https://soundcloud.com")
                        .header("Referer", "https://soundcloud.com/")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw IllegalStateException("Ошибка загрузки сегмента: HTTP ${resp.code}")
                        }
                        val stream = resp.body?.byteStream()
                            ?: throw IllegalStateException("Пустой сегмент аудиопотока.")
                        stream.copyTo(out)
                    }
                }
                out.fd.sync()
            }
            if (!looksLikeValidAudio(tempFile)) {
                throw IllegalStateException("Загруженный файл повреждён или не является аудио.")
            }
            if (isFmp4) "m4a" else "mp3"
        }

    private fun saveTempAudioToDownloads(
        context: Context,
        tempFile: File,
        fileName: String,
        mimeType: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Amply")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Не удалось создать файл в Загрузках.")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    tempFile.inputStream().use { it.copyTo(out) }
                } ?: throw IllegalStateException("Не удалось открыть поток записи.")
                val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            } catch (err: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw err
            }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Amply")
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            tempFile.copyTo(outFile, overwrite = true)
        }
    }

    suspend fun downloadTrackToDownloads(
        context: Context,
        track: Track,
        oauthToken: String? = null,
        rawCookies: String? = null
    ): Result<String> =
        withContext(Dispatchers.IO) {
            val tempFile = File(context.cacheDir, "amply_dl_${System.nanoTime()}.tmp")
            try {
                runCatching {
                    var streamUrl = resolveStreamUrl(
                        transcodingUrl = track.transcodingUrl,
                        oauthToken = oauthToken,
                        rawCookies = rawCookies
                    ).getOrThrow()

                    // If resolved URL is HLS, try resolving a full progressive MP3 transcoding first.
                    if (streamUrl.contains(".m3u8", ignoreCase = true)) {
                        tryFindProgressiveUrl(track, oauthToken, rawCookies)?.let { progressiveUrl ->
                            streamUrl = progressiveUrl
                        }
                    }

                    val ext: String
                    val mimeType: String
                    if (streamUrl.contains(".m3u8", ignoreCase = true)) {
                        ext = downloadHlsToTempFile(streamUrl, tempFile)
                        mimeType = if (ext == "m4a") "audio/mp4" else "audio/mpeg"
                    } else {
                        val request = Request.Builder()
                            .url(streamUrl)
                            .header("User-Agent", userAgent)
                            .build()
                        client.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) {
                                throw IllegalStateException("Ошибка загрузки: HTTP ${response.code}")
                            }
                            val input = response.body?.byteStream()
                                ?: throw IllegalStateException("Пустой ответ от сервера.")
                            FileOutputStream(tempFile).use { out ->
                                val buffer = ByteArray(16 * 1024)
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    out.write(buffer, 0, read)
                                }
                                out.fd.sync()
                            }
                        }
                        if (!looksLikeValidAudio(tempFile)) {
                            throw IllegalStateException("Загруженный файл повреждён или не является аудио.")
                        }
                        ext = "mp3"
                        mimeType = "audio/mpeg"
                    }

                    val safeName = "${track.artist} - ${track.title}"
                        .replace(Regex("""[\\/:*?"<>|]"""), "_")
                        .take(80)
                    val fileName = "$safeName.$ext"
                    saveTempAudioToDownloads(context, tempFile, fileName, mimeType)
                    "Сохранено в Загрузки/Amply/$fileName"
                }
            } finally {
                runCatching { if (tempFile.exists()) tempFile.delete() }
            }
        }

    suspend fun verifyCredentials(username: String, password: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanUser = username.trim()
                if (cleanUser.length < 3 || password.length < 6) {
                    throw IllegalArgumentException("Неверное имя пользователя или пароль")
                }
                val encoded = URLEncoder.encode(cleanUser, "UTF-8")
                var clientId = obtainClientId()
                val jsonText = try {
                    fetchString("https://api-v2.soundcloud.com/search/users?q=$encoded&client_id=$clientId&limit=1")
                } catch (_: Exception) {
                    clientId = obtainClientId(forceRefresh = true)
                    fetchString("https://api-v2.soundcloud.com/search/users?q=$encoded&client_id=$clientId&limit=1")
                }
                val root = JSONObject(jsonText)
                val collection = root.optJSONArray("collection")
                val foundUser = collection?.optJSONObject(0)
                    ?: throw IllegalStateException("Аккаунт не найден")
                foundUser.optString("username", cleanUser).ifBlank { cleanUser }
            }
        }

    private fun appendClientIdIfMissing(url: String, clientId: String): String {
        if (clientId.isBlank() || url.contains("client_id=")) return url
        val sep = if (url.contains("?")) "&" else "?"
        return "${url}${sep}client_id=$clientId"
    }

    private fun extractNextHref(root: JSONObject): String? =
        root.optString("next_href")
            .trim()
            .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }

    private fun fetchStringWithClientIdRetry(buildUrl: (String) -> String): String {
        val clientId = obtainClientId()
        return try {
            fetchString(buildUrl(clientId))
        } catch (err: Exception) {
            if (isDnsOrOfflineError(err)) throw err
            val refreshed = obtainClientId(forceRefresh = true)
            fetchString(buildUrl(refreshed))
        }
    }

    private fun fetchArtistPageJson(
        rawUrl: String,
        oauthToken: String?,
        rawCookies: String?
    ): Result<JSONObject> = runCatching {
        val publicAttempt = runCatching {
            fetchStringWithClientIdRetry { cid -> appendClientIdIfMissing(rawUrl, cid) }
        }
        val body = publicAttempt.getOrElse { publicErr ->
            if (!oauthToken.isNullOrBlank()) {
                val (code, resp) = executeAuthedGet(rawUrl, oauthToken, rawCookies)
                if (code in 200..299 && resp.isNotBlank()) {
                    resp
                } else {
                    throw IllegalStateException("HTTP $code (${publicErr.message ?: "ошибка запроса"})")
                }
            } else {
                throw publicErr
            }
        }
        if (body.isBlank()) throw IllegalStateException("Пустой ответ от SoundCloud")
        JSONObject(body)
    }

    private fun parseUserObject(
        obj: JSONObject,
        fallbackName: String,
        fallbackUsername: String
    ): Pair<String, dev.amply.player.model.AmplyArtistProfile> {
        val userId = obj.optLong("id", 0L).takeIf { it > 0L }?.toString().orEmpty()
        val rawUsername = obj.optCleanString("username", fallbackUsername).trimStart('@')
        val displayName = obj.optCleanString("full_name", rawUsername).ifBlank { fallbackName }
        val avatarUrl = normalizeArtwork(obj.optCleanString("avatar_url")).takeIf { it.isNotBlank() }
        val bannerUrl = obj.optJSONObject("visuals")
            ?.optJSONArray("visuals")
            ?.optJSONObject(0)
            ?.optCleanString("visual_url")
            ?.takeIf { it.isNotBlank() }
        return userId to dev.amply.player.model.AmplyArtistProfile(
            id = userId.ifBlank { fallbackName.lowercase().replace(" ", "_") },
            name = displayName,
            username = rawUsername,
            avatarUrl = avatarUrl,
            bannerUrl = bannerUrl,
            bio = obj.optCleanString("description"),
            city = obj.optCleanString("city"),
            country = obj.optCleanString("country"),
            isVerified = obj.optBoolean("verified", false),
            followersCount = obj.optInt("followers_count", 0),
            followingsCount = obj.optInt("followings_count", 0),
            trackCount = obj.optInt("track_count", 0),
            playlistCount = obj.optInt("playlist_count", 0),
            likesCount = obj.optInt("likes_count", 0)
        )
    }

    private fun parseArtistTracksWithArt(collection: org.json.JSONArray, fallbackAvatar: String?): List<Track> {
        val out = mutableListOf<Track>()
        for (i in 0 until collection.length()) {
            val item = collection.optJSONObject(i) ?: continue
            val obj = item.optJSONObject("track") ?: item
            val id = obj.optLong("id", 0L)
            if (id == 0L) continue
            val title = obj.optCleanString("title", "Без названия")
            val userObj = obj.optJSONObject("user")
            val artist = userObj?.optCleanString("username", "Неизвестный артист")
                ?: "Неизвестный артист"
            val artistId = userObj?.optLong("id", 0L)?.takeIf { it > 0L }?.toString().orEmpty()
            val durationMs = obj.optLong("duration", 0L)
            val genre = obj.optCleanString("genre", "SoundCloud")
            val rawArt = obj.optCleanString("artwork_url")
            val userArt = userObj?.optCleanString("avatar_url").orEmpty()
            val artworkUrl = normalizeArtwork(rawArt, userArt.ifBlank { fallbackAvatar.orEmpty() })
            val permalink = obj.optCleanString("permalink_url")
            val restriction = AmplyUnavailableTrackStore.restrictionReasonFromJson(obj)
            if (restriction != null) {
                onTrackRestricted?.invoke(id.toString(), restriction)
            }
            val chosenUrl = pickPreferredTranscoding(obj.optJSONObject("media")?.optJSONArray("transcodings"))
            val unavailable = chosenUrl.isBlank()
            out.add(
                Track(
                    id = id.toString(),
                    title = title,
                    artist = artist,
                    durationMs = durationMs,
                    genre = genre,
                    transcodingUrl = chosenUrl,
                    artworkUrl = artworkUrl,
                    permalinkUrl = permalink,
                    isFromNetwork = true,
                    artistId = artistId,
                    isUnavailable = unavailable,
                    unavailableReason = if (unavailable) restrictionCode(restriction) else ""
                )
            )
        }
        return out
    }

    private fun parseCollectionAndNext(body: String): Pair<org.json.JSONArray?, String?> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return null to null
        return if (trimmed.startsWith("[")) {
            org.json.JSONArray(trimmed) to null
        } else {
            val root = JSONObject(trimmed)
            val arr = root.optJSONArray("collection")
                ?: root.optJSONArray("playlists")
                ?: root.optJSONArray("tracks")
            arr to extractNextHref(root)
        }
    }

    private fun fetchCollectionPage(
        rawUrl: String,
        oauthToken: String?,
        rawCookies: String?,
        preferAuth: Boolean = false
    ): Result<Pair<org.json.JSONArray?, String?>> = runCatching {
        val body = if (preferAuth && !oauthToken.isNullOrBlank()) {
            val (code, resp) = executeAuthedGet(rawUrl, oauthToken, rawCookies)
            if (code in 200..299 && resp.isNotBlank()) resp
            else fetchStringWithClientIdRetry { cid -> appendClientIdIfMissing(rawUrl, cid) }
        } else {
            fetchArtistPageJsonRaw(rawUrl, oauthToken, rawCookies).getOrThrow()
        }
        parseCollectionAndNext(body)
    }

    private fun fetchArtistPageJsonRaw(
        rawUrl: String,
        oauthToken: String?,
        rawCookies: String?
    ): Result<String> = runCatching {
        val publicAttempt = runCatching {
            fetchStringWithClientIdRetry { cid -> appendClientIdIfMissing(rawUrl, cid) }
        }
        val body = publicAttempt.getOrElse { publicErr ->
            if (!oauthToken.isNullOrBlank()) {
                val (code, resp) = executeAuthedGet(rawUrl, oauthToken, rawCookies)
                if (code in 200..299 && resp.isNotBlank()) {
                    resp
                } else {
                    throw IllegalStateException("HTTP $code (${publicErr.message ?: "ошибка запроса"})")
                }
            } else {
                throw publicErr
            }
        }
        if (body.isBlank()) throw IllegalStateException("Пустой ответ от SoundCloud")
        body
    }

    private fun parseArtistPlaylists(
        collection: org.json.JSONArray,
        fallbackAvatar: String? = null,
        onlyOwnedByUserId: String? = null,
        onlyPlaylistKinds: Boolean = false
    ): List<dev.amply.player.model.AmplyArtistPlaylist> = buildList {
        for (i in 0 until collection.length()) {
            val item = collection.optJSONObject(i) ?: continue
            val itemType = item.optCleanString("type").lowercase()
            val itemKind = item.optCleanString("kind").lowercase()
            val embeddedPlaylist = item.optJSONObject("playlist")
                ?: item.optJSONObject("system_playlist")
            val obj = embeddedPlaylist ?: item

            if (onlyPlaylistKinds) {
                val isPlaylist = embeddedPlaylist != null ||
                    itemType.contains("playlist") ||
                    itemType.contains("album") ||
                    itemKind.contains("playlist") ||
                    obj.optCleanString("kind").lowercase().contains("playlist") ||
                    obj.has("tracks") && obj.has("track_count")
                if (!isPlaylist) continue
            }

            if (onlyOwnedByUserId != null) {
                val ownerId = obj.optJSONObject("user")?.optLong("id", 0L)?.toString()
                    ?: obj.optLong("user_id", 0L).takeIf { it > 0L }?.toString()
                if (ownerId != null && ownerId != onlyOwnedByUserId) continue
            }

            val id = obj.optLong("id", 0L).takeIf { it > 0L }?.toString()
                ?: obj.optCleanString("urn").substringAfterLast(':').takeIf { it.isNotBlank() }
                ?: continue
            val title = obj.optCleanString("title").takeIf { it.isNotBlank() } ?: continue
            val firstTrackArt = obj.optJSONArray("tracks")?.let { arr ->
                (0 until arr.length()).firstNotNullOfOrNull { idx ->
                    arr.optJSONObject(idx)?.optCleanString("artwork_url")?.takeIf { it.isNotBlank() }
                }
            }
            val ownerArt = obj.optJSONObject("user")?.optCleanString("avatar_url")
            val art = normalizeArtwork(
                obj.optCleanString("artwork_url"),
                firstTrackArt ?: ownerArt?.ifBlank { fallbackAvatar.orEmpty() } ?: fallbackAvatar
            ).takeIf { it.isNotBlank() }
            val count = obj.optInt("track_count", obj.optJSONArray("tracks")?.length() ?: 0)
            add(dev.amply.player.model.AmplyArtistPlaylist(id, title, count, art))
        }
    }

    data class PagedResult<T>(
        val items: List<T>,
        val nextHref: String?
    )

    suspend fun fetchArtistUploadsPage(
        url: String,
        fallbackAvatar: String? = null,
        oauthToken: String? = null,
        rawCookies: String? = null
    ): Result<PagedResult<Track>> = withContext(Dispatchers.IO) {
        fetchCollectionPage(url, oauthToken, rawCookies).map { (arr, nextHref) ->
            val items = if (arr != null) parseArtistTracksWithArt(arr, fallbackAvatar) else emptyList()
            PagedResult(items = items.distinctBy { it.id }, nextHref = nextHref)
        }
    }

    suspend fun fetchArtistPlaylistsPage(
        url: String,
        fallbackAvatar: String? = null,
        oauthToken: String? = null,
        rawCookies: String? = null,
        onlyOwnedByUserId: String? = null,
        onlyPlaylistKinds: Boolean = false,
        preferAuth: Boolean = false
    ): Result<PagedResult<dev.amply.player.model.AmplyArtistPlaylist>> = withContext(Dispatchers.IO) {
        fetchCollectionPage(url, oauthToken, rawCookies, preferAuth = preferAuth).map { (arr, nextHref) ->
            val items = if (arr != null) {
                parseArtistPlaylists(arr, fallbackAvatar, onlyOwnedByUserId, onlyPlaylistKinds)
            } else {
                emptyList()
            }
            PagedResult(items = items.distinctBy { it.id }, nextHref = nextHref)
        }
    }

    suspend fun fetchArtistPlaylistsWithFallbacks(
        userId: String,
        expectedCount: Int,
        fallbackAvatar: String?,
        oauthToken: String?,
        rawCookies: String?
    ): Pair<PagedResult<dev.amply.player.model.AmplyArtistPlaylist>, String?> = withContext(Dispatchers.IO) {
        data class PlaylistEndpoint(
            val url: String,
            val onlyPlaylistKinds: Boolean = false,
            val onlyOwnedByUserId: String? = null
        )

        val endpoints = listOf(
            PlaylistEndpoint("https://api-v2.soundcloud.com/users/$userId/playlists?limit=50&linked_partitioning=1&app_locale=en"),
            PlaylistEndpoint("https://api-v2.soundcloud.com/users/$userId/playlists_without_albums?limit=50&linked_partitioning=1&app_locale=en"),
            PlaylistEndpoint("https://api-v2.soundcloud.com/users/$userId/albums?limit=50&linked_partitioning=1&app_locale=en"),
            PlaylistEndpoint(
                "https://api-v2.soundcloud.com/users/$userId/spotlight?limit=25&linked_partitioning=1&app_locale=en",
                onlyPlaylistKinds = true
            ),
            PlaylistEndpoint(
                "https://api-v2.soundcloud.com/stream/users/$userId?limit=50&linked_partitioning=1&app_locale=en",
                onlyOwnedByUserId = userId,
                onlyPlaylistKinds = true
            )
        )
        val merged = linkedMapOf<String, dev.amply.player.model.AmplyArtistPlaylist>()
        var nextHref: String? = null
        var anySuccess = false
        var lastError: Throwable? = null

        for ((idx, ep) in endpoints.withIndex()) {
            var res = fetchArtistPlaylistsPage(
                url = ep.url,
                fallbackAvatar = fallbackAvatar,
                oauthToken = oauthToken,
                rawCookies = rawCookies,
                onlyOwnedByUserId = ep.onlyOwnedByUserId,
                onlyPlaylistKinds = ep.onlyPlaylistKinds,
                preferAuth = false
            )
            // If public endpoint returned empty/failed and we have OAuth session cookies, retry authenticated.
            if (!oauthToken.isNullOrBlank() && (res.isFailure || res.getOrNull()?.items.isNullOrEmpty())) {
                val authedRes = fetchArtistPlaylistsPage(
                    url = ep.url,
                    fallbackAvatar = fallbackAvatar,
                    oauthToken = oauthToken,
                    rawCookies = rawCookies,
                    onlyOwnedByUserId = ep.onlyOwnedByUserId,
                    onlyPlaylistKinds = ep.onlyPlaylistKinds,
                    preferAuth = true
                )
                if (authedRes.isSuccess && (authedRes.getOrNull()?.items?.isNotEmpty() == true || res.isFailure)) {
                    res = authedRes
                }
            }

            res.onSuccess { page ->
                anySuccess = true
                page.items.forEach { merged.putIfAbsent(it.id, it) }
                if (nextHref == null && page.nextHref != null && idx < 3) {
                    nextHref = page.nextHref
                }
                // If page 1 returned empty after filtering restricted sets, probe one next page.
                if (page.items.isEmpty() && !page.nextHref.isNullOrBlank() && idx < 3) {
                    fetchArtistPlaylistsPage(
                        url = page.nextHref,
                        fallbackAvatar = fallbackAvatar,
                        oauthToken = oauthToken,
                        rawCookies = rawCookies,
                        onlyOwnedByUserId = ep.onlyOwnedByUserId,
                        onlyPlaylistKinds = ep.onlyPlaylistKinds
                    ).onSuccess { p2 ->
                        p2.items.forEach { merged.putIfAbsent(it.id, it) }
                        if (nextHref == page.nextHref) nextHref = p2.nextHref
                    }
                }
            }.onFailure { err ->
                lastError = err
                runCatching { android.util.Log.w("SoundCloudClient", "Playlist endpoint failed [${ep.url}]: ${err.message}") }
            }
            if (idx == 2 && merged.isNotEmpty()) break
        }

        val error = when {
            merged.isNotEmpty() -> null
            !anySuccess -> "Не удалось загрузить плейлисты: ${lastError?.message ?: "ошибка сети"}"
            expectedCount > 0 -> "Открытых плейлистов нет (в профиле указано $expectedCount — возможно, они приватные или ограничены)."
            else -> null
        }
        PagedResult(merged.values.toList(), nextHref) to error
    }

    suspend fun fetchRelatedTracks(
        seedTrack: Track,
        limit: Int = 20,
        oauthToken: String? = null,
        rawCookies: String? = null
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val collected = linkedMapOf<String, Track>()
            val numericId = seedTrack.id.trim().toLongOrNull()

            // Step 1: Pull tracks from the same artist's profile (/users/{id}/tracks and /toptracks).
            // Never uses /search/tracks or title-word matching!
            var artistIdNum = seedTrack.artistId.trim().toLongOrNull()?.takeIf { it > 0L }
            if (artistIdNum == null && seedTrack.permalinkUrl.startsWith("http")) {
                val enc = URLEncoder.encode(seedTrack.permalinkUrl.trim(), "UTF-8")
                artistIdNum = fetchArtistPageJson(
                    "https://api-v2.soundcloud.com/resolve?url=$enc",
                    oauthToken,
                    rawCookies
                ).getOrNull()
                    ?.optJSONObject("user")
                    ?.optLong("id", 0L)
                    ?.takeIf { it > 0L }
            }
            if (artistIdNum != null) {
                val profileEndpoints = listOf(
                    "https://api-v2.soundcloud.com/users/$artistIdNum/toptracks?limit=$limit&linked_partitioning=1&app_locale=en",
                    "https://api-v2.soundcloud.com/users/$artistIdNum/tracks?limit=$limit&linked_partitioning=1&app_locale=en"
                )
                for (endpoint in profileEndpoints) {
                    if (collected.size >= limit) break
                    fetchCollectionPage(endpoint, oauthToken, rawCookies).onSuccess { (arr, _) ->
                        if (arr != null) {
                            parseArtistTracksWithArt(arr, null)
                                .filter { it.id != seedTrack.id && it.transcodingUrl.isNotBlank() }
                                .forEach { collected.putIfAbsent(it.id, it) }
                        }
                    }
                }
            }

            // Step 2: Supplement with SoundCloud's real /tracks/{id}/related station recommendations.
            if (numericId != null && numericId > 0L && collected.size < limit) {
                fetchCollectionPage(
                    "https://api-v2.soundcloud.com/tracks/$numericId/related?limit=$limit&linked_partitioning=1&app_locale=en",
                    oauthToken,
                    rawCookies
                ).onSuccess { (arr, _) ->
                    if (arr != null) {
                        parseArtistTracksWithArt(arr, null)
                            .filter { it.id != seedTrack.id && it.transcodingUrl.isNotBlank() }
                            .forEach { collected.putIfAbsent(it.id, it) }
                    }
                }
            }

            collected.values.toList()
        }
    }

    suspend fun fetchArtistRepostsPage(
        url: String,
        fallbackAvatar: String? = null,
        oauthToken: String? = null,
        rawCookies: String? = null
    ): Result<PagedResult<Track>> = withContext(Dispatchers.IO) {
        fetchArtistPageJson(url, oauthToken, rawCookies).map { root ->
            val arr = root.optJSONArray("collection")
            val items = if (arr != null) parseArtistTracksWithArt(arr, fallbackAvatar) else emptyList()
            PagedResult(items = items, nextHref = extractNextHref(root))
        }
    }

    data class ArtistLikesLoadResult(
        val page: PagedResult<Track>,
        val error: Throwable? = null,
        val isHidden: Boolean = false
    )

    suspend fun fetchArtistLikesPage(
        url: String,
        fallbackAvatar: String? = null,
        oauthToken: String? = null,
        rawCookies: String? = null
    ): Result<PagedResult<Track>> = withContext(Dispatchers.IO) {
        fetchArtistPageJson(url, oauthToken, rawCookies).map { root ->
            val arr = root.optJSONArray("collection")
            val items = if (arr != null) parseArtistTracksWithArt(arr, fallbackAvatar) else emptyList()
            PagedResult(items = items, nextHref = extractNextHref(root))
        }
    }

    suspend fun fetchArtistLikesWithFallbacks(
        userId: String,
        fallbackAvatar: String? = null,
        oauthToken: String? = null,
        rawCookies: String? = null
    ): ArtistLikesLoadResult = withContext(Dispatchers.IO) {
        val cleanId = userId.trim()
        if (cleanId.isEmpty()) {
            return@withContext ArtistLikesLoadResult(
                page = PagedResult(emptyList(), null),
                isHidden = false
            )
        }
        val endpoints = listOf(
            "https://api-v2.soundcloud.com/users/$cleanId/track_likes?limit=50&linked_partitioning=1&app_locale=en",
            "https://api-v2.soundcloud.com/users/$cleanId/likes?limit=50&linked_partitioning=1&app_locale=en"
        )
        var lastError: Throwable? = null
        var sawHiddenStatus = false
        for (url in endpoints) {
            val res = fetchArtistLikesPage(url, fallbackAvatar, oauthToken, rawCookies)
            val page = res.getOrNull()
            if (page != null) {
                if (page.items.isNotEmpty() || url == endpoints.last()) {
                    return@withContext ArtistLikesLoadResult(page = page)
                }
                // Empty result on first endpoint: check fallback endpoint once before concluding empty.
                continue
            }
            val err = res.exceptionOrNull()
            val msg = err?.message.orEmpty()
            val isPrivateOrMissing = Regex("""\b(403|404)\b""").containsMatchIn(msg)
            if (isPrivateOrMissing) {
                sawHiddenStatus = true
                continue
            }
            lastError = err
            if (isDnsOrOfflineError(err) || isTimeoutError(err)) {
                break
            }
        }
        if (lastError != null) {
            ArtistLikesLoadResult(page = PagedResult(emptyList(), null), error = lastError)
        } else {
            ArtistLikesLoadResult(
                page = PagedResult(emptyList(), null),
                isHidden = sawHiddenStatus
            )
        }
    }

    suspend fun fetchTrackArtwork(
        trackId: String,
        permalinkUrl: String,
        oauthToken: String? = null,
        rawCookies: String? = null
    ): String? = withContext(Dispatchers.IO) {
        val candidates = buildList {
            val numericId = trackId.trim().toLongOrNull()
            if (numericId != null && numericId > 0L) {
                add("https://api-v2.soundcloud.com/tracks/$numericId")
            }
            if (permalinkUrl.startsWith("http")) {
                val enc = URLEncoder.encode(permalinkUrl.trim(), "UTF-8")
                add("https://api-v2.soundcloud.com/resolve?url=$enc")
            }
        }
        for (url in candidates) {
            val obj = fetchArtistPageJson(url, oauthToken, rawCookies).getOrNull() ?: continue
            val rawArt = obj.optCleanString("artwork_url")
            val userArt = obj.optJSONObject("user")?.optCleanString("avatar_url").orEmpty()
            val normalized = normalizeArtwork(rawArt, userArt)
            if (normalized.isNotBlank()) return@withContext normalized
        }
        null
    }

    suspend fun fetchArtistProfile(
        artistName: String,
        trackPermalinkUrl: String = "",
        fallbackTracks: List<Track> = emptyList(),
        oauthToken: String? = null,
        rawCookies: String? = null
    ): Result<dev.amply.player.model.AmplyArtistProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val query = artistName.trim()
            if (query.isEmpty() && trackPermalinkUrl.isBlank()) {
                throw IllegalArgumentException("Не удалось определить артиста.")
            }
            val fallbackUsername = query.lowercase().replace(" ", "")
            var lastError: Throwable? = null
            var resolvedUser: JSONObject? = null

            // 1. Prefer exact user resolution from the current track's permalink URL.
            if (trackPermalinkUrl.startsWith("http")) {
                val encodedTrack = URLEncoder.encode(trackPermalinkUrl.trim(), "UTF-8")
                val resolvedRes = fetchArtistPageJson(
                    "https://api-v2.soundcloud.com/resolve?url=$encodedTrack",
                    oauthToken,
                    rawCookies
                )
                resolvedRes.onFailure { lastError = it }
                val root = resolvedRes.getOrNull()
                val user = root?.optJSONObject("user") ?: if (root?.optCleanString("kind") == "user") root else null
                if (user != null && user.optLong("id", 0L) > 0L) {
                    resolvedUser = user
                }
            }

            // 2. Fallback to user search by username / full_name.
            if (resolvedUser == null && query.isNotEmpty()) {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val usersRes = fetchArtistPageJson(
                    "https://api-v2.soundcloud.com/search/users?q=$encoded&limit=5&app_locale=en",
                    oauthToken,
                    rawCookies
                )
                usersRes.onFailure { lastError = it }
                val collection = usersRes.getOrNull()?.optJSONArray("collection")
                if (collection != null && collection.length() > 0) {
                    val q = query.lowercase()
                    resolvedUser = (0 until collection.length())
                        .mapNotNull { collection.optJSONObject(it) }
                        .maxByOrNull { obj ->
                            val u = obj.optCleanString("username").lowercase()
                            val full = obj.optCleanString("full_name").lowercase()
                            when {
                                u == q || full == q -> 100
                                u.contains(q) || q.contains(u) || full.contains(q) -> 50
                                else -> obj.optInt("followers_count", 0) / 10_000
                            }
                        }
                }
            }

            val best = resolvedUser ?: throw IllegalStateException(
                lastError?.message?.let { "Не удалось загрузить профиль SoundCloud: $it" }
                    ?: "Профиль артиста «$query» не найден в SoundCloud."
            )

            val (userId, baseProfile) = parseUserObject(best, query, fallbackUsername)
            if (userId.isBlank()) {
                throw IllegalStateException("SoundCloud не вернул ID артиста.")
            }

            val uploadsRes = fetchArtistUploadsPage(
                "https://api-v2.soundcloud.com/users/$userId/tracks?limit=50&linked_partitioning=1&app_locale=en",
                baseProfile.avatarUrl,
                oauthToken,
                rawCookies
            )
            val (playlistsPage, playlistsError) = fetchArtistPlaylistsWithFallbacks(
                userId = userId,
                expectedCount = baseProfile.playlistCount,
                fallbackAvatar = baseProfile.avatarUrl,
                oauthToken = oauthToken,
                rawCookies = rawCookies
            )
            val repostsRes = fetchArtistRepostsPage(
                "https://api-v2.soundcloud.com/stream/users/$userId/reposts?limit=50&app_locale=en",
                baseProfile.avatarUrl,
                oauthToken,
                rawCookies
            )

            val uploadsPage = uploadsRes.getOrNull()
            val repostsPage = repostsRes.getOrNull()

            val uploadsList = uploadsPage?.items.orEmpty()
            val playlistsList = playlistsPage.items
            val repostsList = repostsPage?.items.orEmpty()

            baseProfile.copy(
                trackCount = if (baseProfile.trackCount > 0) baseProfile.trackCount else uploadsList.size,
                playlistCount = if (baseProfile.playlistCount > 0) baseProfile.playlistCount else playlistsList.size,
                uploads = if (uploadsList.isNotEmpty()) uploadsList else fallbackTracks,
                playlists = playlistsList,
                reposts = repostsList,
                uploadsNextHref = uploadsPage?.nextHref,
                playlistsNextHref = playlistsPage.nextHref,
                repostsNextHref = repostsPage?.nextHref,
                uploadsError = uploadsRes.exceptionOrNull()?.message?.let { "Не удалось загрузить треки: $it" },
                playlistsError = playlistsError,
                repostsError = repostsRes.exceptionOrNull()?.message?.let { "Не удалось загрузить репосты: $it" }
            )
        }
    }

    data class PlaylistDetails(
        val id: String,
        val title: String,
        val description: String,
        val artworkUrl: String,
        val orderedTrackIds: List<String>,
        val tracks: List<Track>,
        val totalTrackCount: Int
    )

    private fun parseSingleTrackObject(obj: JSONObject, fallbackAvatar: String? = null): Track? {
        val id = obj.optLong("id", 0L)
        if (id <= 0L) return null
        val title = obj.optCleanString("title")
        if (title.isEmpty()) return null
        val userObj = obj.optJSONObject("user")
        val artist = userObj?.optCleanString("username", "Неизвестный артист")
            ?: "Неизвестный артист"
        val artistId = userObj?.optLong("id", 0L)?.takeIf { it > 0L }?.toString().orEmpty()
        val durationMs = obj.optLong("duration", 0L)
        val genre = obj.optCleanString("genre", "SoundCloud")
        val rawArt = obj.optCleanString("artwork_url")
        val userArt = userObj?.optCleanString("avatar_url").orEmpty()
        val artworkUrl = normalizeArtwork(rawArt, userArt.ifBlank { fallbackAvatar.orEmpty() })
        val permalink = obj.optCleanString("permalink_url")
        val restriction = AmplyUnavailableTrackStore.restrictionReasonFromJson(obj)
        if (restriction != null) {
            onTrackRestricted?.invoke(id.toString(), restriction)
        }
        val chosenUrl = pickPreferredTranscoding(obj.optJSONObject("media")?.optJSONArray("transcodings"))
        if (chosenUrl.isBlank()) {
            android.util.Log.w(
                "SoundCloudClient",
                "Skipped track id=$id ('$title'): no playable transcoding (restriction=${restriction?.name ?: "none"})"
            )
            return null
        }
        return Track(
            id = id.toString(),
            title = title,
            artist = artist,
            durationMs = durationMs,
            genre = genre,
            transcodingUrl = chosenUrl,
            artworkUrl = artworkUrl,
            permalinkUrl = permalink,
            isFromNetwork = true,
            artistId = artistId
        )
    }

    private fun fetchTracksArrayWithFallback(
        idsChunk: List<Long>,
        oauthToken: String?,
        rawCookies: String?
    ): org.json.JSONArray {
        val joined = idsChunk.joinToString(",")
        val rawUrl = "https://api-v2.soundcloud.com/tracks?ids=$joined"
        val body = runCatching {
            fetchStringWithClientIdRetry { cid -> appendClientIdIfMissing(rawUrl, cid) }
        }.getOrElse { publicErr ->
            if (!oauthToken.isNullOrBlank()) {
                val (code, resp) = executeAuthedGet(rawUrl, oauthToken, rawCookies)
                if (code in 200..299 && resp.isNotBlank()) resp
                else throw IllegalStateException("HTTP $code (${publicErr.message ?: "tracks batch failed"})")
            } else {
                throw publicErr
            }
        }
        return org.json.JSONArray(body)
    }

    suspend fun fetchTracksByIds(
        trackIds: List<String>,
        oauthToken: String? = null,
        rawCookies: String? = null
    ): Map<String, Track> = withContext(Dispatchers.IO) {
        val numericIds = trackIds
            .mapNotNull { it.trim().toLongOrNull() }
            .filter { it > 0L }
            .distinct()
        if (numericIds.isEmpty()) return@withContext emptyMap()
        val resolved = linkedMapOf<String, Track>()
        val chunks = numericIds.chunked(50)
        for ((chunkIdx, chunk) in chunks.withIndex()) {
            runCatching {
                val arr = fetchTracksArrayWithFallback(chunk, oauthToken, rawCookies)
                val returnedIds = mutableSetOf<String>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val idStr = obj.optLong("id", 0L).takeIf { it > 0L }?.toString() ?: continue
                    returnedIds.add(idStr)
                    parseSingleTrackObject(obj)?.let { resolved[it.id] = it }
                }
                val missingFromBatch = chunk.map { it.toString() }.filterNot { it in returnedIds }
                if (missingFromBatch.isNotEmpty()) {
                    android.util.Log.w(
                        "SoundCloudClient",
                        "Batch ${chunkIdx + 1}/${chunks.size}: ${missingFromBatch.size} IDs not returned by /tracks?ids (sample=${missingFromBatch.take(5).joinToString(",")})"
                    )
                }
            }.onFailure { err ->
                android.util.Log.w(
                    "SoundCloudClient",
                    "Failed to hydrate tracks batch ${chunkIdx + 1}/${chunks.size} (${chunk.size} IDs): ${err.message}"
                )
            }
        }
        resolved
    }

    suspend fun fetchPlaylistDetails(
        playlistId: String,
        oauthToken: String? = null,
        rawCookies: String? = null
    ): Result<PlaylistDetails> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanId = playlistId.trim()
            if (cleanId.isEmpty()) throw IllegalArgumentException("Пустой ID плейлиста.")
            val firstRoot = fetchArtistPageJson(
                "https://api-v2.soundcloud.com/playlists/$cleanId?representation=full",
                oauthToken,
                rawCookies
            ).getOrThrow()

            val title = firstRoot.optCleanString("title")
            val desc = firstRoot.optCleanString("description")
            val ownArtwork = normalizeArtwork(firstRoot.optCleanString("artwork_url"))
            val orderedIds = LinkedHashSet<String>()
            val hydratedById = linkedMapOf<String, Track>()
            val stubIds = LinkedHashSet<String>()
            val unplayableIds = LinkedHashSet<String>()

            fun processTracksArray(arr: org.json.JSONArray?) {
                if (arr == null) return
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val obj = item.optJSONObject("track") ?: item
                    val rawId = obj.optLong("id", 0L)
                    if (rawId <= 0L) continue
                    val idStr = rawId.toString()
                    orderedIds.add(idStr)
                    val objTitle = obj.optCleanString("title")
                    val transcodings = obj.optJSONObject("media")?.optJSONArray("transcodings")
                    val isCompleteObject = objTitle.isNotEmpty() && transcodings != null && transcodings.length() > 0
                    if (isCompleteObject) {
                        val parsed = parseSingleTrackObject(obj)
                        if (parsed != null) {
                            hydratedById[idStr] = parsed
                        } else {
                            unplayableIds.add(idStr)
                        }
                    } else if (idStr !in hydratedById) {
                        stubIds.add(idStr)
                    }
                }
            }

            processTracksArray(firstRoot.optJSONArray("tracks"))

            // Follow pagination if SoundCloud returns next_href for large playlists.
            var nextUrl = extractNextHref(firstRoot)
            val seenPages = mutableSetOf<String>()
            var pageCount = 0
            while (!nextUrl.isNullOrBlank() && seenPages.add(nextUrl) && pageCount < 60) {
                pageCount++
                val pageRoot = fetchArtistPageJson(nextUrl, oauthToken, rawCookies).getOrNull() ?: break
                val pageArr = pageRoot.optJSONArray("collection") ?: pageRoot.optJSONArray("tracks")
                processTracksArray(pageArr)
                nextUrl = extractNextHref(pageRoot)
            }

            val pendingStubIds = stubIds.filterNot { it in hydratedById || it in unplayableIds }
            if (pendingStubIds.isNotEmpty()) {
                val hydratedStubs = fetchTracksByIds(pendingStubIds, oauthToken, rawCookies)
                hydratedById.putAll(hydratedStubs)
            }

            val orderedTracks = orderedIds.mapNotNull { hydratedById[it] }
            val droppedIds = orderedIds.filterNot { it in hydratedById }
            val reportedCount = firstRoot.optInt("track_count", orderedIds.size).coerceAtLeast(orderedIds.size)
            val effectiveArtwork = ownArtwork.ifBlank {
                orderedTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty()
            }

            android.util.Log.i(
                "SoundCloudClient",
                "Playlist $cleanId hydrated: reported=$reportedCount, ordered=${orderedIds.size}, stubs=${pendingStubIds.size}, playable=${orderedTracks.size}, dropped=${droppedIds.size}, ownArt=${ownArtwork.isNotBlank()}"
            )
            if (droppedIds.isNotEmpty()) {
                android.util.Log.w(
                    "SoundCloudClient",
                    "Playlist $cleanId dropped ${droppedIds.size} unavailable/geo-blocked/stub tracks (sample=${droppedIds.take(8).joinToString(",")})"
                )
            }

            PlaylistDetails(
                id = cleanId,
                title = title,
                description = desc,
                artworkUrl = effectiveArtwork,
                orderedTrackIds = orderedIds.toList(),
                tracks = orderedTracks,
                totalTrackCount = reportedCount
            )
        }
    }

    suspend fun fetchPlaylistTracks(
        playlistId: String,
        oauthToken: String? = null,
        rawCookies: String? = null
    ): Result<List<Track>> = fetchPlaylistDetails(playlistId, oauthToken, rawCookies).map { it.tracks }


    /**
     * Extracts oauth_token value from raw Cookie header string (if present).
     */
    fun extractOAuthTokenFromCookies(rawCookies: String?): String? =
        dev.amply.player.auth.AmplyAuthHelper.extractTokenFromCookies(rawCookies)

    /**
     * Validates a SoundCloud OAuth token against /me.
     * Returns username/full_name on success or descriptive failure on 401/empty.
     */
    data class SoundCloudUserProfile(
        val id: Long,
        val displayName: String,
        val username: String = "",
        val fullName: String = "",
        val avatarUrl: String = "",
        val bio: String = "",
        val permalinkUrl: String = "",
        val followersCount: Int = -1,
        val trackCount: Int = -1
    )

    suspend fun fetchMeProfile(
        oauthToken: String,
        rawCookies: String? = null
    ): Result<SoundCloudUserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val token = oauthToken.trim()
            if (token.isEmpty()) {
                throw IllegalStateException("Токен сессии SoundCloud не найден. Войдите заново.")
            }
            val (code, body) = executeAuthedGet("https://api-v2.soundcloud.com/me", token, rawCookies)
            if (code == 401 || code == 403) {
                throw IllegalStateException("Сессия недействительна (HTTP $code, /me, token=ok, cookie=${if (rawCookies.isNullOrBlank()) "empty" else "ok"}). Выполните вход заново.")
            }
            if (code !in 200..299 || body.isBlank()) {
                throw IllegalStateException("Не удалось проверить профиль SoundCloud (HTTP $code, /me, token=ok, cookie=${if (rawCookies.isNullOrBlank()) "empty" else "ok"}).")
            }
            val json = JSONObject(body)
            val id = json.optLong("id", 0L)
            val rawUsername = json.optCleanString("username")
            val fullName = json.optCleanString("full_name")
            val displayName = fullName.ifBlank { rawUsername }.trim()
            if (displayName.isEmpty()) {
                throw IllegalStateException("Профиль SoundCloud вернул пустой ответ (/me).")
            }
            val avatarUrl = normalizeArtwork(json.optCleanString("avatar_url"))
            val bio = json.optCleanString("description")
            val permalinkUrl = json.optCleanString("permalink_url")
            val followersCount = if (json.has("followers_count") && !json.isNull("followers_count")) {
                json.optInt("followers_count", -1).takeIf { it >= 0 } ?: -1
            } else {
                -1
            }
            val trackCount = if (json.has("track_count") && !json.isNull("track_count")) {
                json.optInt("track_count", -1).takeIf { it >= 0 } ?: -1
            } else {
                -1
            }
            android.util.Log.i(
                "SoundCloudClient",
                "fetchMeProfile OK uid=$id user=$rawUsername full=$fullName followers=$followersCount tracks=$trackCount hasAvatar=${avatarUrl.isNotBlank()}"
            )
            SoundCloudUserProfile(
                id = id,
                displayName = displayName,
                username = rawUsername,
                fullName = fullName,
                avatarUrl = avatarUrl,
                bio = bio,
                permalinkUrl = permalinkUrl,
                followersCount = followersCount,
                trackCount = trackCount
            )
        }
    }

    suspend fun fetchMe(oauthToken: String): Result<String> =
        fetchMeProfile(oauthToken).map { it.displayName }

    private fun parseTracksFromCollection(collection: org.json.JSONArray): List<Track> =
        parseArtistTracksWithArt(collection, fallbackAvatar = null)

    private fun executeAuthedGet(url: String, token: String, cookies: String?): Pair<Int, String> {
        val clientId = runCatching { obtainClientId() }.getOrDefault("")
        val finalUrl = appendClientIdIfMissing(url, clientId)
        val builder = Request.Builder()
            .url(finalUrl)
            .header("Authorization", "OAuth $token")
            .header("User-Agent", userAgent)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .header("Origin", "https://soundcloud.com")
            .header("Referer", "https://soundcloud.com/")
        if (!cookies.isNullOrBlank()) {
            builder.header("Cookie", cookies)
        }
        client.newCall(builder.build()).execute().use { response ->
            return response.code to response.body?.string().orEmpty()
        }
    }

    private suspend fun resolveUserIdOrThrow(oauthToken: String, rawCookies: String?, providedUserId: Long): Long {
        if (providedUserId > 0L) return providedUserId
        val profile = fetchMeProfile(oauthToken, rawCookies).getOrElse { err ->
            throw IllegalStateException("Не удалось получить user_id: ${err.message}")
        }
        if (profile.id <= 0L) {
            throw IllegalStateException("SoundCloud /me не вернул числовой user_id.")
        }
        return profile.id
    }

    private fun formatDiag(endpoint: String, code: Int, token: String, rawCookies: String?, userId: Long): String {
        val path = endpoint.substringAfter("api-v2.soundcloud.com").substringBefore("?")
        val tState = if (token.isNotBlank()) "ok" else "empty"
        val cState = if (!rawCookies.isNullOrBlank()) "ok" else "empty"
        val msg = "HTTP $code [$path, uid=$userId, token=$tState, cookie=$cState]"
        runCatching { android.util.Log.w("SoundCloudClient", msg) }
        return msg
    }

    suspend fun fetchMyLikes(
        oauthToken: String,
        limit: Int = 40,
        rawCookies: String? = null,
        userId: Long = 0L
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = oauthToken.trim()
            if (token.isEmpty()) {
                throw IllegalStateException("Нет активного токена SoundCloud для синхронизации лайков.")
            }
            val uid = resolveUserIdOrThrow(token, rawCookies, userId)
            val endpoints = listOf(
                "https://api-v2.soundcloud.com/users/$uid/track_likes?limit=$limit&linked_partitioning=1",
                "https://api-v2.soundcloud.com/users/$uid/likes?limit=$limit&linked_partitioning=1",
                "https://api-v2.soundcloud.com/me/track_likes?limit=$limit&linked_partitioning=1"
            )
            var lastDiag = ""
            for (endpoint in endpoints) {
                val pages = fetchAuthedPagedCollections(endpoint, token, rawCookies, uid, maxPages = 50)
                if (pages.authFailed) {
                    throw IllegalStateException("Нет доступа к лайкам (${pages.lastDiag}). Повторите вход.")
                }
                lastDiag = pages.lastDiag
                if (pages.anySuccess) {
                    val merged = mutableListOf<Track>()
                    pages.arrays.forEach { arr -> merged.addAll(parseTracksFromCollection(arr)) }
                    return@runCatching merged.distinctBy { it.id }
                }
            }
            throw IllegalStateException("Ошибка загрузки лайков ($lastDiag).")
        }
    }

    suspend fun fetchMyPlayHistory(
        oauthToken: String,
        limit: Int = 50,
        rawCookies: String? = null,
        userId: Long = 0L
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = oauthToken.trim()
            if (token.isEmpty()) return@runCatching emptyList()
            val uid = resolveUserIdOrThrow(token, rawCookies, userId)
            val endpoint = "https://api-v2.soundcloud.com/me/play-history/tracks?limit=$limit&linked_partitioning=1"
            val pages = fetchAuthedPagedCollections(endpoint, token, rawCookies, uid, maxPages = 4)
            if (!pages.anySuccess) return@runCatching emptyList()
            val merged = mutableListOf<Track>()
            pages.arrays.forEach { arr -> merged.addAll(parseTracksFromCollection(arr)) }
            merged.distinctBy { it.id }
        }
    }

    suspend fun fetchMyPlaylists(
        oauthToken: String,
        limit: Int = 20,
        rawCookies: String? = null,
        userId: Long = 0L
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = oauthToken.trim()
            if (token.isEmpty()) throw IllegalStateException("Нет активного токена SoundCloud для плейлистов.")
            val uid = resolveUserIdOrThrow(token, rawCookies, userId)
            val endpoints = listOf(
                "https://api-v2.soundcloud.com/users/$uid/playlists_without_albums?limit=$limit",
                "https://api-v2.soundcloud.com/users/$uid/playlists?limit=$limit",
                "https://api-v2.soundcloud.com/me/playlists_without_albums?limit=$limit"
            )
            var lastDiag = ""
            for (endpoint in endpoints) {
                val (code, body) = executeAuthedGet(endpoint, token, rawCookies)
                lastDiag = formatDiag(endpoint, code, token, rawCookies, uid)
                if (code == 401 || code == 403) {
                    throw IllegalStateException("Нет доступа к плейлистам ($lastDiag).")
                }
                if (code in 200..299 && body.isNotBlank()) {
                    val collection = JSONObject(body).optJSONArray("collection") ?: return@runCatching emptyList()
                    val titles = mutableListOf<String>()
                    for (i in 0 until collection.length()) {
                        val obj = collection.optJSONObject(i) ?: continue
                        val title = obj.optString("title", "").trim()
                        if (title.isNotEmpty()) titles.add(title)
                    }
                    return@runCatching titles
                }
            }
            throw IllegalStateException("Ошибка загрузки плейлистов ($lastDiag).")
        }
    }

    private suspend fun executeAuthedRequest(
        method: String,
        url: String,
        token: String,
        cookies: String?,
        jsonBody: String? = null
    ): Pair<Int, String> {
        val clientId = runCatching { obtainClientId() }.getOrDefault("")
        val finalUrl = appendClientIdIfMissing(url, clientId)
        val bridge = writeBridge
        val isMutation = method.equals("PUT", ignoreCase = true) ||
            method.equals("POST", ignoreCase = true) ||
            method.equals("DELETE", ignoreCase = true)
        if (isMutation && bridge != null && bridge.isAttached()) {
            when (val wr = bridge.executeWrite(method, finalUrl, token, jsonBody, rawCookies = cookies)) {
                is AmplyWebViewWriteBridge.WriteResult.Success -> return wr.code to wr.body
                is AmplyWebViewWriteBridge.WriteResult.RateLimited -> {
                    val urnSuffix = wr.spamWarningUrn?.takeIf { it.isNotBlank() }?.let { " [urn=$it]" }.orEmpty()
                    throw IllegalStateException(
                        if (wr.spamWarning) "HTTP 429 spam_warning$urnSuffix: ${wr.message}" else "HTTP 429: ${wr.message}"
                    )
                }
                is AmplyWebViewWriteBridge.WriteResult.DataDomeBlocked -> {
                    throw IllegalStateException("HTTP 403 captcha-delivery: ${wr.message}")
                }
                is AmplyWebViewWriteBridge.WriteResult.AuthError -> return wr.code to wr.message
                is AmplyWebViewWriteBridge.WriteResult.Failure -> {
                    android.util.Log.w("SoundCloudClient", "WebView write bridge failed (code=${wr.code}): ${wr.message}")
                    // Do not mask bridge failures with a bare OkHttp write that DataDome will reject as 403.
                    // Only allow OkHttp fallback if the bridge page itself failed to load (code=0, page_unavailable/not ready).
                    val allowOkHttpFallback = wr.code == 0 && (
                        wr.message.contains("не успел загрузиться") ||
                            wr.message.contains("не прикреплён") ||
                            wr.message.contains("page_unavailable")
                        )
                    if (!allowOkHttpFallback) {
                        return wr.code to wr.message
                    }
                }
            }
        }
        val body = when {
            jsonBody != null -> jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType())
            method == "PUT" || method == "POST" -> "".toRequestBody(null)
            else -> null
        }
        val builder = Request.Builder()
            .url(finalUrl)
            .method(method, body)
            .header("Authorization", "OAuth $token")
            .header("User-Agent", userAgent)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .header("Origin", "https://soundcloud.com")
            .header("Referer", "https://soundcloud.com/")
        if (!cookies.isNullOrBlank()) {
            builder.header("Cookie", cookies)
        }
        client.newCall(builder.build()).execute().use { response ->
            val respBody = response.body?.string().orEmpty()
            return response.code to respBody
        }
    }

    private fun throwClassifiedWriteError(
        code: Int,
        body: String,
        diag: String,
        fallbackLabel: String
    ): Nothing {
        val lower = body.lowercase()
        when {
            code == 403 && (lower.contains("captcha-delivery") || lower.contains("datadome")) -> {
                throw IllegalStateException("HTTP 403 captcha-delivery: Защита SoundCloud временно ограничила запись ($diag).")
            }
            code == 429 || lower.contains("spam_warning") -> {
                val msg = if (lower.contains("spam_warning")) {
                    "HTTP 429 spam_warning: SoundCloud временно ограничил частоту действий ($diag)."
                } else {
                    "HTTP 429: Лимит запросов SoundCloud ($diag)."
                }
                throw IllegalStateException(msg)
            }
            code == 401 || code == 403 -> {
                throw IllegalStateException("Сессия истекла ($diag).")
            }
            else -> {
                val detail = body.trim().take(120).takeIf { it.isNotEmpty() }?.let { " — $it" }.orEmpty()
                throw IllegalStateException("$fallbackLabel ($diag$detail).")
            }
        }
    }

    private data class AuthedPagedResult(
        val arrays: List<org.json.JSONArray>,
        val anySuccess: Boolean,
        val authFailed: Boolean,
        val lastDiag: String
    )

    private fun fetchAuthedPagedCollections(
        initialUrl: String,
        token: String,
        rawCookies: String?,
        uid: Long,
        maxPages: Int
    ): AuthedPagedResult {
        val arrays = mutableListOf<org.json.JSONArray>()
        val seenUrls = mutableSetOf<String>()
        var nextUrl: String? = initialUrl
        var page = 0
        var anySuccess = false
        var lastDiag = ""
        while (!nextUrl.isNullOrBlank() && seenUrls.add(nextUrl) && page < maxPages) {
            page++
            var code = 0
            var body = ""
            for (retry in 0..2) {
                val res = executeAuthedGet(nextUrl, token, rawCookies)
                code = res.first
                body = res.second
                if (code == 429 || code == 502 || code == 503 || code == 504) {
                    if (retry < 2) {
                        val backoff = if (code == 429) (retry + 1) * 1_200L else (retry + 1) * 800L
                        try {
                            Thread.sleep(backoff)
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                            break
                        }
                        continue
                    }
                }
                break
            }
            lastDiag = formatDiag(nextUrl, code, token, rawCookies, uid)
            if (code == 401 || code == 403) {
                return if (anySuccess) {
                    AuthedPagedResult(arrays, anySuccess = true, authFailed = false, lastDiag = lastDiag)
                } else {
                    AuthedPagedResult(emptyList(), anySuccess = false, authFailed = true, lastDiag = lastDiag)
                }
            }
            if (code !in 200..299 || body.isBlank()) break
            val root = runCatching { JSONObject(body) }.getOrNull() ?: break
            anySuccess = true
            root.optJSONArray("collection")?.let(arrays::add)
            nextUrl = extractNextHref(root)
        }
        return AuthedPagedResult(arrays, anySuccess = anySuccess, authFailed = false, lastDiag = lastDiag)
    }

    data class SyncedPlaylistSummary(
        val id: String,
        val title: String,
        val description: String,
        val trackIds: List<String>,
        val artworkUrl: String = "",
        val trackCount: Int = 0
    )

    suspend fun setTrackLiked(
        trackId: String,
        liked: Boolean,
        oauthToken: String,
        rawCookies: String? = null,
        userId: Long = 0L
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = oauthToken.trim()
            val numericTrackId = trackId.trim().toLongOrNull()
                ?: throw IllegalArgumentException("Локальный трек не имеет SoundCloud ID.")
            if (token.isEmpty()) {
                throw IllegalStateException("Нет активного токена SoundCloud.")
            }
            val uid = resolveUserIdOrThrow(token, rawCookies, userId)
            val method = if (liked) "PUT" else "DELETE"
            val endpoints = listOf(
                "https://api-v2.soundcloud.com/users/$uid/track_likes/$numericTrackId",
                "https://api-v2.soundcloud.com/me/likes/tracks/$numericTrackId"
            )
            var lastDiag = ""
            var lastCode = 0
            var lastBody = ""
            for (endpoint in endpoints) {
                val (code, respBody) = executeAuthedRequest(method, endpoint, token, rawCookies)
                lastCode = code
                lastBody = respBody
                lastDiag = formatDiag(endpoint, code, token, rawCookies, uid)
                if (code in 200..299 || (!liked && code == 404)) {
                    return@runCatching
                }
                val lower = respBody.lowercase()
                if (code == 401 || code == 403 || code == 429 || lower.contains("spam_warning")) {
                    throwClassifiedWriteError(code, respBody, lastDiag, "Не удалось обновить лайк")
                }
            }
            throwClassifiedWriteError(lastCode, lastBody, lastDiag, "Не удалось обновить лайк")
        }
    }

    suspend fun fetchMyPlaylistsDetailed(
        oauthToken: String,
        limit: Int = 30,
        rawCookies: String? = null,
        userId: Long = 0L
    ): Result<List<SyncedPlaylistSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = oauthToken.trim()
            if (token.isEmpty()) throw IllegalStateException("Нет активного токена SoundCloud для плейлистов.")
            val uid = resolveUserIdOrThrow(token, rawCookies, userId)
            val endpoints = listOf(
                "https://api-v2.soundcloud.com/users/$uid/playlists_without_albums?limit=$limit&linked_partitioning=1",
                "https://api-v2.soundcloud.com/users/$uid/playlists?limit=$limit&linked_partitioning=1",
                "https://api-v2.soundcloud.com/me/playlists_without_albums?limit=$limit&linked_partitioning=1"
            )
            var lastDiag = ""
            for (endpoint in endpoints) {
                val pages = fetchAuthedPagedCollections(endpoint, token, rawCookies, uid, maxPages = 30)
                if (pages.authFailed) {
                    throw IllegalStateException("Нет доступа к плейлистам (${pages.lastDiag}).")
                }
                lastDiag = pages.lastDiag
                if (pages.anySuccess) {
                    val result = linkedMapOf<String, SyncedPlaylistSummary>()
                    pages.arrays.forEach { collection ->
                        for (i in 0 until collection.length()) {
                            val obj = collection.optJSONObject(i) ?: continue
                            val pid = obj.optLong("id", 0L).takeIf { it > 0L }?.toString() ?: continue
                            val title = obj.optCleanString("title")
                            if (title.isEmpty()) continue
                            val desc = obj.optCleanString("description")
                            val trackIds = mutableListOf<String>()
                            var firstTrackArt: String? = null
                            obj.optJSONArray("tracks")?.let { tArr ->
                                for (j in 0 until tArr.length()) {
                                    val tObj = tArr.optJSONObject(j) ?: continue
                                    val tId = tObj.optLong("id", 0L)
                                    if (tId > 0L) trackIds.add(tId.toString())
                                    if (firstTrackArt == null) {
                                        firstTrackArt = tObj.optCleanString("artwork_url").takeIf { it.isNotBlank() }
                                    }
                                }
                            }
                            // Strictly prefer the playlist's own artwork_url; fall back to first track art only when missing.
                            val ownArt = obj.optCleanString("artwork_url")
                            val resolvedArt = normalizeArtwork(ownArt, firstTrackArt)
                            val count = obj.optInt("track_count", trackIds.size).coerceAtLeast(trackIds.size)
                            result.putIfAbsent(
                                pid,
                                SyncedPlaylistSummary(
                                    id = pid,
                                    title = title,
                                    description = desc,
                                    trackIds = trackIds,
                                    artworkUrl = resolvedArt,
                                    trackCount = count
                                )
                            )
                        }
                    }
                    return@runCatching result.values.toList()
                }
            }
            throw IllegalStateException("Ошибка загрузки плейлистов ($lastDiag).")
        }
    }

    suspend fun fetchMyAlbums(
        oauthToken: String,
        limit: Int = 30,
        rawCookies: String? = null,
        userId: Long = 0L
    ): Result<List<dev.amply.player.model.SoundCloudAlbumSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = oauthToken.trim()
            if (token.isEmpty()) throw IllegalStateException("Нет активного токена SoundCloud для альбомов.")
            val uid = resolveUserIdOrThrow(token, rawCookies, userId)
            val endpoints = listOf(
                Triple("https://api-v2.soundcloud.com/users/$uid/albums?limit=$limit&linked_partitioning=1", false, false),
                Triple("https://api-v2.soundcloud.com/users/$uid/playlists?limit=$limit&linked_partitioning=1", true, false),
                Triple("https://api-v2.soundcloud.com/users/$uid/playlist_likes?limit=$limit&linked_partitioning=1", true, true)
            )
            val merged = linkedMapOf<String, dev.amply.player.model.SoundCloudAlbumSummary>()
            var anySuccess = false
            var lastDiag = ""
            for ((endpoint, filterAlbumsOnly, unwrapEmbeddedPlaylist) in endpoints) {
                val pages = fetchAuthedPagedCollections(endpoint, token, rawCookies, uid, maxPages = 30)
                if (pages.authFailed) {
                    throw IllegalStateException("Нет доступа к альбомам (${pages.lastDiag}).")
                }
                lastDiag = pages.lastDiag
                if (pages.anySuccess) {
                    anySuccess = true
                    pages.arrays.forEach { collection ->
                        for (i in 0 until collection.length()) {
                            val item = collection.optJSONObject(i) ?: continue
                            val obj = if (unwrapEmbeddedPlaylist) item.optJSONObject("playlist") ?: continue else item
                            val isAlbum = obj.optBoolean("is_album", false) ||
                                obj.optCleanString("set_type").equals("album", ignoreCase = true) ||
                                obj.optCleanString("kind").equals("album", ignoreCase = true)
                            if (filterAlbumsOnly && !isAlbum) continue
                            val id = obj.optLong("id", 0L).takeIf { it > 0L }?.toString() ?: continue
                            val title = obj.optCleanString("title")
                            if (title.isEmpty()) continue
                            val artist = obj.optJSONObject("user")?.optCleanString("username").orEmpty()
                            val desc = obj.optCleanString("description")
                            val firstTrackArt = obj.optJSONArray("tracks")?.let { arr ->
                                (0 until arr.length()).firstNotNullOfOrNull { idx ->
                                    arr.optJSONObject(idx)?.optCleanString("artwork_url")?.takeIf { it.isNotBlank() }
                                }
                            }
                            val ownerArt = obj.optJSONObject("user")?.optCleanString("avatar_url")
                            val art = normalizeArtwork(
                                obj.optCleanString("artwork_url"),
                                firstTrackArt ?: ownerArt
                            )
                            val trackIds = mutableListOf<String>()
                            obj.optJSONArray("tracks")?.let { tArr ->
                                for (j in 0 until tArr.length()) {
                                    val tId = tArr.optJSONObject(j)?.optLong("id", 0L) ?: 0L
                                    if (tId > 0L) trackIds.add(tId.toString())
                                }
                            }
                            val count = obj.optInt("track_count", trackIds.size).coerceAtLeast(trackIds.size)
                            merged.putIfAbsent(
                                id,
                                dev.amply.player.model.SoundCloudAlbumSummary(
                                    id = id,
                                    title = title,
                                    artist = artist,
                                    artworkUrl = art,
                                    trackCount = count,
                                    trackIds = trackIds,
                                    description = desc
                                )
                            )
                        }
                    }
                }
            }
            if (!anySuccess) {
                throw IllegalStateException("Ошибка загрузки альбомов ($lastDiag).")
            }
            merged.values.toList()
        }
    }

    suspend fun fetchMyUploads(
        oauthToken: String,
        limit: Int = 50,
        rawCookies: String? = null,
        userId: Long = 0L
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = oauthToken.trim()
            if (token.isEmpty()) throw IllegalStateException("Нет активного токена SoundCloud для загрузок.")
            val uid = resolveUserIdOrThrow(token, rawCookies, userId)
            val endpoints = listOf(
                "https://api-v2.soundcloud.com/users/$uid/tracks?limit=$limit&linked_partitioning=1",
                "https://api-v2.soundcloud.com/me/tracks?limit=$limit&linked_partitioning=1"
            )
            var lastDiag = ""
            for (endpoint in endpoints) {
                val pages = fetchAuthedPagedCollections(endpoint, token, rawCookies, uid, maxPages = 30)
                if (pages.authFailed) {
                    throw IllegalStateException("Нет доступа к загрузкам (${pages.lastDiag}).")
                }
                lastDiag = pages.lastDiag
                if (pages.anySuccess) {
                    val out = mutableListOf<Track>()
                    pages.arrays.forEach { arr -> out.addAll(parseTracksFromCollection(arr)) }
                    return@runCatching out.distinctBy { it.id }
                }
            }
            throw IllegalStateException("Ошибка загрузки треков пользователя ($lastDiag).")
        }
    }

    suspend fun fetchMyFollowingsDetailed(
        oauthToken: String,
        limit: Int = 30,
        rawCookies: String? = null,
        userId: Long = 0L
    ): Result<List<ArtistSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = oauthToken.trim()
            if (token.isEmpty()) throw IllegalStateException("Нет активного токена SoundCloud для подписок.")
            val uid = resolveUserIdOrThrow(token, rawCookies, userId)
            val endpoints = listOf(
                "https://api-v2.soundcloud.com/users/$uid/followings?limit=$limit&linked_partitioning=1",
                "https://api-v2.soundcloud.com/me/followings?limit=$limit&linked_partitioning=1"
            )
            var lastDiag = ""
            for (endpoint in endpoints) {
                val pages = fetchAuthedPagedCollections(endpoint, token, rawCookies, uid, maxPages = 30)
                if (pages.authFailed) {
                    throw IllegalStateException("Нет доступа к подпискам (${pages.lastDiag}).")
                }
                lastDiag = pages.lastDiag
                if (pages.anySuccess) {
                    val summaries = linkedMapOf<String, ArtistSummary>()
                    pages.arrays.forEach { collection ->
                        for (i in 0 until collection.length()) {
                            val obj = collection.optJSONObject(i) ?: continue
                            val name = obj.optCleanString("username")
                            if (name.isEmpty()) continue
                            val id = obj.optLong("id", 0L).takeIf { it > 0L }?.toString()
                            val avatar = normalizeArtwork(obj.optCleanString("avatar_url")).takeIf { it.isNotBlank() }
                            val followers = obj.optInt("followers_count", -1).takeIf { it > 0 }
                            val key = id ?: name.lowercase()
                            summaries.putIfAbsent(
                                key,
                                ArtistSummary(
                                    id = id,
                                    name = name,
                                    avatarUrl = avatar,
                                    followersCount = followers
                                )
                            )
                        }
                    }
                    return@runCatching summaries.values.toList()
                }
            }
            throw IllegalStateException("Ошибка загрузки подписок ($lastDiag).")
        }
    }

    suspend fun fetchMyFollowings(
        oauthToken: String,
        limit: Int = 30,
        rawCookies: String? = null,
        userId: Long = 0L
    ): Result<List<String>> =
        fetchMyFollowingsDetailed(oauthToken, limit, rawCookies, userId)
            .map { list -> list.mapNotNull { it.name?.takeIf { n -> n.isNotBlank() } } }

    data class ArtistSummary(
        val id: String? = null,
        val name: String? = null,
        val avatarUrl: String?,
        val followersCount: Int?
    )

    suspend fun fetchArtistSummary(
        artistName: String,
        artistId: String = "",
        oauthToken: String? = null,
        rawCookies: String? = null
    ): ArtistSummary? = withContext(Dispatchers.IO) {
        val numericId = artistId.trim().toLongOrNull()
        if (numericId != null && numericId > 0L) {
            val exactObj = fetchArtistPageJson(
                "https://api-v2.soundcloud.com/users/$numericId",
                oauthToken,
                rawCookies
            ).getOrNull()
            if (exactObj != null && exactObj.optLong("id", 0L) > 0L) {
                val id = exactObj.optLong("id", 0L).takeIf { it > 0L }?.toString()
                val name = exactObj.optCleanString("username").ifBlank { artistName.trim() }.takeIf { it.isNotBlank() }
                val avatar = normalizeArtwork(exactObj.optCleanString("avatar_url")).takeIf { it.isNotBlank() }
                val followers = exactObj.optInt("followers_count", -1).takeIf { it > 0 }
                return@withContext ArtistSummary(
                    id = id,
                    name = name,
                    avatarUrl = avatar,
                    followersCount = followers
                )
            }
        }
        val query = artistName.trim()
        if (query.isEmpty()) return@withContext null
        val encoded = URLEncoder.encode(query, "UTF-8")
        val arr = fetchCollectionPage(
            "https://api-v2.soundcloud.com/search/users?q=$encoded&limit=5&app_locale=en",
            oauthToken,
            rawCookies
        ).getOrNull()?.first ?: return@withContext null
        val q = query.lowercase()
        val best = (0 until arr.length())
            .mapNotNull { arr.optJSONObject(it) }
            .maxByOrNull { obj ->
                val u = obj.optCleanString("username").lowercase()
                val full = obj.optCleanString("full_name").lowercase()
                when {
                    u == q || full == q -> 100
                    u.contains(q) || q.contains(u) || full.contains(q) -> 50
                    else -> obj.optInt("followers_count", 0) / 10_000
                }
            } ?: return@withContext null
        val id = best.optLong("id", 0L).takeIf { it > 0L }?.toString()
        val name = best.optCleanString("username").ifBlank { query }.takeIf { it.isNotBlank() }
        val avatar = normalizeArtwork(best.optCleanString("avatar_url")).takeIf { it.isNotBlank() }
        val followers = best.optInt("followers_count", -1).takeIf { it > 0 }
        ArtistSummary(id = id, name = name, avatarUrl = avatar, followersCount = followers)
    }

    companion object {
        fun isTimeoutError(err: Throwable?): Boolean {
            var cur = err
            var depth = 0
            while (cur != null && depth < 8) {
                if (cur is SocketTimeoutException) return true
                val msg = cur.message?.lowercase().orEmpty()
                if (msg.contains("timeout") || msg.contains("timed out")) return true
                cur = cur.cause
                depth++
            }
            return false
        }

        fun isDnsOrOfflineError(err: Throwable?): Boolean {
            var cur = err
            var depth = 0
            while (cur != null && depth < 8) {
                if (cur is UnknownHostException || cur is ConnectException) {
                    return true
                }
                val msg = cur.message?.lowercase().orEmpty()
                if (
                    msg.contains("unable to resolve host") ||
                    msg.contains("no address associated with hostname") ||
                    msg.contains("network is unreachable") ||
                    msg.contains("failed to connect") ||
                    msg.contains("connection reset") ||
                    msg.contains("software caused connection abort") ||
                    msg.contains("unexpected end of stream")
                ) {
                    return true
                }
                cur = cur.cause
                depth++
            }
            return false
        }

        fun isDnsOrOfflineMessage(message: String?): Boolean {
            val msg = message?.lowercase().orEmpty()
            if (msg.isEmpty()) return false
            return msg.contains("unable to resolve host") ||
                msg.contains("no address associated with hostname") ||
                msg.contains("network is unreachable") ||
                msg.contains("failed to connect") ||
                msg.contains("connection reset") ||
                msg.contains("timed out")
        }
    }
}
