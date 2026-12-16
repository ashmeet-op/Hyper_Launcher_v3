package com.ashmeet.hyperlauncher.downloader.metadata

import androidx.annotation.Keep
import com.ashmeet.hyperlauncher.value.ClientInfo
import com.ashmeet.hyperlauncher.value.DependentLibrary
import com.ashmeet.hyperlauncher.value.HyperRule

@Keep
@Suppress("unused")
class JVersionList(
    @JvmField var latest: Map<String, String>? = null,
    @JvmField var versions: Array<Version>? = null
) {
    @Keep
    open class FileProperties(
        @JvmField var id: String = "",
        @JvmField var sha1: String = "",
        @JvmField var url: String = "",
        @JvmField var size: Long = 0L
    )

    @Keep
    class Version(
        @JvmField var arguments: Arguments? = null,
        @JvmField var assetIndex: AssetIndex? = null,
        @JvmField var assets: String? = null,
        @JvmField var disableRendererChecks: Boolean = false,
        @JvmField var downloads: Map<String, ClientInfo>? = null,
        @JvmField var environment: Map<String, String>? = null,
        @JvmField var inheritsFrom: String? = null,
        @JvmField var javaVersion: JavaVersionInfo? = null,
        @JvmField var libraries: Array<DependentLibrary>? = null,
        @JvmField var logging: LoggingConfig? = null,
        @JvmField var mainClass: String? = null,
        @JvmField var minecraftArguments: String? = null,
        @JvmField var minimumLauncherVersion: Int = 0,
        @JvmField var releaseTime: String? = null,
        @JvmField var time: String? = null,
        @JvmField var type: String? = null,
        id: String = "",
        sha1: String = "",
        url: String = "",
        size: Long = 0L
    ) : FileProperties(id, sha1, url, size) {
        constructor() : this(null, null, null, false, null, null, null, null, null, null, null, null, 0, null, null, null, "", "", "", 0L)
    }

    @Keep
    class JavaVersionInfo(
        @JvmField var component: String? = null,
        @JvmField var majorVersion: Int = 0,
        @JvmField var version: Int = 0
    )

    @Keep
    class LoggingConfig(
        @JvmField var client: LoggingClientConfig? = null
    ) {
        @Keep
        class LoggingClientConfig(
            @JvmField var argument: String? = null,
            @JvmField var file: FileProperties? = null,
            @JvmField var type: String? = null
        )
    }

    @Keep
    class Arguments(
        @JvmField var game: Array<Any>? = null,
        @JvmField var jvm: Array<Any>? = null
    ) {
        @Keep
        class ArgValue(
            @JvmField var rules: Array<HyperRule>? = null,
            @JvmField var value: String? = null,
            @JvmField var values: Array<String>? = null
        )
    }

    @Keep
    class AssetIndex(
        @JvmField var totalSize: Long = 0L,
        id: String = "",
        sha1: String = "",
        url: String = "",
        size: Long = 0L
    ) : FileProperties(id, sha1, url, size) {
        constructor() : this(0L, "", "", "", 0L)
    }
}
