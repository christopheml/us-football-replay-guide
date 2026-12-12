package com.usfootballreplayguide.app.data

/** Persistent byte cache for downloaded team logos so restarts never re-fetch them. */
interface LogoDiskCache {
    suspend fun read(url: String): ByteArray?
    suspend fun write(url: String, bytes: ByteArray)
}

object NoOpLogoDiskCache : LogoDiskCache {
    override suspend fun read(url: String): ByteArray? = null
    override suspend fun write(url: String, bytes: ByteArray) = Unit
}

/**
 * Deterministic, filesystem-safe 32-character hex key derived from [url] using two independent
 * 64-bit FNV-1a passes. Avoids platform crypto dependencies in `commonMain`.
 */
internal fun logoCacheKey(url: String): String {
    val bytes = url.encodeToByteArray()
    val high = fnv1a64(bytes, seed = 0xcbf29ce484222325UL)
    val low = fnv1a64(bytes, seed = 0x84222325cbf29ce4UL)
    return high.toHex16() + low.toHex16()
}

private fun fnv1a64(bytes: ByteArray, seed: ULong): ULong {
    var hash = seed
    for (byte in bytes) {
        hash = hash xor (byte.toUInt() and 0xFFu).toULong()
        hash *= 0x100000001b3UL
    }
    return hash
}

private fun ULong.toHex16(): String = toString(16).padStart(16, '0')
