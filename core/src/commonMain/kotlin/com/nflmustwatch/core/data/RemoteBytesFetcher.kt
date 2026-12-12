package com.nflmustwatch.core.data

/** Downloads raw binary assets (such as team logos) over the platform HTTP stack. */
fun interface RemoteBytesFetcher {
    /** Returns the response payload for [url], or null if the download fails or is rejected. */
    suspend fun fetch(url: String): ByteArray?
}
