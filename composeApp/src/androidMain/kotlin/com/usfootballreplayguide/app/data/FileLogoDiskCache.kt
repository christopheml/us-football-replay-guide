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

import com.usfootballreplayguide.core.suspendRunCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Stores downloaded team logo bytes inside Android's app cache directory. */
class FileLogoDiskCache(private val directory: File) : LogoDiskCache {

    override suspend fun read(url: String): ByteArray? = withContext(Dispatchers.IO) {
        suspendRunCatching {
            val file = fileFor(url)
            if (file.isFile) file.readBytes().takeIf { it.isNotEmpty() } else null
        }.getOrNull()
    }

    override suspend fun write(url: String, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        withContext(Dispatchers.IO) {
            suspendRunCatching {
                directory.mkdirs()
                val target = fileFor(url)
                val temp = File.createTempFile("logo-", ".tmp", directory)
                try {
                    temp.writeBytes(bytes)
                    try {
                        Files.move(
                            temp.toPath(),
                            target.toPath(),
                            StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING,
                        )
                    } catch (_: AtomicMoveNotSupportedException) {
                        Files.move(
                            temp.toPath(),
                            target.toPath(),
                            StandardCopyOption.REPLACE_EXISTING,
                        )
                    }
                } finally {
                    if (temp.exists()) temp.delete()
                }
            }
        }
    }

    private fun fileFor(url: String): File = File(directory, "${logoCacheKey(url)}.img")
}
