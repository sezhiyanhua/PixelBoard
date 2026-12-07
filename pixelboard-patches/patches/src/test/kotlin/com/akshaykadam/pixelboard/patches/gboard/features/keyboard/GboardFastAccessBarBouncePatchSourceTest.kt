package com.akshaykadam.pixelboard.patches.gboard.features.keyboard

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertTrue
import org.junit.Test

class GboardFastAccessBarBouncePatchSourceTest {
    @Test
    fun `fast access bar bounce patch is wired into settings patch and runtime ABI`() {
        val patchSource = read(
            "patches/src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/" +
                "features/keyboard/GboardFastAccessBarBouncePatch.kt",
        )
        assertTrue(patchSource.contains("FastAccessBarExtension;"))
        assertTrue(patchSource.contains("RuntimeCallId.FAST_ACCESS_BAR_IS_EXTENSION_CLASS"))
        assertTrue(patchSource.contains("RuntimeCallId.FAST_ACCESS_BAR_SELECT_COLD_START_SEED"))

        val settingsPatch = read(
            "patches/src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/" +
                "shared/GboardPatchesSettingsPatch.kt",
        )
        assertTrue(settingsPatch.contains("        gboardFastAccessBarBouncePatch,\n"))
    }

    private fun read(relativePath: String): String =
        Files.readString(repositoryRoot().resolve(relativePath), StandardCharsets.UTF_8)
            .replace("\r\n", "\n")

    private fun repositoryRoot(): Path {
        val workingDirectory = Path.of("").toAbsolutePath().normalize()
        return generateSequence(workingDirectory) { it.parent }
            .firstOrNull { Files.isRegularFile(it.resolve("settings.gradle.kts")) }
            ?: error("Could not locate repository root from $workingDirectory")
    }
}
