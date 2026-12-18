package com.mediaswipe.app.core

/**
 * One photo or video, as the review logic needs it. No Android types, so it can be unit tested;
 * the data layer turns [volume] and [id] into a content Uri.
 */
data class MediaItemRef(
    val id: Long,
    val volume: String,
    val isVideo: Boolean,
    /** 0 for images. */
    val durationMs: Long,
    /** When the photo was taken, or when it was added if that is unknown. */
    val dateTakenMs: Long,
) {
    /** Stable key across sessions: MediaStore ids are unique per volume and never reused. */
    val key: String get() = "$volume:$id"
}
