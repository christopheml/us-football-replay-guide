package com.nflmustwatch.app.data

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

/** Stores downloaded team logo bytes inside iOS's `Library/Caches/team-logos` directory. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class NsLogoDiskCache : LogoDiskCache {

    private val directoryPath: String? by lazy {
        val caches = NSSearchPathForDirectoriesInDomains(
            NSCachesDirectory,
            NSUserDomainMask,
            true,
        ).firstOrNull() as? String ?: return@lazy null
        "$caches/team-logos"
    }

    override suspend fun read(url: String): ByteArray? = withContext(Dispatchers.Default) {
        val path = pathFor(url) ?: return@withContext null
        val data = NSData.dataWithContentsOfFile(path) ?: return@withContext null
        data.toByteArray().takeIf { it.isNotEmpty() }
    }

    override suspend fun write(url: String, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        withContext(Dispatchers.Default) {
            val dir = directoryPath ?: return@withContext
            val path = pathFor(url) ?: return@withContext
            NSFileManager.defaultManager.createDirectoryAtPath(
                path = dir,
                withIntermediateDirectories = true,
                attributes = null,
                error = null,
            )
            bytes.toNSData().writeToFile(path, atomically = true)
        }
    }

    private fun pathFor(url: String): String? = directoryPath?.let {
        "$it/${logoCacheKey(url)}.img"
    }

    private fun NSData.toByteArray(): ByteArray {
        val size = length.toInt()
        val source = bytes ?: return ByteArray(0)
        if (size <= 0) return ByteArray(0)
        val result = ByteArray(size)
        result.usePinned { pinned ->
            memcpy(pinned.addressOf(0), source, length)
        }
        return result
    }

    private fun ByteArray.toNSData(): NSData = usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
    }
}
