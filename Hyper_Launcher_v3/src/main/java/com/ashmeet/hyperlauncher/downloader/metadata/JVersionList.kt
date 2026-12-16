package com.ashmeet.hyperlauncher.downloader.metadata

import androidx.annotation.Keep
import com.ashmeet.hyperlauncher.value.ClientInfo
import com.ashmeet.hyperlauncher.value.DependentLibrary
import com.ashmeet.hyperlauncher.value.HyperRule

@Keep
@Suppress("unused")
class JVersionList(
    var latest: Map<String, String>? = null,
    var versions: Array<Version>? = null
) {
    @Keep
    open class FileProperties(
        var id: String = "",
        var sha1: String = "",
        var url: String = "",
        var size: Long = 0L
    )

    @Keep
    class Version(
        var arguments: Arguments? = null,
        var assetIndex: AssetIndex? = null,
        var assets: String? = null,
        var disableRendererChecks: Boolean = false,
        var downloads: Map<String, ClientInfo>? = null,
        var environment: Map<String, String>? = null,
        var inheritsFrom: String? = null,
        var javaVersion: JavaVersionInfo? = null,
        var libraries: Array<DependentLibrary>? = null,
        var logging: LoggingConfig? = null,
        var mainClass: String? = null,
        var minecraftArguments: String? = null,
        var minimumLauncherVersion: Int = 0,
        var releaseTime: String? = null,
        var time: String? = null,
        var type: String? = null,
        id: String = "",
        sha1: String = "",
        url: String = "",
        size: Long = 0L
    ) : FileProperties(id, sha1, url, size) {
        constructor() : this(null, null, null, false, null, null, null, null, null, null, null, null, 0, null, null, null, "", "", "", 0L)
    }

    @Keep
    class JavaVersionInfo(
        var component: String? = null,
        var majorVersion: Int = 0,
        var version: Int = 0
    )

    @Keep
    class LoggingConfig(
        var client: LoggingClientConfig? = null
    ) {
        @Keep
        class LoggingClientConfig(
            var argument: String? = null,
            var file: FileProperties? = null,
            var type: String? = null
        )
    }

    @Keep
    class Arguments(
        var game: Array<Any>? = null,
        var jvm: Array<Any>? = null
    ) {
        @Keep
        class ArgValue(
            var rules: Array<HyperRule>? = null,
            var value: String? = null,
            var values: Array<String>? = null
        )
    }

    @Keep
    class AssetIndex(
        var totalSize: Long = 0L,
        id: String = "",
        sha1: String = "",
        url: String = "",
        size: Long = 0L
    ) : FileProperties(id, sha1, url, size) {
        constructor() : this(0L, "", "", "", 0L)
    }
}
