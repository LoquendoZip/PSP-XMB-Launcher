package com.example.pspxmb

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class EmulatorManagerActivity : Activity() {
    private data class Emulator(
        val id: String, val name: String, val developer: String,
        val packages: List<String>, val systems: List<String>,
        val formats: List<String>, val playStore: String,
        val source: String, val notes: String
    )

    private val consoles = linkedMapOf(
        "gb" to "Game Boy", "gbc" to "Game Boy Color", "gba" to "Game Boy Advance",
        "nes" to "Nintendo Entertainment System", "snes" to "Super Nintendo",
        "nds" to "Nintendo DS", "megadrive" to "Mega Drive", "arcade" to "Arcade",
        "mastersystem" to "Master System", "gamegear" to "Game Gear",
        "ps1" to "PlayStation", "n64" to "Nintendo 64",
        "psp" to "PlayStation Portable", "dreamcast" to "Dreamcast"
    )

    private val prefs by lazy { getSharedPreferences("emulator_links", MODE_PRIVATE) }
    private val folderPrefs by lazy { getSharedPreferences("game_library", MODE_PRIVATE) }
    private var pendingFolderSystem: String? = null
    private val catalogPrefs by lazy { getSharedPreferences("emulator_catalog", MODE_PRIVATE) }
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var list: LinearLayout
    private var catalog: List<Emulator> = emptyList()
    private var catalogUpdatedAt = "Incluido en la aplicación"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        catalog = loadBundledCatalog()
        buildScreen()
        refreshList()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(14))
            setBackgroundColor(0xFF071837.toInt())
        }
        root.addView(TextView(this).apply {
            text = "XMB Emulator Hub"
            textSize = 23f
            setTextColor(-1)
        })
        root.addView(TextView(this).apply {
            text = "Catálogo de emuladores Android. Las aplicaciones normales se muestran por separado en la categoría Aplicaciones del XMB."
            textSize = 13f
            setTextColor(0xFFCADCF2.toInt())
            setPadding(0, dp(6), 0, dp(8))
        })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply {
            text = "Actualizar catálogo"
            isAllCaps = false
            setOnClickListener { updateRemoteCatalog() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(Button(this).apply {
            text = "Volver a buscar"
            isAllCaps = false
            setOnClickListener { refreshList() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(actions)
        root.addView(TextView(this).apply {
            text = "Consolas: asigna un emulador instalado y compatible."
            textSize = 14f
            setTextColor(0xFFCADCF2.toInt())
            setPadding(0, dp(8), 0, dp(5))
        })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(list) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(Button(this).apply {
            text = "Volver"
            isAllCaps = false
            setOnClickListener { finish() }
        })
        setContentView(root)
    }

    private fun refreshList() {
        list.removeAllViews()
        val installed = installedEmulators()
        list.addView(sectionTitle("EMULADORES DETECTADOS: ${installed.size}"))
        if (installed.isEmpty()) {
            list.addView(infoText("No se detectaron emuladores del catálogo instalados."))
        } else {
            installed.forEach { emulator ->
                list.addView(infoText("✓ ${emulator.name}  ·  ${emulator.systems.mapNotNull { consoles[it] }.joinToString(", ")}"))
            }
        }
        list.addView(sectionTitle("ASIGNACIÓN POR CONSOLA"))
        consoles.forEach { (id, name) ->
            val pkg = prefs.getString(id, null)
            val selected = catalog.firstOrNull { pkg != null && pkg in it.packages }
            val label = selected?.name ?: if (pkg == null) "Sin asignar" else "Emulador no disponible"
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            row.addView(Button(this).apply {
                text = "$name\n$label"
                isAllCaps = false
                setOnClickListener { chooseEmulator(id, name) }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f))
            val folderSaved = !folderPrefs.getString("rom_tree_$id", null).isNullOrBlank()
            row.addView(Button(this).apply {
                text = if (folderSaved) "Carpeta ROM ✓" else "Carpeta ROM"
                isAllCaps = false
                setOnClickListener { showFolderOptions(id, name) }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            list.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
        }
        list.addView(sectionTitle("CATÁLOGO COMPLETO: ${catalog.size}"))
        list.addView(infoText("Catálogo: $catalogUpdatedAt. Los emuladores no instalados también se muestran."))
        catalog.forEach { emulator ->
            val packageName = emulator.packages.firstOrNull { isPackageInstalled(it) }
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(8))
                setBackgroundColor(0xFF102A50.toInt())
            }
            card.addView(TextView(this).apply {
                text = emulator.name + if (packageName != null) "  ·  INSTALADO" else "  ·  NO INSTALADO"
                textSize = 16f
                setTextColor(if (packageName != null) 0xFF83E6A2.toInt() else -1)
            })
            card.addView(infoText("Desarrollador: ${emulator.developer}\nSistemas: ${emulator.systems.mapNotNull { consoles[it] }.joinToString(", ")}\nFormatos: ${emulator.formats.joinToString(", ")}\nOrigen: ${emulator.source}\n${emulator.notes}"))
            card.addView(Button(this).apply {
                text = if (packageName != null) "Abrir emulador" else "Ver fuente oficial"
                isAllCaps = false
                setOnClickListener {
                    if (packageName != null) {
                        val launch = packageManager.getLaunchIntentForPackage(packageName)
                        if (launch != null) runCatching { startActivity(launch) }
                            .onFailure { toast("No se pudo abrir el emulador.") }
                    } else openUrl(emulator.playStore)
                }
            })
            list.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) })
        }
    }

    private fun showFolderOptions(systemId: String, systemName: String) {
        val saved = folderPrefs.getString("rom_tree_$systemId", null)
        AlertDialog.Builder(this)
            .setTitle("Carpeta ROM · $systemName")
            .setMessage(if (saved.isNullOrBlank())
                "No hay una carpeta independiente configurada para este sistema."
            else "Este sistema ya tiene una carpeta independiente guardada.")
            .setPositiveButton("Elegir carpeta") { _, _ -> chooseSystemRomFolder(systemId) }
            .setNeutralButton("Quitar carpeta") { _, _ ->
                folderPrefs.edit().remove("rom_tree_$systemId").apply()
                refreshList()
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    private fun chooseSystemRomFolder(systemId: String) {
        pendingFolderSystem = systemId
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_ROM_FOLDER)
    }

    @Deprecated("Compatibilidad con Android API 23+")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_ROM_FOLDER) return
        if (resultCode != RESULT_OK) {
            pendingFolderSystem = null
            return
        }
        val uri = data?.data ?: run { pendingFolderSystem = null; return }
        val systemId = pendingFolderSystem ?: return
        val readFlags = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
        if (readFlags == 0) {
            pendingFolderSystem = null
            Toast.makeText(this, "Android no concedió permiso de lectura.", Toast.LENGTH_LONG).show()
            return
        }
        runCatching {
            contentResolver.takePersistableUriPermission(uri, readFlags)
            folderPrefs.edit().putString("rom_tree_$systemId", uri.toString()).apply()
        }.onSuccess {
            Toast.makeText(this, "Carpeta de ROM guardada para $systemId.", Toast.LENGTH_SHORT).show()
            refreshList()
        }.onFailure {
            Toast.makeText(this, "No se pudo guardar el permiso de esa carpeta.", Toast.LENGTH_LONG).show()
        }
        pendingFolderSystem = null
    }

    private fun chooseEmulator(systemId: String, systemName: String) {
        val rows = mutableListOf<Pair<String, String?>>()
        rows.add("Sin asignar" to null)
        catalog.filter { systemId in it.systems }.forEach { emulator ->
            emulator.packages.filter { isPackageInstalled(it) }.forEach { pkg ->
                rows.add("${emulator.name}  ·  instalado" to pkg)
            }
        }
        if (rows.size == 1) {
            AlertDialog.Builder(this).setTitle(systemName)
                .setMessage("No hay emuladores compatibles de este catálogo instalados. Consulta el catálogo para ver las opciones.")
                .setPositiveButton("Entendido", null).show()
            return
        }
        AlertDialog.Builder(this).setTitle("Emulador para $systemName")
            .setItems(rows.map { it.first }.toTypedArray()) { _, which ->
                val pkg = rows[which].second
                if (pkg == null) prefs.edit().remove(systemId).apply()
                else prefs.edit().putString(systemId, pkg).apply()
                refreshList()
                Toast.makeText(this, "Configuración guardada.", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun installedEmulators(): List<Emulator> =
        catalog.filter { emulator -> emulator.packages.any { isPackageInstalled(it) } }

    private fun isPackageInstalled(pkg: String): Boolean = runCatching {
        packageManager.getApplicationInfo(pkg, 0)
        packageManager.getLaunchIntentForPackage(pkg) != null
    }.getOrDefault(false)

    private fun loadBundledCatalog(): List<Emulator> {
        val fallback = assets.open("emulators.json").bufferedReader().use { it.readText() }
        val raw = catalogPrefs.getString("json", null) ?: fallback
        return runCatching { parseCatalog(raw) }.getOrElse { parseCatalog(fallback) }
    }

    private fun parseCatalog(raw: String): List<Emulator> {
        val root = JSONObject(raw)
        val array = root.getJSONArray("emulators")
        val parsed = (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            fun strings(key: String): List<String> {
                val values = item.optJSONArray(key) ?: return emptyList()
                return (0 until values.length()).map { values.getString(it) }
            }
            Emulator(item.getString("id"), item.getString("name"),
                item.optString("developer"), strings("packages"), strings("systems"),
                strings("formats"), item.optString("playStore"), item.optString("source"),
                item.optString("notes"))
        }
        require(parsed.isNotEmpty()) { "Catálogo vacío" }
        catalogUpdatedAt = root.optString("updatedAt", "Sin fecha")
        return parsed
    }

    private fun updateRemoteCatalog() {
        Toast.makeText(this, "Buscando actualizaciones del catálogo...", Toast.LENGTH_SHORT).show()
        executor.execute {
            val result = runCatching {
                val connection = (URL(CATALOG_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    requestMethod = "GET"
                }
                try {
                    if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
                    connection.inputStream.bufferedReader().use { it.readText() }
                } finally { connection.disconnect() }
            }
            runOnUiThread {
                result.onSuccess { raw ->
                    runCatching {
                        val parsed = parseCatalog(raw)
                        catalogPrefs.edit().putString("json", raw).apply()
                        catalog = parsed
                        refreshList()
                        toast("Catálogo actualizado.")
                    }.onFailure { toast("El catálogo recibido no es válido; se conserva el anterior.") }
                }.onFailure { toast("Sin conexión. Se conserva el catálogo disponible.") }
            }
        }
    }

    private fun openUrl(url: String) {
        if (url.isBlank()) return
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { toast("No se pudo abrir el enlace.") }
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value
        textSize = 13f
        setTextColor(0xFF69B7FF.toInt())
        setPadding(0, dp(12), 0, dp(5))
    }

    private fun infoText(value: String) = TextView(this).apply {
        text = value
        textSize = 12f
        setTextColor(0xFFCADCF2.toInt())
        setPadding(dp(3), dp(4), dp(3), dp(6))
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_ROM_FOLDER = 6202
        private const val CATALOG_URL = "https://raw.githubusercontent.com/LoquendoZip/PSP-XMB-Launcher/main/catalog/emulators.json"
    }
}