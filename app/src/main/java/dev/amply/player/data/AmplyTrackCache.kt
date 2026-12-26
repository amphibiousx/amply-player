package dev.amply.player.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Atomic disk cache for audio tracks:
 * - Per-trackId Mutex preventing duplicate concurrent writes (with conditional `locks.remove(key, lock)`).
 * - Writes to `<id>.tmp`, validates audio header bytes (explicitly rejecting `#EXTM3U`/HTML/JSON),
 *   then atomically renames into place.
 * - Cleans up stale `.tmp` files and prunes oldest entries past [maxBytes].
 */
class AmplyTrackCache(
    context: Context,
    private val maxBytes: Long = DEFAULT_MAX_BYTES
) {
    private val cacheDir = File(context.filesDir, "track_cache").apply {
        if (!exists()) mkdirs()
    }
    private val locks = ConcurrentHashMap<String, Mutex>()

    init {
        cleanupStaleTmpFiles()
    }

    private fun safeKey(trackId: String): String =
        trackId.trim().replace(Regex("""[^a-zA-Z0-9_\-]"""), "_").take(80).ifEmpty { "unknown" }

    fun getCachedFile(trackId: String): File? {
        val file = File(cacheDir, "${safeKey(trackId)}.mp3")
        if (!file.exists() || file.length() < MIN_AUDIO_BYTES) return null
        return if (hasValidAudioHeader(file)) {
            file
        } else {
            runCatching { file.delete() }
            null
        }
    }

    suspend fun writeAtomic(trackId: String, input: InputStream): Result<File> =
        withContext(Dispatchers.IO) {
            val key = safeKey(trackId)
            val lock = locks.getOrPut(key) { Mutex() }
            try {
                lock.withLock {
                    runCatching {
                        val target = File(cacheDir, "$key.mp3")
                        val temp = File(cacheDir, "$key.tmp")
                        if (temp.exists()) temp.delete()

                        try {
                            FileOutputStream(temp).use { out ->
                                input.copyTo(out)
                                out.fd.sync()
                            }
                            if (temp.length() < MIN_AUDIO_BYTES || !hasValidAudioHeader(temp)) {
                                throw IllegalStateException("Загруженный файл повреждён или не является аудиопотоком")
                            }
                            if (target.exists()) target.delete()
                            if (!temp.renameTo(target)) {
                                temp.copyTo(target, overwrite = true)
                                temp.delete()
                            }
                            pruneIfNeeded()
                            target
                        } catch (err: Exception) {
                            runCatching { temp.delete() }
                            throw err
                        }
                    }
                }
            } finally {
                // Conditional removal avoids evicting a newer Mutex created concurrently.
                locks.remove(key, lock)
            }
        }

    fun clear(trackId: String) {
        val key = safeKey(trackId)
        runCatching { File(cacheDir, "$key.mp3").delete() }
        runCatching { File(cacheDir, "$key.tmp").delete() }
    }

    private fun cleanupStaleTmpFiles() {
        runCatching {
            val cutoff = System.currentTimeMillis() - STALE_TMP_MS
            cacheDir.listFiles { f -> f.isFile && f.extension == "tmp" && f.lastModified() < cutoff }
                ?.forEach { it.delete() }
        }
    }

    private fun pruneIfNeeded() {
        runCatching {
            val files = cacheDir.listFiles { f -> f.isFile && f.extension == "mp3" } ?: return
            var total = files.sumOf { it.length() }
            if (total <= maxBytes) return
            files.sortedBy { it.lastModified() }.forEach { f ->
                if (total <= maxBytes) return
                val len = f.length()
                if (f.delete()) {
                    total -= len
                }
            }
        }
    }

    private fun hasValidAudioHeader(file: File): Boolean = runCatching {
        val header = ByteArray(16)
        val read = FileInputStream(file).use { it.read(header) }
        if (read < 4) return false

        // Reject HLS manifests and HTML/JSON error pages explicitly.
        val prefix = String(header, 0, read, Charsets.US_ASCII).trimStart()
        if (prefix.startsWith("#EXTM3U") || prefix.startsWith("<") || prefix.startsWith("{") || prefix.startsWith("[")) {
            return false
        }

        val b0 = header[0].toInt() and 0xFF
        val b1 = header[1].toInt() and 0xFF
        val b2 = header[2].toInt() and 0xFF
        val b3 = header[3].toInt() and 0xFF

        // ID3v2 tag (MP3)
        if (b0 == 'I'.code && b1 == 'D'.code && b2 == '3'.code) return true
        // MPEG Audio frame sync (11 set bits)
        if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) return true
        // Ogg container
        if (b0 == 'O'.code && b1 == 'g'.code && b2 == 'g'.code && b3 == 'S'.code) return true
        // FLAC
        if (b0 == 'f'.code && b1 == 'L'.code && b2 == 'a'.code && b3 == 'C'.code) return true
        // RIFF/WAV
        if (b0 == 'R'.code && b1 == 'I'.code && b2 == 'F'.code && b3 == 'F'.code) return true
        // MP4/M4A ftyp box at offset 4
        if (read >= 8 &&
            header[4].toInt() == 'f'.code &&
            header[5].toInt() == 't'.code &&
            header[6].toInt() == 'y'.code &&
            header[7].toInt() == 'p'.code
        ) return true
        false
    }.getOrDefault(false)

    companion object {
        private const val MIN_AUDIO_BYTES = 1024L
        private const val STALE_TMP_MS = 60L * 60L * 1000L
        private const val DEFAULT_MAX_BYTES = 250L * 1024L * 1024L
    }
}
