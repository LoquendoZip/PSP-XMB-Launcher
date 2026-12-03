package com.example.pspxmb

import android.content.Context
import android.graphics.Color
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.zip.ZipFile

/**
 * Installs only the launcher's own .xmbtheme packages.
 * PTF/CTF are identified but deliberately not unpacked or applied in this release.
 */
class ThemeRepository(private val context: Context) {
    private val root = File(context.filesDir, "themes").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    fun installed(): List<ThemeEntry> {
        val result = mutableListOf<ThemeEntry>()
        root.listFiles()?.filter { it.isDirectory }?.forEach { dir ->
            runCatching { readEntry(dir) }.getOrNull()?.let(result::add)
        }
        return result.sortedBy { it.manifest.name.lowercase() }
    }

    fun activeId(): String = prefs.getString("active_theme", "original_blue") ?: "original_blue"

    fun setActive(id: String) {
        prefs.edit().putString("active_theme", id).apply()
    }

    fun backgroundMode(): String =
        prefs.getString("background_mode", "waves") ?: "waves"

    fun setBackgroundMode(mode: String) {
        prefs.edit().putString("background_mode", mode).apply()
    }

    fun soundsEnabled(): Boolean = prefs.getBoolean("sounds_enabled", true)

    fun setSoundsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("sounds_enabled", enabled).apply()
    }

    fun importTheme(uri: Uri): String {
        val temp = File(context.cacheDir, "theme-${UUID.randomUUID()}.zip")
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "No se pudo leer el archivo." }.use { source ->
                temp.outputStream().use { target -> source.copyTo(target) }
            }
        }
        require(temp.length() in 1..(20L * 1024L * 1024L)) {
            "El paquete está vacío o supera el límite de 20 MB."
        }

        var parsedManifest: ThemeManifest? = null
        val extractDir = File(root, "import-${UUID.randomUUID()}")
        extractDir.mkdirs()
        try {
            ZipFile(temp).use { zip ->
                val entry = zip.getEntry("manifest.json")
                    ?: throw IllegalArgumentException("Falta manifest.json.")
                require(!entry.isDirectory && entry.size in 1..(64L * 1024L)) {
                    "El manifiesto no es válido."
                }
                val json = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                parsedManifest = parseManifest(JSONObject(json))

                var total = 0L
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val item = entries.nextElement()
                    val name = item.name.replace('\\', '/')
                    require(!name.startsWith("/") && name.split('/').none { it == ".." }) {
                        "El paquete contiene una ruta no permitida."
                    }
                    if (item.isDirectory) continue
                    total += item.size.coerceAtLeast(0)
                    require(total <= 40L * 1024L * 1024L) {
                        "Los recursos extraídos superan 40 MB."
                    }
                    val output = File(extractDir, name).canonicalFile
                    require(output.path.startsWith(extractDir.canonicalPath + File.separator)) {
                        "Ruta de archivo no permitida."
                    }
                    output.parentFile?.mkdirs()
                    zip.getInputStream(item).use { input ->
                        output.outputStream().use { out -> input.copyTo(out) }
                    }
                }
            }

            // Confirm that referenced assets exist before registering the theme.
            val manifest = requireNotNull(parsedManifest) { "No se pudo leer el manifiesto." }
            listOf(manifest.background, manifest.moveSound, manifest.selectSound,
                manifest.backSound, manifest.font).filterNotNull().forEach { relative ->
                val asset = File(extractDir, relative).canonicalFile
                require(asset.path.startsWith(extractDir.canonicalPath + File.separator) &&
                    asset.isFile) { "Falta un recurso indicado en manifest.json: $relative" }
            }

            val finalDir = File(root, manifest.id)
            val backupDir = File(root, "backup-${UUID.randomUUID()}")
            if (finalDir.exists()) {
                require(finalDir.renameTo(backupDir)) {
                    "No se pudo preparar la actualización del tema existente."
                }
            }
            val installed = extractDir.renameTo(finalDir) ||
                runCatching { extractDir.copyRecursively(finalDir, overwrite = true); true }.getOrDefault(false)
            if (!installed) {
                finalDir.deleteRecursively()
                if (backupDir.exists()) backupDir.renameTo(finalDir)
                throw IllegalStateException("No se pudo finalizar la instalación del tema.")
            }
            backupDir.deleteRecursively()
            extractDir.deleteRecursively()
            return manifest.id
        } catch (e: Exception) {
            extractDir.deleteRecursively()
            throw e
        } finally {
            temp.delete()
        }
    }

    fun deleteTheme(id: String) {
        require(id != "original_blue") { "El tema original no se puede eliminar." }
        if (activeId() == id) setActive("original_blue")
        File(root, id).deleteRecursively()
    }

    fun find(id: String): ThemeEntry? {
        if (id == "original_blue") return null
        return installed().firstOrNull { it.manifest.id == id }
    }

    private fun readEntry(dir: File): ThemeEntry {
        val jsonFile = File(dir, "manifest.json")
        val json = JSONObject(jsonFile.readText())
        return ThemeEntry(parseManifest(json), dir)
    }

    private fun parseManifest(json: JSONObject): ThemeManifest {
        val id = json.optString("id")
        require(id.matches(Regex("[a-zA-Z0-9_-]{1,40}"))) { "Identificador de tema no válido." }
        val colors = json.optJSONObject("colors") ?: JSONObject()
        fun color(key: String, fallback: Int): Int =
            runCatching { Color.parseColor(colors.optString(key)) }.getOrDefault(fallback)
        val animation = json.optJSONObject("animation")
        val sounds = json.optJSONObject("sounds")
        val fonts = json.optJSONObject("fonts")
        fun safePath(value: String?): String? {
            if (value.isNullOrBlank()) return null
            val normalized = value.replace('\\', '/')
            require(!normalized.startsWith("/") && normalized.split('/').none { it == ".." }) {
                "Ruta de recurso no válida."
            }
            return normalized
        }
        return ThemeManifest(
            id = id,
            name = json.optString("name", id).ifBlank { id }.take(60),
            author = json.optString("author", "Desconocido").take(60),
            version = json.optInt("version", 1),
            background = safePath(json.optString("background").takeIf { it.isNotBlank() }),
            animation = animation?.optString("type", "waves") ?: "waves",
            primary = color("primary", Color.rgb(22, 139, 234)),
            secondary = color("secondary", Color.rgb(6, 26, 69)),
            text = color("text", Color.WHITE),
            moveSound = safePath(sounds?.optString("move")?.takeIf { !it.isNullOrBlank() }),
            selectSound = safePath(sounds?.optString("select")?.takeIf { !it.isNullOrBlank() }),
            backSound = safePath(sounds?.optString("back")?.takeIf { !it.isNullOrBlank() }),
            font = safePath(fonts?.optString("main")?.takeIf { !it.isNullOrBlank() })
        )
    }
}
