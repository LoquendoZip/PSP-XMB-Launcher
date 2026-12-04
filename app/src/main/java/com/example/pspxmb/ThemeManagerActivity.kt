package com.example.pspxmb

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class ThemeManagerActivity : Activity() {
    private lateinit var repository: ThemeRepository
    private lateinit var list: LinearLayout
    private val requestImport = 5201
    private val blue = Color.rgb(15, 91, 160)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = ThemeRepository(this)
        buildScreen()
        refreshThemes()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 24, 20, 20)
            setBackgroundColor(Color.rgb(7, 24, 55))
        }
        val title = TextView(this).apply {
            text = "Administrador de temas"
            textSize = 24f
            setTextColor(Color.WHITE)
        }
        root.addView(title)
        root.addView(label("Instala, revisa, aplica o elimina tus temas."))
        root.addView(actionButton("Importar tema .xmbtheme") { chooseTheme() })
        root.addView(actionButton("Personalización básica") {
            startActivity(Intent(this, AppearanceSettingsActivity::class.java).putExtra("modo", "basico"))
        })
        root.addView(actionButton("Personalización avanzada") {
            startActivity(Intent(this, AppearanceSettingsActivity::class.java).putExtra("modo", "avanzado"))
        })
        root.addView(actionButton("Información sobre PTF y CTF") { showLegacyInfo() })
        root.addView(label("TEMAS DISPONIBLES"))
        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(actionButton("Cerrar") { finish() })
        setContentView(root)
    }

    private fun label(value: String) = TextView(this).apply {
        text = value
        textSize = 14f
        setTextColor(0xFFCADCF2.toInt())
        setPadding(0, 14, 0, 10)
    }

    private fun actionButton(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        setOnClickListener { action() }
    }

    private fun refreshThemes() {
        list.removeAllViews()
        val active = repository.activeId()
        addThemeCard("Tema azul original", "Incluido · siempre disponible",
            Color.rgb(22, 139, 234), Color.rgb(6, 26, 69), active == "original_blue", null)
        repository.installed().forEach { entry ->
            addThemeCard(
                entry.manifest.name,
                "Autor: ${entry.manifest.author} · versión ${entry.manifest.version}",
                entry.manifest.primary,
                entry.manifest.secondary,
                active == entry.manifest.id,
                entry.manifest.id
            )
        }
        if (repository.installed().isEmpty()) {
            list.addView(label("Todavía no has instalado temas propios."))
        }
    }

    private fun addThemeCard(
        name: String, detail: String, primary: Int, secondary: Int,
        selected: Boolean, id: String?
    ) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 12, 14, 12)
            setBackgroundColor(0xFF102F5B.toInt())
        }
        val nameView = TextView(this).apply {
            text = if (selected) "✓ $name (activo)" else name
            textSize = 18f
            setTextColor(Color.WHITE)
        }
        card.addView(nameView)
        card.addView(TextView(this).apply {
            text = detail
            textSize = 12f
            setTextColor(0xFFD5E5F8.toInt())
        })
        val swatches = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        swatches.addView(TextView(this).apply {
            text = " Color principal "
            setTextColor(Color.WHITE)
            setBackgroundColor(primary)
            setPadding(8, 8, 8, 8)
        })
        swatches.addView(TextView(this).apply {
            text = " Color secundario "
            setTextColor(Color.WHITE)
            setBackgroundColor(secondary)
            setPadding(8, 8, 8, 8)
        })
        card.addView(swatches)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(actionButton(if (selected) "Activo" else "Aplicar") {
            if (id == null) repository.setActive("original_blue") else repository.setActive(id)
            Toast.makeText(this@ThemeManagerActivity, "Tema aplicado.", Toast.LENGTH_SHORT).show()
            refreshThemes()
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (id != null) {
            actions.addView(actionButton("Eliminar") {
                AlertDialog.Builder(this@ThemeManagerActivity)
                    .setTitle("Eliminar tema")
                    .setMessage("¿Quieres eliminar «$name»? Esta acción no se puede deshacer.")
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Eliminar") { _, _ ->
                        runCatching { repository.deleteTheme(id) }
                            .onSuccess { Toast.makeText(this@ThemeManagerActivity, "Tema eliminado.", Toast.LENGTH_SHORT).show() }
                            .onFailure { Toast.makeText(this@ThemeManagerActivity, it.message ?: "No se pudo eliminar.", Toast.LENGTH_LONG).show() }
                        refreshThemes()
                    }.show()
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        card.addView(actions)
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 12 }
        list.addView(card, params)
    }

    private fun LinearLayout.addView(view: android.view.View, params: LinearLayout.LayoutParams) {
        addView(view, params as ViewGroup.LayoutParams)
    }

    private fun chooseTheme() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "application/zip", "application/x-zip-compressed", "application/octet-stream"
            ))
        }
        startActivityForResult(intent, requestImport)
    }

    @Deprecated("Compatibilidad con versiones Android anteriores")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != requestImport || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        runCatching { repository.importTheme(uri) }
            .onSuccess { id ->
                repository.setActive(id)
                Toast.makeText(this, "Tema instalado y aplicado.", Toast.LENGTH_LONG).show()
                refreshThemes()
            }
            .onFailure { Toast.makeText(this, "No se pudo instalar: ${it.message}", Toast.LENGTH_LONG).show() }
    }

    private fun showLegacyInfo() {
        AlertDialog.Builder(this)
            .setTitle("Temas PTF y CTF")
            .setMessage(
                "Esta versión instala temas propios .xmbtheme. Los archivos PTF y CTF todavía no se interpretan ni se aplican. Detectar su extensión no significa que sean compatibles. El tema activo se conserva si eliges uno de esos archivos."
            )
            .setPositiveButton("Entendido", null)
            .show()
    }

    private fun LinearLayout.addView(view: android.view.View, params: ViewGroup.LayoutParams) {
        addView(view, params)
    }
}
