package com.usfootballreplayguide.core.data

/** Downloads raw binary assets (such as team logos) over the platform HTTP stack. */
fun interface RemoteBytesFetcher : AutoCloseable {
    /** Returns the response payload for [url], or null if the download fails or is rejected. */
    suspend fun fetch(url: String): ByteArray?

    override fun close() = Unit
}
