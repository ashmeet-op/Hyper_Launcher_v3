package com.ashmeet.hyperlauncher.tasks

import com.ashmeet.hyperlauncher.utils.Architecture
import com.ashmeet.hyperlauncher.utils.FileUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.value.ExtractSettings
import java.io.File
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

class NativesExtractor(private val mDestinationDir: File) {
    private val mLibraryLocation: String = "jni/" + getAarArchitectureName() + "/"

    @Throws(IOException::class)
    private fun extract(source: File, extractFilter: ExtractFilter) {
        val buffer = ByteArray(8192)
        FileInputStream(source).use { fileInputStream ->
            ZipInputStream(fileInputStream).use { zipInputStream ->
                val entryCopyStream = NonCloseableInputStream(zipInputStream)
                var entry: ZipEntry?
                while (zipInputStream.nextEntry.also { entry = it } != null) {
                    val currentEntry = entry ?: continue
                    var entryName = currentEntry.name
                    if (!extractFilter.shouldExtract(entryName) || currentEntry.isDirectory) continue

                    entryName = FileUtils.getFileName(entryName)
                    if (LIBRARY_BLACKLIST.contains(entryName)) continue

                    processEntry(entryCopyStream, currentEntry, File(mDestinationDir, entryName), buffer)
                }
            }
        }
    }

    @Throws(IOException::class)
    fun extractFromAar(source: File) {
        extract(source) { name -> name.startsWith(mLibraryLocation) }
    }

    @Throws(IOException::class)
    fun extractMoJson(source: File, settings: ExtractSettings) {
        extract(source) { name ->
            val excludeList = settings.exclude ?: return@extract true
            for (exclude in excludeList) {
                if (name.startsWith(exclude)) return@extract false
            }
            true
        }
    }

    @Throws(IOException::class)
    private fun processEntry(sourceStream: InputStream, zipEntry: ZipEntry, entryDestination: File, buffer: ByteArray) {
        if (entryDestination.exists()) {
            val expectedSize = zipEntry.size
            val expectedCrc32 = zipEntry.crc
            val realSize = entryDestination.length()
            val realCrc32 = fileCrc32(entryDestination, buffer)

            if (realSize == expectedSize && realCrc32 == expectedCrc32) return
        }

        org.apache.commons.io.FileUtils.copyInputStreamToFile(sourceStream, entryDestination)
    }

    private fun interface ExtractFilter {
        fun shouldExtract(entry: String): Boolean
    }

    private class NonCloseableInputStream(inStream: InputStream) : FilterInputStream(inStream) {
        override fun close() {
        }
    }

    companion object {
        private val LIBRARY_BLACKLIST: ArrayList<String> = createLibraryBlacklist()

        private fun createLibraryBlacklist(): ArrayList<String> {
            val nativeLibDir = HyperUtils.NATIVE_LIB_DIR ?: throw AssertionError("NATIVE_LIB_DIR is null")
            val includedLibraryNames = File(nativeLibDir).list() ?: throw AssertionError("includedLibraryNames is null")
            val blacklist = ArrayList<String>(includedLibraryNames.size)
            for (libraryName in includedLibraryNames) {
                if (libraryName == "libjnidispatch.so") continue
                blacklist.add(libraryName)
            }
            blacklist.trimToSize()
            return blacklist
        }

        private fun getAarArchitectureName(): String {
            val architecture = Architecture.getDeviceArchitecture()
            when (architecture) {
                Architecture.ARCH_ARM -> return "armeabi-v7a"
                Architecture.ARCH_ARM64 -> return "arm64-v8a"
                Architecture.ARCH_X86 -> return "x86"
                Architecture.ARCH_X86_64 -> return "x86_64"
            }
            throw RuntimeException("Unknown CPU architecture: $architecture")
        }

        @Throws(IOException::class)
        private fun fileCrc32(target: File, buffer: ByteArray): Long {
            FileInputStream(target).use { fileInputStream ->
                val crc32 = CRC32()
                var len: Int
                while (fileInputStream.read(buffer).also { len = it } != -1) {
                    crc32.update(buffer, 0, len)
                }
                return crc32.value
            }
        }
    }
}
