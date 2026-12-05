package com.example.pspxmb

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.documentfile.provider.DocumentFile
import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque
import java.util.Locale
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future

class GameLibraryActivity : Activity() {
    private data class Game(val title: String, val systemId: String, val systemName: String, val uri: Uri, val archiveEntry: String? = null)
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
        "ps1" to setOf("cue", "img", "mdf", "iso", "chd"),
        "n64" to setOf("z64", "n64", "v64"), "psp" to setOf("iso", "cso", "pbp"),
        "dreamcast" to setOf("cdi", "gdi", "chd")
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
    private lateinit var foldersButton: Button
    private lateinit var adapter: ArrayAdapter<String>
    private var pendingSystemFolder: String? = null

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

        foldersButton = Button(this).apply {
            text = "Carpetas independientes por sistema"
            isAllCaps = false
            setOnClickListener { showSystemFolderSettings() }
        }
        root.addView(foldersButton)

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
                prefs.edit().putInt(KEY_LAST_SYSTEM, position).apply()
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
                prefs.edit().putString(KEY_LAST_SEARCH, s?.toString().orEmpty()).apply()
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
        // Restaura la vista anterior sin esperar al análisis de las carpetas.
        val lastSystem = prefs.getInt(KEY_LAST_SYSTEM, 0).coerceIn(0, systems.size)
        systemSpinner.setSelection(lastSystem, false)
        searchField.setText(prefs.getString(KEY_LAST_SEARCH, "").orEmpty())
    }

    private fun chooseFolder() {
        pendingSystemFolder = null
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_FOLDER)
    }

    private fun showSystemFolderSettings() {
        val labels = systems.map { (id, name) ->
            val saved = prefs.getString(systemFolderKey(id), null)
            "$name — " + if (saved.isNullOrBlank()) "Sin carpeta propia" else "Carpeta configurada"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Carpetas ROM por sistema")
            .setItems(labels) { _, which ->
                val systemId = systems.keys.elementAtOrNull(which) ?: return@setItems
                AlertDialog.Builder(this)
                    .setTitle(systems[systemId])
                    .setMessage("Selecciona una carpeta exclusiva para este sistema. Sus ROM se añadirán a la biblioteca junto con las de la carpeta principal.")
                    .setPositiveButton("Elegir carpeta") { _, _ -> chooseSystemFolder(systemId) }
                    .setNeutralButton("Quitar carpeta") { _, _ ->
                        prefs.edit().remove(systemFolderKey(systemId)).apply()
                        scanSavedFolder()
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }.setNegativeButton("Cerrar", null).show()
    }

    private fun chooseSystemFolder(systemId: String) {
        pendingSystemFolder = systemId
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_SYSTEM_FOLDER)
    }

    @Deprecated("Compatibilidad con Android API 23+")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode !in listOf(REQUEST_FOLDER, REQUEST_SYSTEM_FOLDER) || resultCode != RESULT_OK) {
            if (requestCode == REQUEST_SYSTEM_FOLDER) pendingSystemFolder = null
            return
        }
        val uri = data?.data ?: return
        val readFlag = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
        if (readFlag == 0) {
            Toast.makeText(this, "Android no concedió permiso de lectura para esa carpeta.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            contentResolver.takePersistableUriPermission(uri, readFlag)
            val systemId = pendingSystemFolder
            if (requestCode == REQUEST_SYSTEM_FOLDER && systemId != null) {
                prefs.edit().putString(systemFolderKey(systemId), uri.toString()).apply()
                pendingSystemFolder = null
                Toast.makeText(this, "Carpeta de ${systems[systemId]} guardada.", Toast.LENGTH_SHORT).show()
            } else {
                prefs.edit().putString(KEY_TREE_URI, uri.toString()).apply()
            }
            scanSavedFolder()
        } catch (_: SecurityException) {
            Toast.makeText(this, "Android no permitió conservar el acceso a esa carpeta.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo guardar el acceso a esa carpeta.", Toast.LENGTH_LONG).show()
        }
    }

    private fun loadSavedFolder() {
        val hasMain = !prefs.getString(KEY_TREE_URI, null).isNullOrBlank()
        val hasSystem = systems.keys.any { !prefs.getString(systemFolderKey(it), null).isNullOrBlank() }
        if (!hasMain && !hasSystem) {
            folderLabel.text = "Carpetas: todavía no configuradas"
            updateVisibleGames()
        } else {
            scanSavedFolder()
        }
    }

    private fun scanSavedFolder() {
        val roots = mutableListOf<Pair<Uri, String?>>()
        prefs.getString(KEY_TREE_URI, null)?.takeIf { it.isNotBlank() }?.let {
            runCatching { Uri.parse(it) }.getOrNull()?.let { uri -> roots.add(uri to null) }
        }
        systems.keys.forEach { systemId ->
            prefs.getString(systemFolderKey(systemId), null)?.takeIf { it.isNotBlank() }?.let {
                runCatching { Uri.parse(it) }.getOrNull()?.let { uri -> roots.add(uri to systemId) }
            }
        }
        val uniqueRoots = roots.distinctBy { it.first.toString() }
        val rootSignature = uniqueRoots.joinToString("|") { "${it.first}#${it.second.orEmpty()}" }
        loadCachedIndex(rootSignature)
        if (uniqueRoots.isEmpty()) {
            folderLabel.text = "Carpetas: todavía no configuradas"
            Toast.makeText(this, "Selecciona una carpeta principal o una carpeta independiente por sistema.", Toast.LENGTH_LONG).show()
            updateVisibleGames()
            return
        }

        scanTask?.cancel(true)
        val generation = ++scanGeneration
        progressBar.visibility = View.VISIBLE
        chooseButton.isEnabled = false
        rescanButton.isEnabled = false
        val showingCachedGames = allGames.isNotEmpty()
        folderLabel.text = if (showingCachedGames) "Biblioteca guardada · actualizando..." else "Carpeta: preparando búsqueda..."
        countLabel.text = if (showingCachedGames) "${allGames.size} juegos guardados · comprobando cambios..." else "Analizando archivos en segundo plano..."
        emptyLabel.visibility = View.GONE

        scanTask = scanExecutor.submit {
            val combinedGames = mutableListOf<Game>()
            var visited = 0
            var unreadable = 0
            var limitReached = false
            var readableRoots = 0
            uniqueRoots.forEach { (treeUri, forcedSystem) ->
                if (Thread.currentThread().isInterrupted) return@forEach
                val root = runCatching { DocumentFile.fromTreeUri(this, treeUri) }.getOrNull()
                if (root == null || !safeIsDirectory(root) || !safeCanRead(root)) {
                    unreadable++
                } else {
                    readableRoots++
                    val result = scanTree(root, forcedSystem)
                    combinedGames.addAll(result.games)
                    visited += result.visitedEntries
                    unreadable += result.unreadableFolders
                    limitReached = limitReached || result.limitReached
                }
            }
            val result = ScanResult(combinedGames.distinctBy { "${it.uri}#${it.archiveEntry.orEmpty()}" }
                .take(MAX_GAMES), visited, unreadable, limitReached)
            mainHandler.post {
                if (generation != scanGeneration || isFinishing || isDestroyed) return@post
                if (readableRoots == 0) {
                    finishScanUi()
                    showFolderError("No se pudo acceder a ninguna carpeta guardada. Comprueba los permisos y vuelve a seleccionarlas.")
                    return@post
                }
                allGames = result.games.sortedWith(
                    compareBy<Game> { it.systemName }.thenBy { it.title.lowercase(Locale.ROOT) }
                )
                saveCachedIndex(rootSignature, allGames)
                val mainName = uniqueRoots.firstOrNull { it.second == null }?.first?.lastPathSegment
                folderLabel.text = if (mainName != null) "Principal: ${mainName.substringAfterLast('/')}" else "Carpetas independientes: ${uniqueRoots.size}"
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

    private fun loadCachedIndex(rootSignature: String) {
        runCatching {
            val atomic = AtomicFile(File(filesDir, CACHE_FILE))
            val cached = atomic.openRead().bufferedReader().use { it.readText() }
            val root = JSONObject(cached)
            if (root.optInt("version", 1) != CACHE_VERSION) return
            if (root.optString("roots") != rootSignature) return
            val array = root.optJSONArray("games") ?: return
            val restored = (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val title = item.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val systemId = item.optString("systemId").takeIf { it in systems } ?: return@mapNotNull null
                val uriText = item.optString("uri").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                Game(
                    title,
                    systemId,
                    systems[systemId] ?: systemId,
                    Uri.parse(uriText),
                    item.optString("archiveEntry").takeIf { it.isNotBlank() }
                )
            }
            allGames = restored
            folderLabel.text = "Biblioteca guardada · actualizando..."
            updateVisibleGames()
        }
    }

    private fun saveCachedIndex(rootSignature: String, games: List<Game>) {
        runCatching {
            val array = JSONArray()
            games.forEach { game ->
                array.put(JSONObject()
                    .put("title", game.title)
                    .put("systemId", game.systemId)
                    .put("systemName", game.systemName)
                    .put("uri", game.uri.toString())
                    .put("archiveEntry", game.archiveEntry ?: ""))
            }
            val root = JSONObject()
                .put("version", CACHE_VERSION)
                .put("savedAt", System.currentTimeMillis())
                .put("roots", rootSignature)
                .put("games", array)
            val atomic = AtomicFile(File(filesDir, CACHE_FILE))
            val output = atomic.startWrite()
            try {
                output.write(root.toString().toByteArray(Charsets.UTF_8))
                atomic.finishWrite(output)
            } catch (error: Exception) {
                atomic.failWrite(output)
                throw error
            }
        }
    }

    private fun scanTree(root: DocumentFile, forcedSystem: String? = null): ScanResult {
        val games = mutableListOf<Game>()
        // Una carpeta configurada por consola tiene prioridad sobre el nombre de la carpeta.
        val pending = ArrayDeque<Triple<DocumentFile, Int, String?>>()
        pending.add(Triple(root, 0, forcedSystem ?: systemFromFolderName(runCatching { root.name }.getOrNull())))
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

                val isDirectory = safeIsDirectory(child)
                val isFile = !isDirectory && safeIsFile(child)
                when {
                    isDirectory -> {
                        if (depth < MAX_DEPTH) {
                            val folderSystem = systemFromFolderName(name) ?: inheritedSystem
                            pending.add(Triple(child, depth + 1, folderSystem))
                        }
                    }
                    isFile -> {
                        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        val isArchive = extension in ARCHIVE_EXTENSIONS
                        // Los ZIP de Arcade siguen siendo ROM completas para MAME/FBNeo.
                        if (isArchive && !(extension == "zip" && inheritedSystem == "arcade")) {
                            val innerEntries = runCatching {
                                RomArchiveReader.listEntries(this, child.uri, extension, "${child.length()}:${child.lastModified()}")
                            }.getOrDefault(emptyList())

                            innerEntries.forEach { entryName ->
                                if (games.size >= MAX_GAMES) return@forEach
                                val innerExtension = entryName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                                val systemId = if (inheritedSystem != null) {
                                    inheritedSystem.takeIf { innerExtension in extensions[it].orEmpty() }
                                } else {
                                    extensions.entries.firstOrNull {
                                        it.key != "arcade" && innerExtension in it.value
                                    }?.key
                                } ?: return@forEach

                                val innerFileName = entryName.substringAfterLast('/')
                                games.add(
                                    Game(
                                        innerFileName.substringBeforeLast('.', innerFileName),
                                        systemId,
                                        systems[systemId] ?: systemId,
                                        child.uri,
                                        entryName
                                    )
                                )
                            }
                        } else {
                            // Una carpeta reconocida manda; la extensión valida el archivo.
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
        adapter.addAll(visibleGames.map { game -> "${if (game.archiveEntry != null) "📦 " else ""}${game.title}  ·  ${game.systemName}" })
        countLabel.text = "${visibleGames.size} de ${allGames.size} juegos"
        emptyLabel.visibility = if (visibleGames.isEmpty()) View.VISIBLE else View.GONE
        gameList.visibility = if (visibleGames.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun showGameInfo(game: Game) {
        val assigned = getSharedPreferences("emulator_links", MODE_PRIVATE)
            .getString(game.systemId, null)
        val isArchiveEntry = game.archiveEntry != null
        val message = buildString {
            append("Sistema: ${game.systemName}")
            if (assigned.isNullOrBlank()) {
                append("\nNo hay emulador asignado todavía.")
            } else {
                append("\nEmulador asignado: $assigned")
            }
            if (isArchiveEntry) {
                append("\n\nEsta ROM está dentro de un archivo comprimido.")
                append("\nLa apertura directa de ROM comprimidas se incorporará en una siguiente etapa.")
            } else if (!assigned.isNullOrBlank()) {
                append("\n\nPulsa «Abrir juego» para enviar el archivo al emulador asignado.")
                append("\nLa compatibilidad depende de que ese emulador acepte archivos externos.")
            }
        }

        val builder = AlertDialog.Builder(this)
            .setTitle(game.title)
            .setMessage(message)
            .setNegativeButton("Cerrar", null)

        when {
            assigned.isNullOrBlank() -> builder.setPositiveButton("Asignar emulador") { _, _ ->
                startActivity(Intent(this, EmulatorManagerActivity::class.java))
            }
            isArchiveEntry -> builder.setPositiveButton("Entendido", null)
            else -> builder.setPositiveButton("Abrir juego") { _, _ ->
                openGameInAssignedEmulator(game, assigned)
            }
        }
        builder.show()
    }

    private fun openGameInAssignedEmulator(game: Game, packageName: String) {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(game.uri, "application/octet-stream")
            setPackage(packageName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = android.content.ClipData.newUri(
                contentResolver,
                game.title,
                game.uri
            )
        }

        try {
            startActivity(viewIntent)
        } catch (_: android.content.ActivityNotFoundException) {
            offerManualEmulatorLaunch(packageName)
        } catch (_: SecurityException) {
            offerManualEmulatorLaunch(packageName)
        } catch (_: Exception) {
            offerManualEmulatorLaunch(packageName)
        }
    }

    private fun offerManualEmulatorLaunch(packageName: String) {
        AlertDialog.Builder(this)
            .setTitle("Apertura directa no compatible")
            .setMessage("Este emulador no aceptó el archivo desde el launcher. Puedes abrir el emulador y cargar el juego desde su propio menú.")
            .setPositiveButton("Abrir emulador") { _, _ ->
                val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
                if (launchIntent != null) {
                    runCatching { startActivity(launchIntent) }
                        .onFailure {
                            Toast.makeText(this, "No se pudo abrir el emulador.", Toast.LENGTH_LONG).show()
                        }
                } else {
                    Toast.makeText(this, "El emulador ya no está instalado.", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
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
        private const val REQUEST_SYSTEM_FOLDER = 4202
        private const val KEY_TREE_URI = "rom_tree_uri"
        private const val CACHE_FILE = "rom-library-cache.json"
        private const val CACHE_VERSION = 2
        private const val KEY_LAST_SYSTEM = "last_selected_system"
        private const val KEY_LAST_SEARCH = "last_search_query"
        private fun systemFolderKey(systemId: String) = "rom_tree_$systemId"
        private val ARCHIVE_EXTENSIONS = setOf("zip", "7z", "rar")
        private const val MAX_DEPTH = 10
        private const val MAX_ENTRIES = 20000
        private const val MAX_GAMES = 3000
    }
}
