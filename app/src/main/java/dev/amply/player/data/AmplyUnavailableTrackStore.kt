package dev.amply.player.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

enum class AmplyUnavailableReason {
    DELETED,
    DRM,
    PREVIEW
}

/**
 * TTL-backed registry of temporarily unavailable tracks (deleted, DRM-locked, preview-only, geo-blocked).
 * Prevents queues and auto-mix from repeatedly hitting dead or restricted tracks.
 */
class AmplyUnavailableTrackStore(context: Context) {

    data class Entry(
        val reason: String,
        val kind: AmplyUnavailableReason,
        val expiresAtMs: Long
    )

    private val file = File(context.filesDir, "unavailable_tracks.json")
    private val entries = ConcurrentHashMap<String, Entry>()

    init {
        loadFromDisk()
    }

    fun markUnavailable(
        trackId: String,
        reason: String,
        ttlMs: Long = DEFAULT_TTL_MS,
        kind: AmplyUnavailableReason = AmplyUnavailableReason.DELETED
    ) {
        val cleanId = trackId.trim()
        if (cleanId.isEmpty()) return
        val expires = System.currentTimeMillis() + ttlMs.coerceAtLeast(60_000L)
        entries[cleanId] = Entry(reason.take(160), kind, expires)
        persistToDisk()
    }

    fun isUnavailable(trackId: String): Boolean {
        val cleanId = trackId.trim()
        val entry = entries[cleanId] ?: return false
        if (System.currentTimeMillis() >= entry.expiresAtMs) {
            entries.remove(cleanId)
            persistToDisk()
            return false
        }
        return true
    }

    fun reasonFor(trackId: String): String? =
        if (isUnavailable(trackId)) entries[trackId.trim()]?.reason else null

    fun kindFor(trackId: String): AmplyUnavailableReason? =
        if (isUnavailable(trackId)) entries[trackId.trim()]?.kind else null

    fun clear(trackId: String) {
        if (entries.remove(trackId.trim()) != null) {
            persistToDisk()
        }
    }

    fun clearAll() {
        entries.clear()
        persistToDisk()
    }

    private fun loadFromDisk() {
        if (!file.exists()) return
        runCatching {
            val now = System.currentTimeMillis()
            val root = JSONObject(file.readText())
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = root.optJSONObject(id) ?: continue
                val expires = obj.optLong("expiresAtMs", 0L)
                if (expires > now) {
                    val kind = runCatching {
                        AmplyUnavailableReason.valueOf(obj.optString("kind", "DELETED"))
                    }.getOrDefault(AmplyUnavailableReason.DELETED)
                    entries[id] = Entry(obj.optString("reason", ""), kind, expires)
                }
            }
        }
    }

    private fun persistToDisk() {
        runCatching {
            val now = System.currentTimeMillis()
            val root = JSONObject()
            entries.forEach { (id, entry) ->
                if (entry.expiresAtMs > now) {
                    root.put(
                        id,
                        JSONObject()
                            .put("reason", entry.reason)
                            .put("kind", entry.kind.name)
                            .put("expiresAtMs", entry.expiresAtMs)
                    )
                }
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(root.toString())
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    companion object {
        const val DEFAULT_TTL_MS = 6L * 60L * 60L * 1000L // 6 hours
        const val PERMANENT_TTL_MS = 24L * 60L * 60L * 1000L // 24 hours (404 / DRM / geo-blocked)

        fun restrictionReasonFromJson(trackJson: JSONObject): AmplyUnavailableReason? {
            val policy = trackJson.optString("policy", "").trim()
            if (policy.equals("SNIP", ignoreCase = true)) return AmplyUnavailableReason.PREVIEW
            if (policy.equals("BLOCK", ignoreCase = true)) return AmplyUnavailableReason.DRM

            val transcodings = trackJson.optJSONObject("media")?.optJSONArray("transcodings") ?: return null
            if (transcodings.length() == 0) return null

            var hasEncrypted = false
            var allSnipped = true
            for (i in 0 until transcodings.length()) {
                val t = transcodings.optJSONObject(i) ?: continue
                val protocol = t.optJSONObject("format")?.optString("protocol", "").orEmpty()
                if (protocol.contains("encrypted", ignoreCase = true)) {
                    hasEncrypted = true
                }
                val isSnipped = t.optBoolean("snipped", false) ||
                    t.optString("url", "").contains("/preview/", ignoreCase = true)
                if (!isSnipped) allSnipped = false
            }
            return when {
                hasEncrypted -> AmplyUnavailableReason.DRM
                allSnipped -> AmplyUnavailableReason.PREVIEW
                else -> null
            }
        }
    }
}
