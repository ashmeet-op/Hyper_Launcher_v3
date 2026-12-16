package com.ashmeet.hyperlauncher.downloader

import android.os.Build
import androidx.annotation.RequiresApi
import com.ashmeet.hyperlauncher.tasks.SpeedCalculator
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.DownloadUtils
import net.ashmeet.hyperlauncher.R
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

open class Downloader(private val mProgressKey: String) {
    private val mThreadException = AtomicReference<IOException?>()
    private val mDownloadedFileCounter = AtomicInteger()
    private val mDownloadedSizeCounter = AtomicLong()
    private val mInternetUsageCounter = AtomicLong()
    private val mUseSizeProgress = AtomicBoolean(true)
    private val mSpeedCalculator = SpeedCalculator()
    private var mDownloadService: ExecutorService? = null
    private var mVerifyService: ExecutorService? = null

    @Throws(IOException::class, InterruptedException::class)
    protected fun runDownloads(downloads: ArrayList<out TaskMetadata>) {
        insertMetadata(downloads)
        performDownloads(downloads)
    }

    @Throws(IOException::class, InterruptedException::class)
    private fun performDownloads(metadata: ArrayList<out TaskMetadata>) {
        mThreadException.set(null)
        mDownloadedFileCounter.set(0)
        mDownloadedSizeCounter.set(0)
        mDownloadService = Executors.newFixedThreadPool(3)
        val verifyThreads = 2.coerceAtLeast(Runtime.getRuntime().availableProcessors() - 2)
        mVerifyService = Executors.newFixedThreadPool(verifyThreads) { r ->
            val thread = Thread(r)
            thread.priority = 10
            thread.name = "verify thread"
            thread
        }
        var currentTotalSize: Long = 0
        val totalCount = metadata.size
        val sizeCounter = mUseSizeProgress.get()
        for (element in metadata) {
            currentTotalSize += element.size
            mVerifyService?.submit(CheckFileOnDiskTask(element, this))
        }
        val totalMegabytes = currentTotalSize / ONE_MEGABYTE
        while (mDownloadedFileCounter.get() < totalCount) {
            val exception = mThreadException.get()
            if (exception != null) throw exception
            if (sizeCounter) reportSizeProgress(totalMegabytes)
            else reportCountProgress(R.string.newerdl_downloading_files_count, totalCount)
            Thread.sleep(250)
        }
        mDownloadService?.shutdown()
        mVerifyService?.shutdown()
        val downloadTerminated = mDownloadService?.awaitTermination(100, TimeUnit.MILLISECONDS) ?: true
        val verifyTerminated = mVerifyService?.awaitTermination(100, TimeUnit.MILLISECONDS) ?: true
        if (!downloadTerminated || !verifyTerminated) {
            throw RuntimeException("BUG! The file counter is wrong. Maybe. Send this to artDev.")
        }
    }

    @Throws(IOException::class, InterruptedException::class)
    private fun insertMetadata(metadata: ArrayList<out TaskMetadata>) {
        mThreadException.set(null)
        mDownloadedFileCounter.set(0)
        val reducedList = ArrayList<TaskMetadata>()
        for (element in metadata) {
            if (!CompleteMetadataTask.shouldCompleteMetadata(element)) continue
            reducedList.add(element)
        }
        if (reducedList.isEmpty()) return
        val executorService = Executors.newFixedThreadPool(4)
        try {
            for (element in reducedList) executorService.submit(CompleteMetadataTask(element, this))
            executorService.shutdown()
            while (!executorService.awaitTermination(250, TimeUnit.MILLISECONDS)) {
                val exception = mThreadException.get()
                if (exception != null) throw exception
                reportCountProgress(R.string.newerdl_inserting_metadata_count, reducedList.size)
            }
        } finally {
            executorService.shutdownNow()
        }
    }

    private fun getSpeed(): Double {
        return mSpeedCalculator.feed(mInternetUsageCounter.get()) / ONE_MEGABYTE
    }

    private fun reportCountProgress(resource: Int, total: Int) {
        val downloadedCount = mDownloadedFileCounter.get()
        val progress = ((downloadedCount / total.toFloat()) * 100f).toInt()
        TrackerLayout.setTracker(
            mProgressKey, progress, resource,
            downloadedCount, total, getSpeed()
        )
    }

    private fun reportSizeProgress(totalMegabytes: Double) {
        val downloadedMegabytes = mDownloadedSizeCounter.get() / ONE_MEGABYTE
        val progress = ((downloadedMegabytes / totalMegabytes) * 100.0).toInt()
        TrackerLayout.setTracker(
            mProgressKey, progress, R.string.newerdl_downloading_files_size,
            downloadedMegabytes, totalMegabytes, getSpeed()
        )
    }

    fun taskException(e: IOException) {
        mThreadException.set(e)
    }

    fun disableSizeCounter() {
        mUseSizeProgress.lazySet(false)
    }

    fun submitFileForDownload(taskMetadata: TaskMetadata) {
        mDownloadService?.submit(DownloadFileTask(taskMetadata, this))
    }

    fun submitFileForRecheck(taskMetadata: TaskMetadata) {
        mVerifyService?.submit(CheckFileOnDiskTask(taskMetadata, this, true))
    }

    fun fileComplete() {
        mDownloadedFileCounter.incrementAndGet()
    }

    fun addSize(bytes: Long) {
        mDownloadedSizeCounter.addAndGet(bytes)
    }

    @Throws(IOException::class)
    private fun copy(inputStream: InputStream, outputStream: OutputStream, listener: BytesCopiedListener?) {
        val buffer = getBuffer()
        var readLen: Int
        while (inputStream.read(buffer).also { readLen = it } != -1) {
            outputStream.write(buffer, 0, readLen)
            listener?.onBytesCopied(readLen)
            mInternetUsageCounter.addAndGet(readLen.toLong())
        }
    }

    @Throws(IOException::class)
    protected fun downloadToStream(connection: HttpURLConnection, outputStream: OutputStream, listener: BytesCopiedListener?) {
        val inputStream = connection.inputStream
        copy(inputStream, outputStream, listener)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    @Throws(IOException::class)
    fun downloadString(url: URL): String {
        val connection = openConnection(url)
        try {
            val responseCode = connection.responseCode
            if (responseCode >= 400) {
                throw IOException("Server returned HTTP $responseCode for $url")
            }
            var length = connection.contentLength
            if (length < 0) length = 32
            ByteArrayOutputStream(length).use { outputStream ->
                downloadToStream(connection, outputStream, null)
                return outputStream.toString(StandardCharsets.UTF_8)
            }
        } finally {
            connection.disconnect()
        }
    }

    @Throws(IOException::class)
    fun downloadFile(file: File, url: URL, listener: BytesCopiedListener?) {
        val connection = openConnection(url)
        try {
            FileOutputStream(file).use { outputStream ->
                downloadToStream(connection, outputStream, listener)
            }
        } finally {
            connection.disconnect()
        }
    }

    @Throws(IOException::class)
    fun tryContinueDownload(file: File, wantedLength: Long, url: URL, listener: BytesCopiedListener?): Boolean {
        val connection = openConnection(url)
        val range = String.format(Locale.ENGLISH, "bytes %d-%d/%d", file.length(), wantedLength - 1, wantedLength)
        connection.setRequestProperty("Content-Range", range)
        try {
            connection.connect()
            val responseCode = connection.responseCode
            if (responseCode != 206) {
                return false
            }
            FileOutputStream(file, true).use { outputStream ->
                downloadToStream(connection, outputStream, listener)
                return true
            }
        } finally {
            connection.disconnect()
        }
    }

    @Throws(IOException::class)
    fun getFileContentLength(url: URL): Long {
        val connection = openConnection(url)
        connection.connectTimeout = 2000
        connection.readTimeout = 2000
        connection.requestMethod = "HEAD"
        connection.connect()
        val response = connection.responseCode
        return if (response >= 400) {
            -1
        } else {
            connection.contentLength.toLong()
        }
    }

    companion object {
        private const val ONE_MEGABYTE = (1024.0 * 1024.0)
        private val sThreadLocalBuffer = ThreadLocal<ByteArray>()

        fun getBuffer(): ByteArray {
            var buffer = sThreadLocalBuffer.get()
            if (buffer == null) {
                buffer = ByteArray(8192)
                sThreadLocalBuffer.set(buffer)
            }
            return buffer
        }

        private fun openConnection(url: URL): HttpURLConnection {
            val connection = url.openConnection() as HttpURLConnection
            connection.readTimeout = 10000
            connection.setRequestProperty("User-Agent", DownloadUtils.USER_AGENT)
            connection.doInput = true
            connection.doOutput = false
            return connection
        }
    }
}
