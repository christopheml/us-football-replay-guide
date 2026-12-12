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
