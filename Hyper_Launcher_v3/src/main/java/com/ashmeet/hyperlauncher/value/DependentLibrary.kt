package com.ashmeet.hyperlauncher.value

import androidx.annotation.Keep

@Keep
open class DependentLibrary(
    @JvmField var rules: Array<HyperRule>? = null,
    @JvmField var name: String = "",
    @JvmField var downloads: LibraryDownloads = LibraryDownloads(),
    @JvmField var url: String? = null,
    @JvmField @Transient var replaced: Boolean = false,
    @JvmField var natives: Map<String, String>? = null,
    @JvmField var extract: ExtractSettings? = null
) {
    @Suppress("unused")
    @Keep
    class LibraryDownloads(
        @JvmField var artifact: LibraryArtifact = LibraryArtifact(),
        @JvmField var classifiers: LibraryClassifierMap? = null
    ) {
        constructor(artifact: LibraryArtifact?) : this(artifact ?: LibraryArtifact(), null)
    }

    class LibraryClassifierMap : HashMap<String, LibraryArtifact>()
}
