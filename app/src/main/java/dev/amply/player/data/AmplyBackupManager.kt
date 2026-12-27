package dev.amply.player.data

import android.util.Log
import org.json.JSONObject
import java.io.File

/**
 * Atomic JSON auto-backup manager protecting non-empty backups from accidental empty overwrites
 * and performing catch-up recovery on startup if the primary state file is corrupt or missing.
 */
class AmplyBackupManager(
    private val primaryFile: File,
    private val backupFile: File = File(primaryFile.parentFile, "amply_state_backup.json")
) {
    @Volatile
    private var cachedBackupScore: Int = Int.MIN_VALUE

    /**
     * Reads [primaryFile] once on startup. Only touches/reads [backupFile] if primary is
     * missing, empty, corrupt, or contains zero user items while backup holds valid data.
     */
    fun loadPrimaryOrRecover(): String? = runCatching {
        val primaryText = if (primaryFile.exists() && primaryFile.length() >= 2L) {
            runCatching { primaryFile.readText() }.getOrNull()
        } else {
            null
        }
        val primaryScore = primaryText?.let(::scoreJsonString) ?: -1
        if (primaryScore > 0) {
            return@runCatching primaryText
        }

        val backupText = if (backupFile.exists() && backupFile.length() >= 2L) {
            runCatching { backupFile.readText() }.getOrNull()
        } else {
            null
        }
        val backupScore = backupText?.let(::scoreJsonString) ?: -1
        cachedBackupScore = backupScore
        if (backupScore > 0) {
            Log.w(TAG, "Recovering primary state from backup (primary=$primaryScore, backup=$backupScore)")
            val tmp = File(primaryFile.parentFile, "${primaryFile.name}.tmp")
            backupFile.copyTo(tmp, overwrite = true)
            if (primaryFile.exists()) primaryFile.delete()
            if (!tmp.renameTo(primaryFile)) {
                tmp.copyTo(primaryFile, overwrite = true)
                tmp.delete()
            }
            return@runCatching backupText
        }
        primaryText
    }.getOrNull()

    /**
     * Writes the serialized state JSON atomically to [primaryFile], and updates [backupFile] only
     * if doing so will NOT overwrite a richer non-empty backup with an empty snapshot.
     * Passing [precomputedScore] avoids re-parsing the full JSON payload on every save.
     */
    fun writeAtomicWithBackup(jsonText: String, precomputedScore: Int? = null) {
        val newScore = precomputedScore ?: scoreJsonString(jsonText)
        val parent = primaryFile.parentFile
        val tmpPrimary = File(parent, "${primaryFile.name}.tmp")
        tmpPrimary.writeText(jsonText)
        if (primaryFile.exists()) primaryFile.delete()
        if (!tmpPrimary.renameTo(primaryFile)) {
            tmpPrimary.copyTo(primaryFile, overwrite = true)
            tmpPrimary.delete()
        }

        val existingBackupScore = if (cachedBackupScore != Int.MIN_VALUE) {
            cachedBackupScore
        } else {
            scoreJsonFile(backupFile).also { cachedBackupScore = it }
        }
        if (newScore > 0 || existingBackupScore <= 0) {
            val tmpBackup = File(parent, "${backupFile.name}.tmp")
            tmpBackup.writeText(jsonText)
            if (backupFile.exists()) backupFile.delete()
            if (!tmpBackup.renameTo(backupFile)) {
                tmpBackup.copyTo(backupFile, overwrite = true)
                tmpBackup.delete()
            }
            cachedBackupScore = newScore
        } else {
            Log.w(TAG, "Protected non-empty backup ($existingBackupScore items) from empty overwrite")
        }
    }

    private fun scoreJsonFile(file: File): Int {
        if (!file.exists() || file.length() < 2L) return -1
        return runCatching { scoreJsonString(file.readText()) }.getOrDefault(-1)
    }

    private fun scoreJsonString(raw: String): Int = runCatching {
        val root = JSONObject(raw)
        val tracks = root.optJSONArray("allKnownTracks")?.length() ?: 0
        val favs = root.optJSONArray("favoriteTrackIds")?.length() ?: 0
        val albums = root.optJSONArray("albums")?.length() ?: 0
        val history = root.optJSONArray("playHistory")?.length() ?: 0
        val following = root.optJSONArray("followingArtists")?.length() ?: 0
        val downloads = root.optJSONArray("downloadedTrackIds")?.length() ?: 0
        tracks + favs + albums + history + following + downloads
    }.getOrDefault(-1)

    companion object {
        private const val TAG = "AmplyBackupManager"
    }
}
