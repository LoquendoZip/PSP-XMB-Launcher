package com.example.pspxmb

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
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

    // Paquetes conocidos: se consultan explícitamente para que Android permita verlos.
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
        val labels = mutableListOf("Sin asignar")
        labels.addAll(apps.map { "${it.first} (${it.second})" })
        AlertDialog.Builder(this).setTitle("Emulador para $name")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == 0) prefs.edit().remove(id).apply()
                else prefs.edit().putString(id, apps[which - 1].second).apply()
                refreshList()
                Toast.makeText(this, "Configuración guardada.", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun getLaunchableApps(): List<Pair<String, String>> {
        val apps = linkedMapOf<String, String>()
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .forEach { info ->
                val pkg = info.activityInfo?.packageName ?: return@forEach
                apps[pkg] = info.loadLabel(packageManager)?.toString() ?: pkg
            }

        knownEmulators.forEach { (fallbackName, pkg) ->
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