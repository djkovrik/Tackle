package com.sedsoftware.tackle

import java.io.File

// Sketch owns its live disk journals. Its own cache API removes the entries separately.
internal fun eraseTemporaryFiles(directory: File, managed: Set<File>) {
    val root = directory.canonicalFile
    val excluded = managed.map { it.canonicalFile }.toSet()
    fun clear(file: File) {
        // Never descend through symlinks, including links into user-selected storage.
        if (file.canonicalFile != file) {
            check(file.delete() || !file.exists())
            return
        }
        if (file in excluded) return
        if (file.isDirectory) checkNotNull(file.listFiles()).forEach(::clear)
        if (file != root && excluded.none { it.startsWith(file) }) check(file.delete() || !file.exists())
    }
    if (root.exists()) clear(root)
}
