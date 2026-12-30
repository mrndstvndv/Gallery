package org.fossify.gallery.helpers

import android.annotation.SuppressLint
import android.content.Context
import android.provider.MediaStore
import org.fossify.commons.extensions.getLatestMediaByDateId
import org.fossify.commons.extensions.getLatestMediaId
import org.fossify.commons.helpers.isRPlus

/** Ids of the last added and last taken media, queried only if MediaStore changed as it is slow at big libraries. */
object LatestMediaIds {
    private var generations: List<Long>? = null
    private var ids = Pair(0L, 0L)

    @Synchronized
    fun get(context: Context): Pair<Long, Long> {
        val currentGenerations = getGenerations(context)
        if (currentGenerations == null || currentGenerations != generations) {
            ids = Pair(context.getLatestMediaId(), context.getLatestMediaByDateId())
            generations = currentGenerations
        }
        return ids
    }

    @SuppressLint("NewApi")
    private fun getGenerations(context: Context): List<Long>? {
        return try {
            if (isRPlus()) {
                MediaStore.getExternalVolumeNames(context).sorted().map { MediaStore.getGeneration(context, it) }
            } else {
                null
            }
        } catch (ignored: Exception) {
            null
        }
    }
}
