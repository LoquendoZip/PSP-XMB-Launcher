package com.example.pspxmb

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class EmulatorManagerActivity : Activity() {
    private val consoles = linkedMapOf(
        "gb" to "Game Boy", "gbc" to "Game Boy Color", "gba" to "Game Boy Advance",
        "nes" to "Nintendo Entertainment System", "snes" to "Super Nintendo",
        "nds" to "Nintendo DS", "megadrive" to "Mega Drive", "arcade" to "Arcade",
        "mastersystem" to "Master System", "gamegear" to "Game Gear",
        "ps1" to "PlayStation", "n64" to "Nintendo 64",
        "psp" to "PlayStation Portable", "dreamcast" to "Dreamcast"
    )

    private val knownEmulators = linkedMapOf(
        "DraStic" to "com.dsemu.drastic",
        "Snes9x EX+" to "com.explusalpha.Snes9xPlus",
        "Flycast" to "org.flycast.emulator",
        "redream" to "io.recompiled.redream"
    )

    private val prefs by lazy { getSharedPreferences("emulator_links", MODE_PRIVATE) }
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(18))
            setBackgroundColor(0xFF071837.toInt())
        }
        root.addView(TextView(this).apply {
            text = "Administrador de emuladores"
            textSize = 22f
            setTextColor(-1)
        })
        root.addView(TextView(this).apply {
            text = "Selecciona una consola y asígnale una aplicación instalada. La selección se guarda en este dispositivo."
            textSize = 14f
            setTextColor(0xFFCADCF2.toInt())
            setPadding(0, dp(8), 0, dp(14))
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
        refreshList()
    }

    private fun refreshList() {
        list.removeAllViews()
        consoles.forEach { (id, name) ->
            val pkg = prefs.getString(id, null)
            val label = if (pkg == null) "Sin asignar" else appLabel(pkg) ?: "Aplicación no disponible"
            list.addView(Button(this).apply {
                text = "$name\n$label"
                isAllCaps = false
                setOnClickListener { chooseApp(id, name) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(5) })
        }
    }

    private fun chooseApp(id: String, name: String) {
        val apps = getLaunchableApps()
        val rows = mutableListOf<Pair<String, String?>>()
        rows.add("Sin asignar" to null)
        apps.forEach { rows.add("${it.first}  ·  ${it.second}" to it.second) }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val search = EditText(this).apply {
            hint = "Buscar emulador o aplicación..."
            setSingleLine(true)
        }
        val results = ListView(this)
        val adapter = ArrayAdapter<String>(this, android.R.layout.simple_list_item_1,
            rows.map { it.first })
        results.adapter = adapter
        panel.addView(search)
        panel.addView(results, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(320)))
        val dialog = AlertDialog.Builder(this)
            .setTitle("Emulador para $name")
            .setView(panel)
            .setNegativeButton("Cancelar", null)
            .create()

        results.setOnItemClickListener { _, _, position, _ ->
            val selected = adapter.getItem(position) ?: return@setOnItemClickListener
            val packageName = rows.firstOrNull { it.first == selected }?.second
            if (packageName == null) prefs.edit().remove(id).apply()
            else prefs.edit().putString(id, packageName).apply()
            refreshList()
            Toast.makeText(this, "Configuración guardada.", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s?.toString()?.trim()?.lowercase().orEmpty()
                adapter.clear()
                adapter.addAll(rows.filter {
                    it.first.lowercase().contains(query) ||
                        (it.second?.lowercase()?.contains(query) == true)
                }.map { it.first })
                adapter.notifyDataSetChanged()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        dialog.show()
    }

    private fun getLaunchableApps(): List<Pair<String, String>> {
        val apps = linkedMapOf<String, String>()
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .forEach { info ->
                val pkg = info.activityInfo?.packageName ?: return@forEach
                apps[pkg] = info.loadLabel(packageManager)?.toString() ?: pkg
            }

        knownEmulators.values.forEach { pkg ->
            runCatching {
                val appInfo = packageManager.getApplicationInfo(pkg, 0)
                if (packageManager.getLaunchIntentForPackage(pkg) != null) {
                    apps[pkg] = packageManager.getApplicationLabel(appInfo).toString()
                }
            }
        }
        return apps.map { (pkg, label) -> label to pkg }
            .sortedBy { it.first.lowercase() }
    }

    private fun appLabel(pkg: String): String? = runCatching {
        val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return null
        packageManager.resolveActivity(intent, 0)?.loadLabel(packageManager)?.toString()
    }.getOrNull()

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}