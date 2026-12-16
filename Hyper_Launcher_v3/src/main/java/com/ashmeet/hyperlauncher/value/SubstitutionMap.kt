package com.ashmeet.hyperlauncher.value

class SubstitutionMap(
    val libraries: LibraryMap? = null,
    val artifactMapping: Map<String, String>? = null
) {
    fun findSubstitution(name: String?): LibrarySubstitution? {
        if (name == null) return null
        if (!name.startsWith("org.lwjgl") && !name.startsWith("net.java.jinput")) return null

        val libMap = libraries ?: return null
        val library = libMap[name]
        if (library != null) return library

        val mapping = artifactMapping?.get(name) ?: return null
        return libMap[mapping]
    }

    class LibraryMap : HashMap<String, LibrarySubstitution>()
}
