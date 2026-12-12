package com.nflmustwatch.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Stores downloaded team logo bytes inside Android's app cache directory. */
class FileLogoDiskCache(private val directory: File) : LogoDiskCache {

    override suspend fun read(url: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val file = fileFor(url)
            if (file.isFile) file.readBytes().takeIf { it.isNotEmpty() } else null
        }.getOrNull()
    }

    override suspend fun write(url: String, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        withContext(Dispatchers.IO) {
            runCatching {
                directory.mkdirs()
                val target = fileFor(url)
                val temp = File(directory, "${target.name}.tmp")
                temp.writeBytes(bytes)
                if (!temp.renameTo(target)) {
                    target.writeBytes(bytes)
                    temp.delete()
                }
            }
        }
    }

    private fun fileFor(url: String): File = File(directory, "${logoCacheKey(url)}.img")
}
