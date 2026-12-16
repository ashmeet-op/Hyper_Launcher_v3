package com.ashmeet.hyperlauncher.value

@Suppress("unused")
class LibrarySubstitution(
    val skip: Boolean = false,
    rules: Array<HyperRule>? = null,
    name: String = "",
    downloads: LibraryDownloads = LibraryDownloads(),
    url: String? = null,
    replaced: Boolean = false,
    natives: Map<String, String>? = null,
    extract: ExtractSettings? = null
) : DependentLibrary(rules, name, downloads, url, replaced, natives, extract) {
    constructor() : this(false, null, "", LibraryDownloads(), null, false, null, null)
}
