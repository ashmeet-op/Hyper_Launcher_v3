package com.ashmeet.hyperlauncher.value

import androidx.annotation.Keep

@Keep
open class DependentLibrary(
    var rules: Array<HyperRule>? = null,
    var name: String = "",
    var downloads: LibraryDownloads = LibraryDownloads(),
    var url: String? = null,
    @Transient var replaced: Boolean = false,
    var natives: Map<String, String>? = null,
    var extract: ExtractSettings? = null
) {
    @Keep
    class LibraryDownloads(
        var artifact: LibraryArtifact = LibraryArtifact(),
        var classifiers: LibraryClassifierMap? = null
    ) {
        constructor(artifact: LibraryArtifact?) : this(artifact ?: LibraryArtifact(), null)
    }

    class LibraryClassifierMap : HashMap<String, LibraryArtifact>()
}
