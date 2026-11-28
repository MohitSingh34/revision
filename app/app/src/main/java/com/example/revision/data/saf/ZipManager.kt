package com.example.revision.data.saf

import android.content.Context
import android.net.Uri
import com.example.revision.data.model.RevisionDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class ExportMode {
    JSON_ONLY,
    AUDIO_ONLY_ZIP,
    BOTH_ZIP
}

data class ImportResult(
    val database: RevisionDatabase,
    val extractedAudioCount: Int
)

class ZipManager(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    suspend fun exportJson(uri: Uri, jsonFile: File): Boolean = withContext(Dispatchers.IO) {
        try {
            if (!jsonFile.exists()) return@withContext false
            context.contentResolver.openOutputStream(uri)?.use { os ->
                FileInputStream(jsonFile).use { it.copyTo(os) }
            } ?: return@withContext false
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun exportBundle(
        uri: Uri,
        jsonFile: File?,
        audioDir: File?
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(uri)?.use { os ->
                ZipOutputStream(os).use { zos ->
                    jsonFile?.let { jf ->
                        if (jf.exists()) {
                            zos.putNextEntry(ZipEntry("revision-db.json"))
                            FileInputStream(jf).use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                    audioDir?.let { dir ->
                        if (dir.exists() && dir.isDirectory) {
                            dir.listFiles()?.forEach { audioFile ->
                                if (audioFile.isFile && audioFile.extension.equals("wav", ignoreCase = true)) {
                                    zos.putNextEntry(ZipEntry("assets/audio/${audioFile.name}"))
                                    FileInputStream(audioFile).use { it.copyTo(zos) }
                                    zos.closeEntry()
                                }
                            }
                        }
                    }
                }
            } ?: return@withContext false
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun importFromUri(uri: Uri, targetAudioDir: File): ImportResult? = withContext(Dispatchers.IO) {
        try {
            if (!targetAudioDir.exists()) targetAudioDir.mkdirs()

            // Peek first 2 bytes to detect ZIP ('PK') vs JSON
            val header = ByteArray(2)
            val bytesRead = context.contentResolver.openInputStream(uri)?.use { it.read(header) } ?: 0
            val isZip = bytesRead == 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()

            if (!isZip) {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: return@withContext null
                val db = json.decodeFromString<RevisionDatabase>(text)
                return@withContext ImportResult(database = db, extractedAudioCount = 0)
            }

            var parsedDb: RevisionDatabase? = null
            var audioCount = 0
            context.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(input).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        if (!entry.isDirectory) {
                            if (name == "revision-db.json" || name.endsWith("/revision-db.json")) {
                                val baos = ByteArrayOutputStream()
                                zis.copyTo(baos)
                                parsedDb = json.decodeFromString<RevisionDatabase>(baos.toString("UTF-8"))
                            } else if (name.endsWith(".wav", ignoreCase = true)) {
                                val fileName = File(name).name
                                if (fileName.isNotBlank()) {
                                    val dest = File(targetAudioDir, fileName)
                                    dest.outputStream().use { out -> zis.copyTo(out) }
                                    audioCount++
                                }
                            } else if (name.contains("assets/diagrams/")) {
                                val fileName = File(name).name
                                val diagDir = File(targetAudioDir.parentFile ?: targetAudioDir, "diagrams")
                                if (!diagDir.exists()) diagDir.mkdirs()
                                if (fileName.isNotBlank()) {
                                    val dest = File(diagDir, fileName)
                                    dest.outputStream().use { out -> zis.copyTo(out) }
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
            val db = parsedDb ?: return@withContext null
            ImportResult(database = db, extractedAudioCount = audioCount)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
