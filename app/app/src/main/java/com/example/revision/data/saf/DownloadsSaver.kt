package com.example.revision.data.saf

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class KitFileItem(
    val assetPath: String,
    val displayName: String,
    val description: String,
    val recommendedForAi: Boolean = false
)

object DownloadsSaver {

    val KIT_FILES = listOf(
        KitFileItem(
            assetPath = "notes_kit/AGENTS.md",
            displayName = "AGENTS.md",
            description = "Core AI rules, card generation & merge instructions",
            recommendedForAi = true
        ),
        KitFileItem(
            assetPath = "notes_kit/schema/cards-db.schema.json",
            displayName = "cards-db.schema.json",
            description = "Authoritative JSON Schema (v1.2.0)",
            recommendedForAi = true
        ),
        KitFileItem(
            assetPath = "notes_kit/scripts/db_tool.py",
            displayName = "db_tool.py",
            description = "Python CLI for validating, merging & querying DBs",
            recommendedForAi = true
        ),
        KitFileItem(
            assetPath = "notes_kit/README.md",
            displayName = "README.md",
            description = "Project overview & workflow documentation"
        ),
        KitFileItem(
            assetPath = "notes_kit/ANDROID_APP_SPEC.md",
            displayName = "ANDROID_APP_SPEC.md",
            description = "Complete Android app specification"
        ),
        KitFileItem(
            assetPath = "notes_kit/scripts/serve_ui.py",
            displayName = "serve_ui.py",
            description = "Local browser UI server script"
        ),
        KitFileItem(
            assetPath = "notes_kit/ui/index.html",
            displayName = "index.html",
            description = "Reference browser UI & audio editor"
        ),
        KitFileItem(
            assetPath = "notes_kit/tests/test_db_tool.py",
            displayName = "test_db_tool.py",
            description = "Python DB tool unit tests"
        ),
        KitFileItem(
            assetPath = "notes_kit/tests/test_audio_and_server.py",
            displayName = "test_audio_and_server.py",
            description = "Python audio & server unit tests"
        )
    )

    suspend fun saveAssetToDownloads(context: Context, assetPath: String, fileName: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val bytes = context.assets.open(assetPath).use { it.readBytes() }
                writeBytesToDownloads(context, fileName, mimeTypeFor(fileName), bytes)
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }

    suspend fun saveAllKitAsZipToDownloads(context: Context): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val tempZip = File(context.cacheDir, "revision-notes-kit.zip")
                ZipOutputStream(tempZip.outputStream()).use { zos ->
                    for (item in KIT_FILES) {
                        val relPath = item.assetPath.removePrefix("notes_kit/")
                        zos.putNextEntry(ZipEntry(relPath))
                        context.assets.open(item.assetPath).use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
                val bytes = tempZip.readBytes()
                tempZip.delete()
                writeBytesToDownloads(context, "revision-notes-kit.zip", "application/zip", bytes)
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }

    private fun writeBytesToDownloads(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/RevisionNotesKit")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return false
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "RevisionNotesKit"
            )
            if (!downloadsDir.exists()) downloadsDir.mkdirs()
            File(downloadsDir, fileName).writeBytes(bytes)
            true
        }
    }

    private fun mimeTypeFor(fileName: String): String = when {
        fileName.endsWith(".json") -> "application/json"
        fileName.endsWith(".md") -> "text/markdown"
        fileName.endsWith(".py") -> "text/x-python"
        fileName.endsWith(".html") -> "text/html"
        fileName.endsWith(".zip") -> "application/zip"
        else -> "application/octet-stream"
    }
}
