package com.example.revision.data.repository

import android.content.Context
import com.example.revision.data.model.RevisionDatabase
import com.example.revision.data.model.SchemaConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

class RevisionRepository(private val rootDir: File) {

    val dbFile: File = File(rootDir, "revision-db.json")
    val audioDir: File = File(rootDir, "assets/audio")

    val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    init {
        if (!audioDir.exists()) {
            audioDir.mkdirs()
        }
    }

    suspend fun seedFromAssetsIfMissing(context: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            val assetAudioFiles = context.assets.list("audio") ?: emptyArray()
            for (name in assetAudioFiles) {
                if (name.endsWith(".wav")) {
                    val dest = File(audioDir, name)
                    if (!dest.exists()) {
                        context.assets.open("audio/$name").use { input ->
                            dest.outputStream().use { output -> input.copyTo(output) }
                        }
                    }
                }
            }
            val diagDir = File(rootDir, "assets/diagrams")
            if (!diagDir.exists()) diagDir.mkdirs()
            val assetDiagFiles = context.assets.list("diagrams") ?: emptyArray()
            for (name in assetDiagFiles) {
                val dest = File(diagDir, name)
                if (!dest.exists()) {
                    context.assets.open("diagrams/$name").use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }

            if (!dbFile.exists()) {
                context.assets.open("revision-db.json").use { input ->
                    dbFile.outputStream().use { output -> input.copyTo(output) }
                }
                return@withContext true
            }

            // Merge any newly bundled cards from APK assets into existing local DB
            val existing = readDatabase() ?: return@withContext false
            val bundledText = context.assets.open("revision-db.json").bufferedReader().use { it.readText() }
            val bundled = json.decodeFromString<RevisionDatabase>(bundledText)
            val existingIds = existing.cards.map { it.id }.toSet()
            val hasNewBundled = bundled.cards.any { it.id !in existingIds }
            if (hasNewBundled) {
                val merged = DatabaseMerger.merge(existing, bundled)
                writeDatabase(merged)
                return@withContext true
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    suspend fun readDatabase(): RevisionDatabase? = withContext(Dispatchers.IO) {
        if (!dbFile.exists()) {
            return@withContext null
        }
        try {
            val content = dbFile.readText()
            json.decodeFromString<RevisionDatabase>(content)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun writeDatabase(database: RevisionDatabase): Boolean = withContext(Dispatchers.IO) {
        try {
            if (!rootDir.exists()) rootDir.mkdirs()
            val toWrite = database.copy(
                schemaVersion = SchemaConstants.SCHEMA_VERSION,
                exportedAt = SchemaConstants.utcNowIso(),
                allowedIntervalsDays = SchemaConstants.ALLOWED_INTERVALS
            )
            val content = json.encodeToString(RevisionDatabase.serializer(), toWrite)

            val tempFile = File(rootDir, "${dbFile.name}.tmp")
            tempFile.writeText(content)

            if (dbFile.exists()) {
                dbFile.delete()
            }
            if (!tempFile.renameTo(dbFile)) {
                tempFile.copyTo(dbFile, overwrite = true)
                tempFile.delete()
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun resolveAudioFile(relativePath: String): File {
        val fileName = File(relativePath).name
        return File(audioDir, fileName)
    }

    fun cleanupOrphanAudio(database: RevisionDatabase): List<String> {
        if (!audioDir.exists() || !audioDir.isDirectory) return emptyList()
        val referencedNames = database.cards
            .flatMap { it.audioNotes.orEmpty() }
            .map { File(it.file).name }
            .toSet()

        val deleted = mutableListOf<String>()
        audioDir.listFiles()?.forEach { file ->
            if (file.isFile && file.extension.equals("wav", ignoreCase = true) && file.name !in referencedNames) {
                if (file.delete()) {
                    deleted.add("assets/audio/${file.name}")
                }
            }
        }
        return deleted
    }
}
