/*
 * Copyright (C) 2026 Christophe Michel
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This file is part of US Football Replay Guide.
 *
 * US Football Replay Guide is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * US Football Replay Guide is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with US Football Replay Guide. If not, see <https://www.gnu.org/licenses/>.
 */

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
