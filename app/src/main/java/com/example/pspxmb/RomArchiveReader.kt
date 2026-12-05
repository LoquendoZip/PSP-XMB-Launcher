package com.example.pspxmb

import android.content.Context
import android.net.Uri
import com.github.junrar.Archive
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipFile
import org.json.JSONArray
import java.security.MessageDigest

/**
 * Lee únicamente el índice de archivos de ZIP, 7Z y RAR.
 * Copia el contenedor a caché porque 7Z y RAR necesitan acceso aleatorio.
 */
internal object RomArchiveReader {
    private const val MAX_ARCHIVE_BYTES = 512L * 1024L * 1024L
    private const val MAX_ENTRIES = 2000
    private const val MAX_ENTRY_NAME = 1024

    fun listEntries(context: Context, uri: Uri, extension: String, fingerprint: String): List<String> {
        val prefs = context.getSharedPreferences("rom_archive_index", Context.MODE_PRIVATE)
        val cacheKey = "entries_" + sha256("${uri}|$extension|$fingerprint")
        prefs.getString(cacheKey, null)?.let { saved ->
            runCatching {
                val json = JSONArray(saved)
                return (0 until json.length()).mapNotNull { index ->
                    json.optString(index).takeIf { it.isNotBlank() }
                }
            }
        }

        val temp = File.createTempFile("rom-index-", ".$extension", context.cacheDir)
        return try {
            copyArchiveToCache(context, uri, temp)
            val entries = when (extension.lowercase()) {
                "zip" -> readZip(temp)
                "7z" -> readSevenZip(temp)
                "rar" -> readRar(temp)
                else -> emptyList()
            }
            // Guarda índices pequeños para que volver a abrir la biblioteca no vuelva
            // a copiar y analizar el mismo contenedor.
            val encoded = JSONArray(entries).toString()
            if (entries.size <= 500 && encoded.length <= 128 * 1024) {
                val keys = prefs.all.keys.filter { it.startsWith("entries_") }
                if (keys.size >= 250) prefs.edit().clear().apply()
                prefs.edit().putString(cacheKey, encoded).apply()
            }
            entries
        } finally {
            temp.delete()
        }
    }

    private fun sha256(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun copyArchiveToCache(context: Context, uri: Uri, destination: File) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("No se pudo abrir el archivo comprimido.")
        input.use { source ->
            FileOutputStream(destination).use { output ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_ARCHIVE_BYTES) {
                        "El archivo comprimido supera el límite de 512 MB para el análisis."
                    }
                    output.write(buffer, 0, count)
                }
            }
        }
    }

    private fun readZip(file: File): List<String> {
        val names = ArrayList<String>()
        ZipFile(file).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements() && names.size < MAX_ENTRIES) {
                val entry = entries.nextElement()
                if (!entry.isDirectory) addSafeName(names, entry.name)
            }
        }
        return names
    }

    private fun readSevenZip(file: File): List<String> {
        val names = ArrayList<String>()
        FileInputStream(file).channel.use { channel ->
            SevenZFile.builder()
                .setSeekableByteChannel(channel)
                .setMaxMemoryLimitKb(64 * 1024)
                .get().use { archive ->
                    var entry = archive.nextEntry
                    while (entry != null && names.size < MAX_ENTRIES) {
                        if (!entry.isDirectory) addSafeName(names, entry.name)
                        entry = archive.nextEntry
                    }
                }
        }
        return names
    }

    private fun readRar(file: File): List<String> {
        val names = ArrayList<String>()
        Archive(file).use { archive ->
            var entry = archive.nextFileHeader()
            while (entry != null && names.size < MAX_ENTRIES) {
                if (!entry.isDirectory) addSafeName(names, entry.fileNameString)
                entry = archive.nextFileHeader()
            }
        }
        return names
    }

    private fun addSafeName(target: MutableList<String>, name: String?) {
        if (name.isNullOrBlank() || name.length > MAX_ENTRY_NAME) return
        // Evita rutas absolutas y segmentos de navegación dentro del archivo.
        val normalized = name.replace('\\', '/')
        if (normalized.startsWith("/") || normalized.split('/').any { it == ".." }) return
        target.add(normalized)
    }
}
