package com.example.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class LoadedShellCandidate(
    val id: String,
    val name: String,
    val fileName: String,
    val sourcePath: String,
    val content: String,
    val category: ScriptCategory,
    val selected: Boolean = true
)

data class ShellLoadResult(
    val sourceLabel: String,
    val isZipArchive: Boolean,
    val candidates: List<LoadedShellCandidate>,
    val skippedCount: Int = 0,
    val errorMessage: String? = null
)

/**
 * Safely parses `.sh` files and `.zip` archives containing `.sh` scripts from Android SAF URIs
 * or raw InputStreams with Zip-Bomb / path-traversal safeguards.
 */
object ShellPackageLoader {
    private const val MAX_SINGLE_SCRIPT_BYTES = 512 * 1024 // 512 KiB
    private const val MAX_TOTAL_EXTRACTED_BYTES = 5 * 1024 * 1024 // 5 MiB
    private const val MAX_SCRIPTS_PER_ARCHIVE = 50
    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)

    fun loadFromUris(resolver: ContentResolver, uris: List<Uri>): ShellLoadResult {
        if (uris.isEmpty()) {
            return ShellLoadResult("Kosong", false, emptyList(), errorMessage = "Tidak ada file yang dipilih.")
        }

        val allCandidates = mutableListOf<LoadedShellCandidate>()
        var totalSkipped = 0
        var anyZip = false
        val labels = mutableListOf<String>()

        for (uri in uris) {
            val fileName = resolveFileName(resolver, uri) ?: "script_${labels.size + 1}"
            labels.add(fileName)
            val result = resolver.openInputStream(uri)?.use { stream ->
                loadFromStream(fileName, stream)
            } ?: ShellLoadResult(fileName, false, emptyList(), errorMessage = "Gagal membuka $fileName")

            if (result.errorMessage != null && uris.size == 1) {
                return result
            }
            if (result.isZipArchive) anyZip = true
            allCandidates.addAll(result.candidates)
            totalSkipped += result.skippedCount
        }

        val combinedLabel = if (labels.size == 1) labels.first() else "${labels.size} file dipilih"
        return if (allCandidates.isEmpty()) {
            ShellLoadResult(
                sourceLabel = combinedLabel,
                isZipArchive = anyZip,
                candidates = emptyList(),
                skippedCount = totalSkipped,
                errorMessage = if (anyZip) {
                    "Tidak ditemukan file .sh yang valid di dalam arsip ZIP."
                } else {
                    "File yang dipilih tidak valid atau kosong."
                }
            )
        } else {
            ShellLoadResult(
                sourceLabel = combinedLabel,
                isZipArchive = anyZip,
                candidates = allCandidates,
                skippedCount = totalSkipped
            )
        }
    }

    fun loadFromStream(fileName: String, inputStream: InputStream): ShellLoadResult {
        val rawBytes = readBounded(inputStream, MAX_TOTAL_EXTRACTED_BYTES + 1024)
        if (rawBytes.isEmpty()) {
            return ShellLoadResult(fileName, false, emptyList(), errorMessage = "File $fileName kosong.")
        }

        val looksLikeZip = fileName.lowercase().endsWith(".zip") || startsWithZipMagic(rawBytes)
        return if (looksLikeZip) {
            parseZipBytes(fileName, rawBytes)
        } else {
            parseSingleShellBytes(fileName, rawBytes)
        }
    }

    private fun parseSingleShellBytes(fileName: String, rawBytes: ByteArray): ShellLoadResult {
        if (rawBytes.size > MAX_SINGLE_SCRIPT_BYTES) {
            return ShellLoadResult(
                sourceLabel = fileName,
                isZipArchive = false,
                candidates = emptyList(),
                errorMessage = "Ukuran $fileName melebihi batas 512 KB."
            )
        }
        val text = rawBytes.toString(Charsets.UTF_8)
        val normalizedFileName = sanitizeFileName(fileName)
        val displayName = prettifyScriptName(normalizedFileName)
        val candidate = LoadedShellCandidate(
            id = "single:$normalizedFileName:${System.nanoTime()}",
            name = displayName,
            fileName = normalizedFileName,
            sourcePath = fileName,
            content = text,
            category = inferCategory(normalizedFileName, text)
        )
        return ShellLoadResult(
            sourceLabel = fileName,
            isZipArchive = false,
            candidates = listOf(candidate)
        )
    }

    private fun parseZipBytes(archiveName: String, zipBytes: ByteArray): ShellLoadResult {
        val candidates = mutableListOf<LoadedShellCandidate>()
        var skipped = 0
        var totalExtracted = 0

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val entryName = entry.name
                val simpleName = entryName.substringAfterLast('/')

                if (entry.isDirectory ||
                    entryName.startsWith("__MACOSX/") ||
                    simpleName.startsWith("._") ||
                    !simpleName.lowercase().endsWith(".sh")
                ) {
                    if (!entry.isDirectory) skipped++
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }

                if (candidates.size >= MAX_SCRIPTS_PER_ARCHIVE) {
                    skipped++
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }

                val entryBytes = readBounded(zis, MAX_SINGLE_SCRIPT_BYTES + 1)
                if (entryBytes.isEmpty() || entryBytes.size > MAX_SINGLE_SCRIPT_BYTES) {
                    skipped++
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }

                totalExtracted += entryBytes.size
                if (totalExtracted > MAX_TOTAL_EXTRACTED_BYTES) {
                    break
                }

                val content = entryBytes.toString(Charsets.UTF_8)
                val safeFileName = sanitizeFileName(simpleName)
                candidates.add(
                    LoadedShellCandidate(
                        id = "zip:$entryName:${candidates.size}",
                        name = prettifyScriptName(safeFileName),
                        fileName = safeFileName,
                        sourcePath = entryName.replace("..", ""),
                        content = content,
                        category = inferCategory(safeFileName, content)
                    )
                )

                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        return if (candidates.isEmpty()) {
            ShellLoadResult(
                sourceLabel = archiveName,
                isZipArchive = true,
                candidates = emptyList(),
                skippedCount = skipped,
                errorMessage = "Tidak ada file .sh ditemukan di dalam $archiveName."
            )
        } else {
            ShellLoadResult(
                sourceLabel = archiveName,
                isZipArchive = true,
                candidates = candidates,
                skippedCount = skipped
            )
        }
    }

    private fun startsWithZipMagic(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        for (i in 0..3) {
            if (bytes[i] != ZIP_MAGIC[i]) return false
        }
        return true
    }

    private fun readBounded(stream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buf.size, maxBytes - total)
            val read = stream.read(buf, 0, toRead)
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_')
            .ifEmpty { "script" }
        return if (base.lowercase().endsWith(".sh")) base else "$base.sh"
    }

    private fun prettifyScriptName(fileName: String): String {
        return fileName.removeSuffix(".sh")
            .removeSuffix(".SH")
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .replaceFirstChar { it.uppercase() }
            .ifEmpty { "Skrip Shell" }
    }

    private fun inferCategory(fileName: String, content: String): ScriptCategory {
        val lower = (fileName + "\n" + content.take(600)).lowercase()
        return when {
            lower.contains("pm ") || lower.contains("package") || lower.contains("trim-caches") || lower.contains("appops") ->
                ScriptCategory.PACKAGES
            lower.contains("dumpsys") || lower.contains("shizuku") || lower.contains("getprop") || lower.contains("set-inactive") ->
                ScriptCategory.SYSTEM
            else -> ScriptCategory.CUSTOM
        }
    }

    private fun resolveFileName(resolver: ContentResolver, uri: Uri): String? {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
