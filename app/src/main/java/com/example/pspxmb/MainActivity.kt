package com.example.pspxmb

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import java.io.File

class MainActivity : Activity() {
    private lateinit var xmbView: XmbView
    private lateinit var themes: ThemeRepository
    private lateinit var sounds: SoundManager

    companion object {
        private const val REQUEST_THEME = 4102
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themes = ThemeRepository(this)
        sounds = SoundManager(this)
        sounds.enabled = themes.soundsEnabled()

        xmbView = XmbView(this, ::onXmbItemSelected)
        setContentView(xmbView)
        applyActiveTheme()
    }


    override fun onResume() {
        super.onResume()
        if (::themes.isInitialized && ::sounds.isInitialized && ::xmbView.isInitialized) {
            xmbView.refreshAndroidApps()
            applyActiveTheme()
        }
    }

    private fun onXmbItemSelected(item: XmbItem) {
        when (item.action) {
            "settings" -> startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
            "appearance" -> startActivity(Intent(this, ThemeManagerActivity::class.java))
            "emulators" -> startActivity(Intent(this, EmulatorManagerActivity::class.java))
            "library" -> startActivity(Intent(this, GameLibraryActivity::class.java))
            "launch_system" -> launchConsole(item)
            "themes" -> startActivity(Intent(this, ThemeManagerActivity::class.java))
            "background" -> showBackgroundMenu()
            "sounds" -> showSoundMenu()
            "import_theme" -> openThemePicker()
            "configure" -> toast("Esta función llegará en una próxima versión.")
            else -> {
                if (!item.packageName.isNullOrBlank()) {
                    try {
                        val launch = packageManager.getLaunchIntentForPackage(item.packageName)
                        if (launch != null) startActivity(launch)
                        else toast("No se encontró esa aplicación instalada.")
                    } catch (_: ActivityNotFoundException) {
                        toast("No se pudo abrir la aplicación.")
                    }
                } else toast("${item.title}: estará disponible próximamente.")
            }
        }
    }

    private fun launchConsole(item: XmbItem) {
        val id = item.packageName ?: return
        val pkg = getSharedPreferences("emulator_links", MODE_PRIVATE).getString(id, null)
        if (pkg.isNullOrBlank()) {
            toast("Configura primero el emulador de ${item.title}.")
            startActivity(Intent(this, EmulatorManagerActivity::class.java))
            return
        }
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) runCatching { startActivity(launch) }
            .onFailure { toast("No se pudo abrir el emulador seleccionado.") }
        else toast("La aplicación asignada ya no está disponible. Vuelve a configurarla.")
    }

    private fun showAppearanceMenu() {
        val options = arrayOf("Administrador de temas", "Fondo y animaciones", "Sonidos")
        AlertDialog.Builder(this)
            .setTitle("Apariencia")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> startActivity(Intent(this, ThemeManagerActivity::class.java))
                    1 -> showBackgroundMenu()
                    2 -> showSoundMenu()
                }
            }.show()
    }

    private fun showThemeManager() {
        val installed = themes.installed()
        val labels = mutableListOf("Tema original · incluido")
        labels += installed.map { "${it.manifest.name} · ${it.manifest.author}" }
        labels += "Importar tema .xmbtheme"
        labels += "Detectar archivo PTF / CTF"
        labels += "Restaurar tema original"

        AlertDialog.Builder(this)
            .setTitle("Administrador de temas")
            .setItems(labels.toTypedArray()) { _, which ->
                when {
                    which == 0 -> {
                        themes.setActive("original_blue")
                        applyActiveTheme()
                    }
                    which in 1..installed.size -> {
                        val id = installed[which - 1].manifest.id
                        themes.setActive(id)
                        applyActiveTheme()
                    }
                    which == installed.size + 1 -> openThemePicker()
                    which == installed.size + 2 -> openLegacyThemePicker()
                    else -> {
                        themes.setActive("original_blue")
                        applyActiveTheme()
                    }
                }
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    private fun openThemePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/zip"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "application/zip", "application/x-zip-compressed", "application/octet-stream"
            ))
        }
        startActivityForResult(intent, REQUEST_THEME)
    }

    private fun openLegacyThemePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "application/octet-stream", "application/x-ptf", "application/x-ctf"
            ))
        }
        startActivityForResult(intent, REQUEST_THEME)
    }

    @Deprecated("Kept for broad Android API compatibility in this prototype")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_THEME || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        val name = queryDisplayName(uri).lowercase()
        if (name.endsWith(".ptf") || name.endsWith(".ctf")) {
            toast("Formato detectado: ${name.substringAfterLast('.') .uppercase()}. En esta versión se reconoce el archivo, pero su lectura y conversión aún no están implementadas. El tema actual no se modificó.")
            return
        }
        runCatching {
            val id = themes.importTheme(uri)
            themes.setActive(id)
            applyActiveTheme()
            toast("Tema instalado: $id")
        }.onFailure { toast("No se pudo instalar: ${it.message ?: "archivo no válido"}") }
    }

    private fun queryDisplayName(uri: Uri): String {
        var result = uri.lastPathSegment ?: "theme"
        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0) result = cursor.getString(index) ?: result
            }
        }
        return result
    }

    private fun showBackgroundMenu() {
        val options = arrayOf("Ondas animadas", "Fondo estático del tema")
        AlertDialog.Builder(this).setTitle("Fondo")
            .setSingleChoiceItems(options, if (themes.backgroundMode() == "static") 1 else 0) { dialog, which ->
                themes.setBackgroundMode(if (which == 1) "static" else "waves")
                applyActiveTheme()
                dialog.dismiss()
            }.setNegativeButton("Cerrar", null).show()
    }

    private fun showSoundMenu() {
        val enabled = themes.soundsEnabled()
        AlertDialog.Builder(this).setTitle("Sonidos")
            .setMessage("Efectos de navegación ligeros. Los temas pueden incluir sonidos propios OGG.")
            .setPositiveButton(if (enabled) "Silenciar" else "Activar") { _, _ ->
                themes.setSoundsEnabled(!enabled)
                sounds.enabled = !enabled
                toast(if (!enabled) "Sonidos activados." else "Sonidos silenciados.")
            }.setNegativeButton("Cerrar", null).show()
    }

    private fun applyActiveTheme() {
        val id = themes.activeId()
        val entry = themes.find(id)
        val manifest = entry?.manifest
        val background = manifest?.background?.let { File(entry.directory, it) }
            ?.takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.absolutePath) }

        xmbView.setTheme(
            primary = manifest?.primary ?: 0xFF168BEA.toInt(),
            secondary = manifest?.secondary ?: 0xFF061A45.toInt(),
            text = manifest?.text ?: android.graphics.Color.WHITE,
            background = background,
            staticBackground = themes.backgroundMode() == "static"
        )

        sounds.enabled = themes.soundsEnabled()
        sounds.clearCustom()
        if (entry != null) {
            sounds.loadCustom("move", manifest?.moveSound?.let { File(entry.directory, it) })
            sounds.loadCustom("select", manifest?.selectSound?.let { File(entry.directory, it) })
            sounds.loadCustom("back", manifest?.backSound?.let { File(entry.directory, it) })
        }
    }

    private fun toast(message: String) =
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    override fun onDestroy() {
        if (::sounds.isInitialized) sounds.release()
        super.onDestroy()
    }
}
