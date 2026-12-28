package com.ashmeet.hyperlauncher.instances

import androidx.core.content.edit
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.utils.FileUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.JSONUtils
import com.google.gson.JsonSyntaxException
import java.io.File
import java.io.IOException
import java.util.Collections
import java.util.UUID

class Instances private constructor(val list: List<DisplayInstance>, val selectedIndex: Int) {

    companion object {
        private val sInstancePath = File(HyperUtils.DIR_GAME_HOME, "instances")

        val HORIZON_SHARED_DIRECTORY = File(HyperUtils.DIR_GAME_HOME, "horizon_shared_dir")
        @JvmField
        val SHARED_DATA_DIRECTORY = File(HyperUtils.DIR_GAME_HOME, "shared_dir")
        private fun <T : DisplayInstance> read(instanceRoot: File, tClass: Class<T>): T? {
            return try {
                val instance = JSONUtils.readFromFile(metadataLocation(instanceRoot), tClass)
                instance.mInstanceRoot = instanceRoot
                instance
            } catch (_: IOException) {
                null
            } catch (_: JsonSyntaxException) {
                null
            }
        }

        @JvmStatic
        fun metadataLocation(instanceDir: File): File {
            val hyperFile = File(instanceDir, "hyper_instance.json")
            if (hyperFile.exists()) return hyperFile
            val mojoFile = File(instanceDir, "mojo_instance.json")
            if (mojoFile.exists()) return mojoFile
            val mjFile = File(instanceDir, "mj_instance.json")
            if (mjFile.exists()) return mjFile
            return hyperFile
        }

        private fun selectedInstanceLocation(): File? {
            checkNotNull(LauncherPreferences.DEFAULT_PREF)
            val directoryName = LauncherPreferences.DEFAULT_PREF!!.getString(LauncherPreferences.PREF_KEY_CURRENT_INSTANCE, "")
            if (directoryName.isNullOrEmpty()) return null
            val instanceRoot = File(sInstancePath, directoryName)
            if (!metadataLocation(instanceRoot).exists()) return null
            return instanceRoot
        }

        private fun filterInstanceDirectories(instanceDir: File): Boolean {
            if (!instanceDir.canRead() || !instanceDir.canWrite()) return false
            if (!instanceDir.isDirectory) return false
            val instanceMetadata = metadataLocation(instanceDir)
            return instanceMetadata.isFile && instanceMetadata.canRead()
        }

        @Throws(IOException::class)
        private fun <T : DisplayInstance> loadInstances(tClass: Class<T>, selectionDst: IntArray?): MutableList<T> {
            synchronized(sInstancePath) {
                FileUtils.ensureDirectory(sInstancePath)
            }
            val instanceDirectories = sInstancePath.listFiles { file -> filterInstanceDirectories(file) }
                ?: throw IOException("Failed to enumerate instances")
            val selectedInstanceLocation = if (selectionDst != null) selectedInstanceLocation() else null
            val instances = ArrayList<T>(instanceDirectories.size)

            for (instanceDir in instanceDirectories) {
                val instance = read(instanceDir, tClass) ?: continue
                instance.sanitize()
                instances.add(instance)

                if ((selectionDst != null) && (instanceDir == selectedInstanceLocation)) {
                    selectionDst[0] = instances.size - 1
                }
            }
            instances.trimToSize()
            return instances
        }

        @Throws(IOException::class)
        @JvmStatic
        fun loadDisplay(): Instances {
            val selectionIndex = intArrayOf(-1)
            val instances = loadInstances(DisplayInstance::class.java, selectionIndex)
            if (instances.isEmpty()) {
                createFirstTimeInstance()
                return loadDisplay()
            } else if (selectionIndex[0] == -1) {
                setSelectedInstance(instances[0])
                selectionIndex[0] = 0
            }
            return Instances(Collections.unmodifiableList(instances), selectionIndex[0])
        }

        @Throws(IOException::class)
        @JvmStatic
        fun loadAllInstances(): List<Instance> {
            return loadInstances(Instance::class.java, null)
        }

        private fun findNewInstanceRoot(prefix: String?): File {
            var instanceRoot: File
            do {
                val proposedDirectoryName = prefix?.let { "$it-${UUID.randomUUID()}" } ?: UUID.randomUUID().toString()
                instanceRoot = File(sInstancePath, proposedDirectoryName)
            } while (instanceRoot.exists() && instanceRoot.isDirectory)
            return instanceRoot
        }

        @JvmStatic
        fun setSelectedInstance(instance: DisplayInstance) {
            LauncherPreferences.prefs.edit {
                putString(
                    LauncherPreferences.PREF_KEY_CURRENT_INSTANCE,
                    instance.mInstanceRoot!!.name,
                )
            }
        }

        @Throws(IOException::class)
        @JvmStatic
        fun removeInstance(instance: Instance) {
            val instanceDirectory = instance.mInstanceRoot ?: return
            org.apache.commons.io.FileUtils.deleteDirectory(instanceDirectory)
        }

        @Throws(IOException::class)
        private fun createFirstTimeInstance() {
            internalCreateInstance({ instance ->
                instance.name = "1.12.2"
                instance.sharedData = true
                instance.versionId = "1.12.2"
            }, null)
        }

        @Throws(IOException::class)
        @JvmStatic
        fun createDefaultInstance(): Instance {
            return createInstance({ instance ->
                instance.sharedData = true
                instance.versionId = Instance.VERSION_LATEST_RELEASE
            }, null)
        }

        @Throws(IOException::class)
        private fun internalCreateInstance(instanceSetter: InstanceSetter, namePrefix: String?): Instance {
            val root = findNewInstanceRoot(namePrefix)
            FileUtils.ensureDirectory(root)
            val instance = Instance()
            instance.mInstanceRoot = root
            instanceSetter.setInstanceProperties(instance)
            instance.write()
            return instance
        }

        @Throws(IOException::class)
        @JvmStatic
        fun createInstance(instanceSetter: InstanceSetter, namePrefix: String?): Instance {
            return internalCreateInstance(instanceSetter, namePrefix)
        }

        @JvmStatic
        fun loadSelectedInstance(): Instance? {
            val selectedInstanceLocation = selectedInstanceLocation() ?: return null
            val instance = read(selectedInstanceLocation, Instance::class.java) ?: return null
            instance.sanitize()
            return instance
        }
    }
}
