package com.mediaswipe.app.data

import android.content.ContentResolver
import android.content.IntentSender
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import com.mediaswipe.app.core.MediaItemRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An item in the system trash. */
data class TrashedItem(
    val ref: MediaItemRef,
    /** When Android deletes it for good. */
    val expiresAtMs: Long,
)

/** Reads photos and videos from MediaStore and builds the system trash/restore requests. */
class MediaRepository(private val resolver: ContentResolver) {

    /** Every photo and video the app can see, newest first. */
    suspend fun loadMedia(): List<MediaItemRef> = withContext(Dispatchers.IO) {
        query(Bundle()) { _, ref -> ref }
            .sortedWith(NEWEST_FIRST)
    }

    /** Items in the system trash, those expiring soonest first. */
    suspend fun loadTrash(): List<TrashedItem> = withContext(Dispatchers.IO) {
        val args = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
        }
        query(args, extraColumns = arrayOf(FileColumns.DATE_EXPIRES)) { cursor, ref ->
            val expiresSec = cursor.getLong(cursor.getColumnIndexOrThrow(FileColumns.DATE_EXPIRES))
            TrashedItem(ref, expiresSec * 1000)
        }.sortedBy { it.expiresAtMs }
    }

    /** Android shows one dialog for the whole batch; the result says whether the user allowed it. */
    fun trashRequest(items: List<MediaItemRef>): IntentSender =
        MediaStore.createTrashRequest(resolver, items.map(::contentUri), true).intentSender

    fun restoreRequest(items: List<MediaItemRef>): IntentSender =
        MediaStore.createTrashRequest(resolver, items.map(::contentUri), false).intentSender

    private fun <T> query(
        args: Bundle,
        extraColumns: Array<String> = emptyArray(),
        map: (Cursor, MediaItemRef) -> T,
    ): List<T> {
        args.putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${FileColumns.MEDIA_TYPE} IN (?, ?)")
        args.putStringArray(
            ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
            arrayOf(FileColumns.MEDIA_TYPE_IMAGE.toString(), FileColumns.MEDIA_TYPE_VIDEO.toString()),
        )
        val cursor = resolver.query(FILES_URI, PROJECTION + extraColumns, args, null)
            ?: throw IllegalStateException("MediaStore returned no cursor")
        return cursor.use {
            val id = it.getColumnIndexOrThrow(FileColumns._ID)
            val type = it.getColumnIndexOrThrow(FileColumns.MEDIA_TYPE)
            val taken = it.getColumnIndexOrThrow(FileColumns.DATE_TAKEN)
            val added = it.getColumnIndexOrThrow(FileColumns.DATE_ADDED)
            val duration = it.getColumnIndexOrThrow(FileColumns.DURATION)
            val volume = it.getColumnIndexOrThrow(FileColumns.VOLUME_NAME)
            val result = ArrayList<T>(it.count)
            while (it.moveToNext()) {
                val ref = MediaItemRef(
                    id = it.getLong(id),
                    volume = it.getString(volume) ?: MediaStore.VOLUME_EXTERNAL_PRIMARY,
                    isVideo = it.getInt(type) == FileColumns.MEDIA_TYPE_VIDEO,
                    durationMs = if (it.isNull(duration)) 0 else it.getLong(duration),
                    // DATE_TAKEN is in milliseconds, DATE_ADDED in seconds.
                    dateTakenMs = if (it.isNull(taken) || it.getLong(taken) <= 0) {
                        it.getLong(added) * 1000
                    } else {
                        it.getLong(taken)
                    },
                )
                result += map(it, ref)
            }
            result
        }
    }

    companion object {
        private val FILES_URI: Uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)

        private val PROJECTION = arrayOf(
            FileColumns._ID,
            FileColumns.MEDIA_TYPE,
            FileColumns.DATE_TAKEN,
            FileColumns.DATE_ADDED,
            FileColumns.DURATION,
            FileColumns.VOLUME_NAME,
        )

        private val NEWEST_FIRST =
            compareByDescending<MediaItemRef> { it.dateTakenMs }.thenByDescending { it.id }

        fun contentUri(item: MediaItemRef): Uri =
            if (item.isVideo) {
                MediaStore.Video.Media.getContentUri(item.volume, item.id)
            } else {
                MediaStore.Images.Media.getContentUri(item.volume, item.id)
            }
    }
}
