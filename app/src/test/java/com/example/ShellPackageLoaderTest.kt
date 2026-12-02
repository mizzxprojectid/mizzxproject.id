package com.example

import com.example.data.ScriptCategory
import com.example.data.ShellPackageLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ShellPackageLoaderTest {

    @Test
    fun `loadFromStream parses single sh file`() {
        val script = "#!/system/bin/sh\nam set-inactive com.example.app true\n"
        val result = ShellPackageLoader.loadFromStream(
            "standby_apps.sh",
            ByteArrayInputStream(script.toByteArray(Charsets.UTF_8))
        )

        assertNull(result.errorMessage)
        assertFalse(result.isZipArchive)
        assertEquals(1, result.candidates.size)
        val candidate = result.candidates.first()
        assertEquals("standby_apps.sh", candidate.fileName)
        assertEquals(ScriptCategory.SYSTEM, candidate.category)
        assertEquals(script, candidate.content)
    }

    @Test
    fun `loadFromStream extracts sh entries from zip archive and skips non-sh entries`() {
        val zipOut = ByteArrayOutputStream()
        ZipOutputStream(zipOut).use { zos ->
            zos.putNextEntry(ZipEntry("__MACOSX/._hidden.sh"))
            zos.write("ignored".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("readme.txt"))
            zos.write("not a shell script".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("scripts/trim_caches.sh"))
            zos.write("#!/system/bin/sh\npm trim-caches 256M\n".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("scripts/nested/check_doze.sh"))
            zos.write("#!/system/bin/sh\ndumpsys deviceidle get deep\n".toByteArray())
            zos.closeEntry()
        }

        val result = ShellPackageLoader.loadFromStream(
            "bundle.zip",
            ByteArrayInputStream(zipOut.toByteArray())
        )

        assertNull(result.errorMessage)
        assertTrue(result.isZipArchive)
        assertEquals(2, result.candidates.size)
        assertEquals(2, result.skippedCount)
        assertEquals("trim_caches.sh", result.candidates[0].fileName)
        assertEquals(ScriptCategory.PACKAGES, result.candidates[0].category)
        assertEquals("check_doze.sh", result.candidates[1].fileName)
        assertEquals(ScriptCategory.SYSTEM, result.candidates[1].category)
    }
}
