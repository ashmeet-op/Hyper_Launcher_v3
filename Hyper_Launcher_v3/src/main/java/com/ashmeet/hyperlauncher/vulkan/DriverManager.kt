package com.ashmeet.hyperlauncher.vulkan

import android.os.Build
import android.util.Log
import androidx.core.content.edit
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.utils.FileUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.JSONUtils
import com.ashmeet.hyperlauncher.utils.ZipUtils
import com.ashmeet.hyperlauncher.vulkan.driver.AdrenoDriver
import com.ashmeet.hyperlauncher.vulkan.driver.BuiltinDriver
import com.ashmeet.hyperlauncher.vulkan.driver.DisplayDriver
import com.ashmeet.hyperlauncher.vulkan.driver.Driver
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Collections
import java.util.Objects
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

object DriverManager {
    const val METADATA_FILENAME = "meta.json"
    const val TAG = "DriverManager"
    @JvmField
    val DEFAULT_DRIVER: BuiltinDriver = BuiltinDriver()
    private val packagesPath = File(HyperUtils.DIR_DATA, "vulkan-drivers")
    private var supported: Boolean? = null

    @JvmStatic
    fun isSupportedByDevice(): Boolean {
        if (supported == null) {
            supported = Build.VERSION.SDK_INT >= 28
        }
        return supported == true
    }

    @JvmStatic
    fun getPreferredDriver(): Driver {
        val prefDriver = LauncherPreferences.PREF_VULKAN_DRIVER
        val driver = if (prefDriver == null) DEFAULT_DRIVER else loadDriver(prefDriver)
        if (driver == null) {
            Log.e(TAG, "Failed to load preferred driver package $prefDriver")
            return DEFAULT_DRIVER
        }
        return driver
    }

    @JvmStatic
    fun isPreferredDriver(driver: Driver?): Boolean {
        val pkg = getPreferredDriverHash()
        if (pkg == null && (driver == null || driver is BuiltinDriver))
            return true
        if (pkg != null && driver != null) {
            return Objects.equals(pkg, driver.hash)
        }
        return false
    }

    @JvmStatic
    fun getPreferredDriverHash(): String? {
        return LauncherPreferences.PREF_VULKAN_DRIVER
    }

    /**
     * Gets an absolute path to the Vulkan library of the preferred driver
     * @return A path
     */
    @JvmStatic
    @Suppress("unused")
    fun getPreferredDriverLibraryPath(): String? {
        val driver = getPreferredDriver()
        if (driver is BuiltinDriver) return driver.mainLibrary // Default driver should be in the library path already
        val hash = driver.hash ?: return DEFAULT_DRIVER.mainLibrary
        val mainLib = driver.mainLibrary ?: return DEFAULT_DRIVER.mainLibrary
        val path = File(packagesPath, "$hash/$mainLib")
        if (path.exists()) return path.absolutePath

        // Invalid driver
        Log.e(TAG, "Unable to resolve Vulkan library: path " + path.absolutePath + " is not a file or does not exist")
        return DEFAULT_DRIVER.mainLibrary
    }

    /**
     * Gets an absolute path to the root directory of the preferred driver
     * @return A path
     */
    @JvmStatic
    @Suppress("unused")
    fun getPreferredDriverRootPath(): String? {
        val driver = getPreferredDriver()
        if (driver is BuiltinDriver) return null // Already in the library path
        val hash = driver.hash ?: return null
        val path = File(packagesPath, hash)
        return if (path.exists()) {
            path.absolutePath
        } else null
    }

    /**
     * Sets the preferred driver
     * @param driver A driver to set
     */
    @JvmStatic
    fun setPreferredDriver(driver: Driver?) {
        val targetDriver = if (driver == null || driver is BuiltinDriver) DEFAULT_DRIVER else driver
        LauncherPreferences.PREF_VULKAN_DRIVER = targetDriver.hash // Builtin will return null
        LauncherPreferences.DEFAULT_PREF?.edit {
            putString("driver", LauncherPreferences.PREF_DRIVER)
        }
    }

    @JvmStatic
    fun getDriverRoot(driver: Driver?): File? {
        if (driver is BuiltinDriver) return null
        val hash = driver?.hash ?: return null
        val root = File(packagesPath, hash)
        return if (root.exists() && root.isDirectory) root else null
    }

    private fun ensureRootExists() {
        if (!packagesPath.exists()) {
            if (!packagesPath.mkdirs()) {
                Log.w(TAG, "Failed to create directory: " + packagesPath.absolutePath)
            }
        }
    }

    /**
     * Gets a list of hashes of the drivers that are installed in the driver path
     * @return A list of hashes
     */
    @JvmStatic
    @Suppress("unused")
    fun getDriverPaths(): List<String> {
        if (!packagesPath.exists())
            return Collections.emptyList()
        val files = packagesPath.listFiles(File::isDirectory) ?: return Collections.emptyList()
        val packages = ArrayList<String>()
        for (dir in files) {
            if (!File(dir, METADATA_FILENAME).exists())
                continue
            packages.add(dir.name)
        }
        return packages
    }

    /**
     * Gets a list of the installed drivers + the default (built-in) driver
     * @return A list of drivers
     */
    @JvmStatic
    fun getDrivers(): List<Driver> {
        val drivers = ArrayList<Driver>()
        drivers.add(DEFAULT_DRIVER)
        if (!packagesPath.exists())
            return drivers
        val files = packagesPath.listFiles(File::isDirectory) ?: return drivers
        for (dir in files) {
            val metadata = File(dir, METADATA_FILENAME)
            if (!metadata.exists())
                continue
            val driver = AdrenoDriver.fromJson(metadata)
            if (driver != null)
                drivers.add(driver)
        }
        return drivers
    }

    /**
     * Checks if the driver installed
     * @param hash A hash of the driver
     * @return True if the driver is installed
     */
    @JvmStatic
    fun driverExists(hash: String): Boolean {
        return packagesPath.exists() && File(packagesPath, "$hash/$METADATA_FILENAME").exists()
    }

    /**
     * Loads a driver from the installed path
     * @param hash A driver hash
     * @return Driver if the load succeeded, null otherwise
     */
    @JvmStatic
    fun loadDriver(hash: String): AdrenoDriver? {
        val metadata = File(packagesPath, "$hash/$METADATA_FILENAME")
        if (!metadata.exists())
            return null
        return AdrenoDriver.fromJson(metadata)
    }

    @JvmStatic
    @Suppress("unused")
    fun loadDisplayDriver(hash: String): DisplayDriver? {
        val metadata = File(packagesPath, "$hash/$METADATA_FILENAME")
        if (!metadata.exists()) return null
        return try {
            JSONUtils.readFromFile(metadata, DisplayDriver::class.java)
        } catch (_: IOException) {
            Log.i(TAG, "Failed to read metadata from " + metadata.absolutePath + "!")
            null
        }
    }

    /**
     * Checks if the driver package is valid by path. The only things checked are zip file consistency and metadata file presence.
     * @param path A path to a driver package
     * @return true if the provided zip file is a valid package
     */
    @JvmStatic
    @Suppress("unused")
    fun validateDriver(path: File): Boolean {
        try {
            ZipFile(path).use { zf ->
                AdrenoDriver.fromJson(ZipUtils.getEntryStream(zf, METADATA_FILENAME))
                return true
            }
        } catch (e: Exception) {
            return false
        }
    }

    /**
     * Checks if the driver package is valid in the provided input stream. The only things checked are zip file consistency and metadata file presence.
     * @param stream An input stream containing a zip data
     * @return driver hash if valid or null if invalid
     */
    @JvmStatic
    fun validateDriver(stream: InputStream): String? {
        try {
            ZipInputStream(stream).use { zip ->
                var entry: ZipEntry? = zip.nextEntry
                while (entry != null) {
                    if (METADATA_FILENAME == entry.name) {
                        val driver = AdrenoDriver.fromJson(zip)
                        return driver.hash
                    }
                    entry = zip.nextEntry
                }
                return null
            }
        } catch (_: IOException) {
            return null
        }
    }

    /**
     * Install a driver from the provided path
     * @param path A path to a driver package
     * @param overwrite Whether the driver should be overwritten if it has the same hash. Will return null if the driver exists and overwrite is not requested
     * @return A driver if the install succeeded, null otherwise
     */
    @JvmStatic
    @Suppress("unused")
    fun installDriver(path: File, overwrite: Boolean): AdrenoDriver? {
        ensureRootExists()
        try {
            ZipFile(path).use { zf ->
                val driver = AdrenoDriver.fromJson(ZipUtils.getEntryStream(zf, METADATA_FILENAME))
                val hash = driver.hash ?: return null
                if (driverExists(hash)) {
                    if (!overwrite) {
                        Log.w(TAG, "Driver package already installed and overwrite is not requested")
                        return null
                    } else {
                        removeDriver(hash)
                    }
                }
                val installPath = File(packagesPath, hash)
                ZipUtils.zipExtract(zf, "", installPath)
                Log.i(TAG, "Installed driver package " + driver.name + " into " + installPath.absolutePath)
                return driver
            }
        } catch (e: Exception) {
            Log.e(TAG, "Malformed driver package file at " + path.absolutePath)
            return null
        }
    }

    @Throws(IOException::class)
    fun installDriverContent(hash: String, isStream: InputStream, overwrite: Boolean) {
        ensureRootExists()
        ZipInputStream(isStream).use { zis ->
            if (driverExists(hash)) {
                if (!overwrite) {
                    Log.w(TAG, "Driver package already installed and overwrite is not requested")
                    return
                } else {
                    removeDriver(hash)
                }
            }
            val installPath = File(packagesPath, hash)
            FileUtils.ensureDirectory(installPath)
            ZipUtils.zipStreamExtract(zis, installPath)
            Log.i(TAG, "Installed driver package $hash into " + installPath.absolutePath)
            loadDriver(hash)
        }
    }

    /**
     * Removes a driver by its name (hash)
     * @param name A driver hash
     * @return true if the remove succeeded, false otherwise
     */
    @JvmStatic
    fun removeDriver(name: String): Boolean {
        if (!packagesPath.exists())
            return false
        val path = File(packagesPath, name)
        return path.isDirectory && try {
            org.apache.commons.io.FileUtils.deleteDirectory(path)
            setPreferredDriver(null)
            true
        } catch (_: IOException) {
            Log.e(TAG, "Unable to remove driver package $name")
            false
        }
    }
}
