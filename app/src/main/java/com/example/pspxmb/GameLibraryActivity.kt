package com.example.pspxmb

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.documentfile.provider.DocumentFile

class GameLibraryActivity : Activity() {
    private data class Game(val title: String, val systemId: String, val systemName: String, val uri: Uri)

    private val systems = linkedMapOf(
        "gb" to "Game Boy", "gbc" to "Game Boy Color", "gba" to "Game Boy Advance",
        "nes" to "NES", "snes" to "Super Nintendo", "nds" to "Nintendo DS",
        "megadrive" to "Mega Drive", "arcade" to "Arcade", "mastersystem" to "Master System",
        "gamegear" to "Game Gear", "ps1" to "PlayStation", "n64" to "Nintendo 64",
        "psp" to "PlayStation Portable", "dreamcast" to "Dreamcast"
    )
    private val extensions = mapOf(
        "gb" to setOf("gb"), "gbc" to setOf("gbc"), "gba" to setOf("gba", "agb"),
        "nes" to setOf("nes", "unf", "unif"), "snes" to setOf("sfc", "smc"),
        "nds" to setOf("nds", "dsi"), "megadrive" to setOf("md", "gen", "smd"),
        "arcade" to setOf("zip"), "mastersystem" to setOf("sms"), "gamegear" to setOf("gg"),
        "ps1" to setOf("cue", "chd", "pbp", "img", "mdf"),
        "n64" to setOf("z64", "n64", "v64"), "psp" to setOf("iso", "cso", "pbp"),
        "dreamcast" to setOf("cdi", "gdi", "chd")
    )

    private val prefs by lazy { getSharedPreferences("game_library", MODE_PRIVATE) }
    private lateinit var folderLabel: TextView
    private lateinit var countLabel: TextView
    private lateinit var systemSpinner: Spinner
    private lateinit var searchField: EditText
    private lateinit var gameList: ListView
    private lateinit var emptyLabel: TextView
    private lateinit var adapter: ArrayAdapter<String>
    private var allGames: List<Game> = emptyList()
    private var visibleGames: List<Game> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        loadSavedFolder()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(14))
            setBackgroundColor(0xFF071837.toInt())
        }
        root.addView(TextView(this).apply {
            text = "Biblioteca de juegos"
            textSize = 23f
            setTextColor(0xFFFFFFFF.toInt())
        })
        folderLabel = TextView(this).apply {
            text = "Carpeta: todavía no seleccionada"
            textSize = 13f
            setTextColor(0xFFCADCF2.toInt())
            setPadding(0, dp(8), 0, dp(10))
        }
        root.addView(folderLabel)

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(Button(this).apply {
            text = "Elegir carpeta"
            isAllCaps = false
            setOnClickListener { chooseFolder() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        buttons.addView(Button(this).apply {
            text = "Volver a buscar"
            isAllCaps = false
            setOnClickListener { scanSavedFolder() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(buttons)

        systemSpinner = Spinner(this)
        systemSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Todas las consolas") + systems.values.toList())
        systemSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                updateVisibleGames()
            }
        }
        root.addView(systemSpinner)

        searchField = EditText(this).apply {
            hint = "Buscar juego por nombre..."
            setSingleLine(true)
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF9FB4D0.toInt())
        }
        searchField.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { updateVisibleGames() }
            override fun afterTextChanged(s: android.text.Editable?) = Unit
        })
        root.addView(searchField)

        countLabel = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFFCADCF2.toInt())
            setPadding(0, dp(4), 0, dp(6))
        }
        root.addView(countLabel)
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        gameList = ListView(this).apply {
            adapter = this@GameLibraryActivity.adapter
            setOnItemClickListener { _, _, position, _ ->
                visibleGames.getOrNull(position)?.let { showGameInfo(it) }
            }
        }
        root.addView(gameList, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        emptyLabel = TextView(this).apply {
            text = "No hay juegos detectados. Selecciona una carpeta que contenga tus ROM."
            textSize = 14f
            setTextColor(0xFFD9E8F7.toInt())
            visibility = View.GONE
            setPadding(dp(8), dp(18), dp(8), dp(18))
        }
        root.addView(emptyLabel)
        root.addView(Button(this).apply {
            text = "Volver al XMB"
            isAllCaps = false
            setOnClickListener { finish() }
        })
        setContentView(root)
    }

    private fun chooseFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_FOLDER)
    }

    @Deprecated("Compatibilidad con Android API 23+")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_FOLDER || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val readFlag = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
        try {
            contentResolver.takePersistableUriPermission(uri, readFlag)
            prefs.edit().putString(KEY_TREE_URI, uri.toString()).apply()
            scanSavedFolder()
        } catch (_: SecurityException) {
            Toast.makeText(this, "Android no permitió conservar el acceso a esa carpeta.", Toast.LENGTH_LONG).show()
        }
    }

    private fun loadSavedFolder() {
        if (prefs.getString(KEY_TREE_URI, null).isNullOrBlank()) {
            folderLabel.text = "Carpeta: todavía no seleccionada"
            updateVisibleGames()
        } else scanSavedFolder()
    }

    private fun scanSavedFolder() {
        val saved = prefs.getString(KEY_TREE_URI, null)
        if (saved.isNullOrBlank()) {
            Toast.makeText(this, "Primero selecciona tu carpeta ROMs.", Toast.LENGTH_SHORT).show()
            return
        }
        val root = DocumentFile.fromTreeUri(this, Uri.parse(saved))
        if (root == null || !root.isDirectory || !root.canRead()) {
            folderLabel.text = "Carpeta: acceso no disponible"
            Toast.makeText(this, "No se pudo leer la carpeta. Selecciónala de nuevo.", Toast.LENGTH_LONG).show()
            return
        }
        folderLabel.text = "Carpeta: §{root.name ?: "ROMs"}"
        val found = mutableListOf<Game>()
        scanDirectory(root, 0, found)
        allGames = found.sortedWith(compareBy<Game> { it.systemName }.thenBy { it.title.lowercase() })
        updateVisibleGames()
        Toast.makeText(this, "Búsqueda terminada: §{allGames.size} juegos detectados.", Toast.LENGTH_SHORT).show()
    }

    private fun scanDirectory(directory: DocumentFile, depth: Int, output: MutableList<Game>) {
        if (depth > MAX_DEPTH || output.size >= MAX_GAMES) return
        val children = runCatching { directory.listFiles() }.getOrElse { emptyArray() }
        for (child in children) {
            if (output.size >= MAX_GAMES) break
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            if (child.isDirectory) scanDirectory(child, depth + 1, output)
            else if (child.isFile) {
                val extension = name.substringAfterLast('.', "").lowercase()
                val systemId = extensions.entries.firstOrNull { extension in it.value }?.key ?: continue
                output.add(Game(name.substringBeforeLast('.', name), systemId,
                    systems[systemId] ?: systemId, child.uri))
            }
        }
    }

    private fun updateVisibleGames() {
        if (!::adapter.isInitialized) return
        val selectedSystem = systemSpinner.selectedItemPosition.takeIf { it > 0 }
            ?.let { systems.keys.elementAtOrNull(it - 1) }
        val query = searchField.text.toString().trim().lowercase()
        visibleGames = allGames.filter { game ->
            (selectedSystem == null || game.systemId == selectedSystem) &&
                (query.isBlank() || game.title.lowercase().contains(query))
        }
        adapter.clear()
        adapter.addAll(visibleGames.map { "§{it.title}  ·  §{it.systemName}" })
        countLabel.text = "§{visibleGames.size} de §{allGames.size} juegos"
        emptyLabel.visibility = if (visibleGames.isEmpty()) View.VISIBLE else View.GONE
        gameList.visibility = if (visibleGames.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun showGameInfo(game: Game) {
        val assigned = getSharedPreferences("emulator_links", MODE_PRIVATE).getString(game.systemId, null)
        val message = if (assigned.isNullOrBlank()) {
            "Sistema: §{game.systemName}\\nNo hay emulador asignado todavía."
        } else {
            "Sistema: §{game.systemName}\\nEmulador asignado: §{assigned}\\n\\nLa apertura directa del archivo llegará en la siguiente etapa, verificando la compatibilidad de cada emulador."
        }
        AlertDialog.Builder(this).setTitle(game.title).setMessage(message)
            .setPositiveButton("Entendido", null).show()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQUEST_FOLDER = 4201
        private const val KEY_TREE_URI = "rom_tree_uri"
        private const val MAX_DEPTH = 12
        private const val MAX_GAMES = 3000
    }
}
