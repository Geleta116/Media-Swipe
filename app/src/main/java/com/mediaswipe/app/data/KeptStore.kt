package com.mediaswipe.app.data

import android.content.Context

/** Keys ([com.mediaswipe.app.core.MediaItemRef.key]) of items the user swiped right on, kept between sessions. */
class KeptStore(context: Context) {
    private val prefs = context.getSharedPreferences("kept_media", Context.MODE_PRIVATE)

    /** Reads from disk the first time; call off the main thread. */
    fun load(): Set<String> = prefs.getStringSet(KEY, emptySet()).orEmpty().toSet()

    fun add(key: String) = update { it + key }

    fun remove(keys: Collection<String>) = update { it - keys.toSet() }

    private fun update(change: (Set<String>) -> Set<String>) {
        // getStringSet's result must not be modified, so always write a new set.
        prefs.edit().putStringSet(KEY, change(load())).apply()
    }

    private companion object {
        const val KEY = "keys"
    }
}
