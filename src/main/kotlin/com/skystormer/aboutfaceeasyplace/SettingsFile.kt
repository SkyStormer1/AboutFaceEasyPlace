package com.skystormer.aboutfaceeasyplace

import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** How this mod's settings files are kept: written whole or not at all, and never lost for being unreadable. */
internal object SettingsFile {

    private const val MOST_ASIDE = 100

    /** Written beside [path] and moved over it, so a crash part way cannot cost the old file. */
    fun write(path: Path, text: String) {
        Files.createDirectories(path.parent)
        val temp = path.resolveSibling("${path.fileName}.tmp")
        Files.writeString(temp, text)
        try {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /**
     * Puts [path], which could not be read, aside under a name nothing has yet, because the next save
     * would otherwise write over it. What it is called now, or null if it could not be moved.
     */
    fun keepAside(path: Path): Path? {
        for (n in 1..MOST_ASIDE) {
            try {
                return Files.move(path, path.resolveSibling("${path.fileName}.broken${if (n == 1) "" else "-$n"}"))
            } catch (_: FileAlreadyExistsException) {
                continue
            } catch (_: Exception) {
                return null
            }
        }
        return null
    }
}
