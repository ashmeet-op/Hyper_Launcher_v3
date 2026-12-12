package dev.horizon.android

@Suppress("KotlinJniMissingFunction")
object HorizonInstaller {
    init {
        System.loadLibrary("horizon_android")
    }

    const val STAGE_COUNT: Int = 6

    fun isReady(home: String?): Boolean {
        return nativeReady(home)
    }

    fun verify(home: String?): Boolean {
        return nativeVerify(home)
    }

    fun verifyEngineData(home: String?): Boolean {
        return nativeVerifyEngineData(home)
    }

    fun copyEngineData(home: String?, source: String?): Boolean {
        return nativeCopyEngineData(home, source)
    }

    fun install(home: String?, cache: String?, listener: Listener?): String? {
        return nativeInstall(home, cache, listener)
    }

    private external fun nativeReady(home: String?): Boolean

    private external fun nativeVerify(home: String?): Boolean

    private external fun nativeVerifyEngineData(home: String?): Boolean

    private external fun nativeCopyEngineData(home: String?, source: String?): Boolean

    private external fun nativeInstall(home: String?, cache: String?, listener: Listener?): String?

    interface Listener {
        fun onProgress(stageIndex: Int, label: String?, done: Long, total: Long)
    }
}
