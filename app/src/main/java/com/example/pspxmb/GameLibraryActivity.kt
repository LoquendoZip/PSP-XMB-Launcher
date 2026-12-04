package com.example.pspxmb

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.documentfile.provider.DocumentFile
import java.util.ArrayDeque
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future

class GameLibraryActivity : Activity() {
    private data class Game(val title: String, val systemId: String, val systemName: String, val uri: Uri)
    private data class ScanResult(
        val games: List<Game>,
        val visitedEntries: Int,
        val unreadableFolders: Int,
        val limitReached: Boolean
    )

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
        "ps1" to setOf("cue", "img", "mdf"),
        "n64" to setOf("z64", "n64", "v64"), "psp" to setOf("iso", "cso"),
        "dreamcast" to setOf("cdi", "gdi")
    )

    private val prefs by lazy { getSharedPreferences("game_library", MODE_PRIVATE) }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scanExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var scanTask: Future<*>? = null
    private var scanGeneration = 0

    private lateinit var folderLabel: TextView
    private lateinit var countLabel: TextView
    private lateinit var systemSpinner: Spinner
    private lateinit var searchField: EditText
    private lateinit var gameList: ListView
    private lateinit var emptyLabel: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var chooseButton: Button
    private lateinit var rescanButton: Button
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
        chooseButton = Button(this).apply {
            text = "Elegir carpeta"
            isAllCaps = false
            setOnClickListener { chooseFolder() }
        }
        buttons.addView(chooseButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        rescanButton = Button(this).apply {
            text = "Volver a buscar"
            isAllCaps = false
            setOnClickListener { scanSavedFolder() }
        }
        buttons.addView(rescanButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(buttons)

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            visibility = View.GONE
        }
        root.addView(progressBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4)))

        systemSpinner = Spinner(this)
        systemSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf("Todas las consolas") + systems.values.toList()
        )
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
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                updateVisibleGames()
            }
            override fun afterTextChanged(s: android.text.Editable?) = Unit
        })
        root.addView(searchField)

        countLabel = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFFCADCF2.toInt())
            setPadding(0, dp(4), 0, dp(6))
        }
        root.addView(countLabel)

        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf<String>())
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
        if (readFlag == 0) {
            Toast.makeText(this, "Android no concedió permiso de lectura para esa carpeta.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            contentResolver.takePersistableUriPermission(uri, readFlag)
            prefs.edit().putString(KEY_TREE_URI, uri.toString()).apply()
            scanSavedFolder()
        } catch (_: SecurityException) {
            Toast.makeText(this, "Android no permitió conservar el acceso a esa carpeta.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo guardar el acceso a esa carpeta.", Toast.LENGTH_LONG).show()
        }
    }

    private fun loadSavedFolder() {
        if (prefs.getString(KEY_TREE_URI, null).isNullOrBlank()) {
            folderLabel.text = "Carpeta: todavía no seleccionada"
            updateVisibleGames()
        } else {
            scanSavedFolder()
        }
    }

    private fun scanSavedFolder() {
        val saved = prefs.getString(KEY_TREE_URI, null)
        if (saved.isNullOrBlank()) {
            Toast.makeText(this, "Primero selecciona tu carpeta ROMs.", Toast.LENGTH_SHORT).show()
            return
        }

        val treeUri = runCatching { Uri.parse(saved) }.getOrNull()
        if (treeUri == null) {
            showFolderError("La ubicación guardada no es válida. Selecciona la carpeta otra vez.")
            return
        }

        scanTask?.cancel(true)
        val generation = ++scanGeneration
        progressBar.visibility = View.VISIBLE
        chooseButton.isEnabled = false
        rescanButton.isEnabled = false
        folderLabel.text = "Carpeta: preparando búsqueda..."
        countLabel.text = "Analizando archivos en segundo plano..."
        emptyLabel.visibility = View.GONE

        scanTask = scanExecutor.submit {
            val root = runCatching { DocumentFile.fromTreeUri(this, treeUri) }.getOrNull()
            if (root == null || !safeIsDirectory(root) || !safeCanRead(root)) {
                mainHandler.post {
                    if (generation == scanGeneration && !isFinishing) {
                        finishScanUi()
                        showFolderError("No se pudo acceder a esa carpeta. Comprueba el permiso y selecciónala de nuevo.")
                    }
                }
                return@submit
            }

            val folderName = runCatching { root.name }.getOrNull() ?: "ROMs"
            val result = scanTree(root)

            mainHandler.post {
                if (generation != scanGeneration || isFinishing || isDestroyed) return@post
                allGames = result.games.sortedWith(
                    compareBy<Game> { it.systemName }.thenBy { it.title.lowercase(Locale.ROOT) }
                )
                folderLabel.text = "Carpeta: $folderName"
                finishScanUi()
                updateVisibleGames()

                val summary = buildString {
                    append("Búsqueda terminada: ")
                    append(allGames.size)
                    append(" juegos detectados.")
                    if (result.limitReached) append(" Se alcanzó el límite de seguridad.")
                    if (result.unreadableFolders > 0) append(" Carpetas sin acceso: ${result.unreadableFolders}.")
                }
                Toast.makeText(this, summary, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun scanTree(root: DocumentFile): ScanResult {
        val games = mutableListOf<Game>()
        // El sistema se hereda desde la carpeta reconocida más cercana.
        val pending = ArrayDeque<Triple<DocumentFile, Int, String?>>()
        pending.add(Triple(root, 0, systemFromFolderName(runCatching { root.name }.getOrNull())))
        var visited = 0
        var unreadable = 0

        while (pending.isNotEmpty() && visited < MAX_ENTRIES && games.size < MAX_GAMES) {
            if (Thread.currentThread().isInterrupted) break
            val (directory, depth, inheritedSystem) = pending.removeLast()
            val children = try {
                directory.listFiles()
            } catch (_: Exception) {
                unreadable++
                continue
            }

            for (child in children) {
                if (Thread.currentThread().isInterrupted) break
                visited++
                if (visited >= MAX_ENTRIES || games.size >= MAX_GAMES) break

                val name = runCatching { child.name }.getOrNull() ?: continue
                if (name.startsWith(".")) continue

                when {
                    safeIsDirectory(child) -> {
                        if (depth < MAX_DEPTH) {
                            val folderSystem = systemFromFolderName(name) ?: inheritedSystem
                            pending.add(Triple(child, depth + 1, folderSystem))
                        }
                    }
                    safeIsFile(child) -> {
                        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        // Una carpeta reconocida manda; la extensión valida que el archivo corresponda.
                        val systemId = if (inheritedSystem != null) {
                            inheritedSystem.takeIf { extension in extensions[it].orEmpty() }
                        } else {
                            extensions.entries.firstOrNull { extension in it.value }?.key
                        } ?: continue
                        games.add(
                            Game(
                                name.substringBeforeLast('.', name),
                                systemId,
                                systems[systemId] ?: systemId,
                                child.uri
                            )
                        )
                    }
                }
            }
        }

        val limitReached = visited >= MAX_ENTRIES || games.size >= MAX_GAMES || pending.isNotEmpty()
        return ScanResult(games, visited, unreadable, limitReached)
    }

    private fun systemFromFolderName(folderName: String?): String? {
        val normalized = folderName
            ?.lowercase(Locale.ROOT)
            ?.filter { it.isLetterOrDigit() }
            ?: return null

        return when (normalized) {
            "gb", "gameboy" -> "gb"
            "gbc", "gameboycolor" -> "gbc"
            "gba", "gameboyadvance" -> "gba"
            "nes", "famicom" -> "nes"
            "snes", "supernintendo", "superfamicom" -> "snes"
            "nds", "ds", "nintendods" -> "nds"
            "megadrive", "genesis", "segagenesis" -> "megadrive"
            "arcade", "mame", "fbneo", "finalburnneo" -> "arcade"
            "mastersystem", "sega8bit" -> "mastersystem"
            "gamegear", "segagamegear" -> "gamegear"
            "ps1", "psx", "playstation", "playstation1" -> "ps1"
            "n64", "nintendo64" -> "n64"
            "psp", "playstationportable", "sonypsp" -> "psp"
            "dreamcast", "segadreamcast" -> "dreamcast"
            else -> null
        }
    }

    private fun safeIsDirectory(file: DocumentFile): Boolean =
        runCatching { file.isDirectory }.getOrDefault(false)

    private fun safeIsFile(file: DocumentFile): Boolean =
        runCatching { file.isFile }.getOrDefault(false)

    private fun safeCanRead(file: DocumentFile): Boolean =
        runCatching { file.canRead() }.getOrDefault(false)

    private fun finishScanUi() {
        progressBar.visibility = View.GONE
        chooseButton.isEnabled = true
        rescanButton.isEnabled = true
    }

    private fun showFolderError(message: String) {
        folderLabel.text = "Carpeta: acceso no disponible"
        countLabel.text = "No se pudo analizar la carpeta."
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun updateVisibleGames() {
        if (!::adapter.isInitialized) return
        val selectedSystem = systemSpinner.selectedItemPosition.takeIf { it > 0 }
            ?.let { systems.keys.elementAtOrNull(it - 1) }
        val query = searchField.text.toString().trim().lowercase(Locale.ROOT)
        visibleGames = allGames.filter { game ->
            (selectedSystem == null || game.systemId == selectedSystem) &&
                (query.isBlank() || game.title.lowercase(Locale.ROOT).contains(query))
        }
        adapter.clear()
        adapter.addAll(visibleGames.map { "${it.title}  ·  ${it.systemName}" })
        countLabel.text = "${visibleGames.size} de ${allGames.size} juegos"
        emptyLabel.visibility = if (visibleGames.isEmpty()) View.VISIBLE else View.GONE
        gameList.visibility = if (visibleGames.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun showGameInfo(game: Game) {
        val assigned = getSharedPreferences("emulator_links", MODE_PRIVATE)
            .getString(game.systemId, null)
        val message = if (assigned.isNullOrBlank()) {
            "Sistema: ${game.systemName}\nNo hay emulador asignado todavía."
        } else {
            "Sistema: ${game.systemName}\nEmulador asignado: $assigned\n\nLa apertura directa del archivo llegará en la siguiente etapa, verificando la compatibilidad de cada emulador."
        }
        AlertDialog.Builder(this).setTitle(game.title).setMessage(message)
            .setPositiveButton("Entendido", null).show()
    }

    override fun onDestroy() {
        scanGeneration++
        scanTask?.cancel(true)
        scanExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQUEST_FOLDER = 4201
        private const val KEY_TREE_URI = "rom_tree_uri"
        private const val MAX_DEPTH = 10
        private const val MAX_ENTRIES = 20000
        private const val MAX_GAMES = 3000
    }
}
