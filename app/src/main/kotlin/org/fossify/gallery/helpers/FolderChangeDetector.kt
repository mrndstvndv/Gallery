package org.fossify.gallery.helpers

import android.annotation.SuppressLint
import android.content.Context
import android.provider.MediaStore
import android.provider.MediaStore.Files
import android.provider.MediaStore.MediaColumns
import org.fossify.commons.extensions.internalStoragePath
import org.fossify.commons.helpers.FAVORITES
import org.fossify.commons.helpers.isRPlus
import org.fossify.gallery.extensions.config
import org.fossify.gallery.extensions.getFavoritePaths
import java.io.File

/** Remembers a big folder's last scan state so rescans can be skipped when unchanged. Background thread only. */
class FolderChangeDetector(private val context: Context, private val path: String) {
    companion object {
        // scanning smaller folders is cheap, just do it every time
        private const val MIN_ITEM_COUNT = 500
    }

    data class State(val folder: String, val generation: Long)

    private val config = context.config

    /** Returns null if changes cannot be detected reliably. Has to be called before the scan starts. */
    @SuppressLint("NewApi")
    fun getCurrentState(): State? {
        val isRegularFolder = path.startsWith("${context.internalStoragePath}/") &&
            path != FAVORITES && path != RECYCLE_BIN
        // portraits are stored in subfolders, changes there do not affect the parent
        if (!isRPlus() || !isRegularFolder || config.filterMedia and TYPE_PORTRAITS != 0) {
            return null
        }

        return try {
            val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
            val folder = listOf(
                File(path).lastModified(), // covers added, removed and renamed files
                MediaStore.getVersion(context, volume),
                config.filterMedia,
                config.shouldShowHidden,
                config.fileLoadingPriority,
                config.showThumbnailVideoDuration,
                config.getFolderSorting(path),
                config.getFolderGrouping(path),
                context.getFavoritePaths().sorted().hashCode()
            ).joinToString("|")
            State(folder, MediaStore.getGeneration(context, volume))
        } catch (ignored: Exception) {
            null
        }
    }

    fun isUnchanged(state: State?, itemCount: Int? = null): Boolean {
        val saved = config.getFolderScanState(path)
        if (state == null || saved.isEmpty()) {
            return false
        }

        val generation = saved.substringBefore('|').toLongOrNull() ?: return false
        val rest = saved.substringAfter('|', "")
        val count = rest.substringBefore('|')
        val folder = rest.substringAfter('|', "")
        return folder == state.folder
            && (itemCount == null || count == itemCount.toString())
            && (generation == state.generation || !hasModifiedFiles(generation))
    }

    fun saveState(state: State, itemCount: Int) {
        if (itemCount >= MIN_ITEM_COUNT) {
            config.saveFolderScanState(path, "${state.generation}|$itemCount|${state.folder}")
        } else if (config.getFolderScanState(path).isNotEmpty()) {
            config.removeFolderScanState(path)
        }
    }

    // covers files edited in place
    @SuppressLint("NewApi")
    private fun hasModifiedFiles(sinceGeneration: Long): Boolean {
        return try {
            context.contentResolver.query(
                Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                arrayOf(MediaColumns._ID),
                "${MediaColumns.GENERATION_MODIFIED} > ? AND ${MediaColumns.DATA} LIKE ?",
                arrayOf(sinceGeneration.toString(), "$path/%"),
                null
            )?.use { it.moveToFirst() } ?: true
        } catch (ignored: Exception) {
            true
        }
    }
}
