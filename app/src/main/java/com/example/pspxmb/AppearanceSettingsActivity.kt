package com.example.pspxmb

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class AppearanceSettingsActivity : Activity() {
    private lateinit var repository: ThemeRepository
    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = ThemeRepository(this)
        val advanced = intent.getStringExtra("modo") == "avanzado"
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 28, 22, 20)
            setBackgroundColor(Color.rgb(7, 24, 55))
        }
        root.addView(TextView(this).apply {
            text = if (advanced) "Personalización avanzada" else "Personalización básica"
            textSize = 24f
            setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = if (advanced)
                "Ajustes de sonido y compatibilidad del tema."
            else
                "Cambia el aspecto general del lanzador."
            textSize = 14f
            setTextColor(0xFFCADCF2.toInt())
            setPadding(0, 10, 0, 20)
        })
        if (advanced) buildAdvanced() else buildBasic()
        addButton("Volver") { finish() }
        setContentView(root)
    }

    private fun buildBasic() {
        addButton("Usar ondas del XMB") {
            repository.setBackgroundMode("waves")
            Toast.makeText(this, "Se usarán las ondas del XMB.", Toast.LENGTH_SHORT).show()
        }
        addButton("Usar fondo estático del tema") {
            repository.setBackgroundMode("static")
            Toast.makeText(this, "Se usará el fondo del tema si tiene uno.", Toast.LENGTH_SHORT).show()
        }
        addButton("Ver tema activo") {
            val name = repository.find(repository.activeId())?.manifest?.name ?: "Tema azul original"
            AlertDialog.Builder(this).setMessage("Tema activo: $name")
                .setPositiveButton("Aceptar", null).show()
        }
        root.addView(TextView(this).apply {
            text = "Nota: el fondo estático requiere que el tema incluya una imagen y la declare en manifest.json."
            setTextColor(0xFFD5E5F8.toInt())
            textSize = 13f
            setPadding(0, 16, 0, 0)
        })
    }

    private fun buildAdvanced() {
        addButton(if (repository.soundsEnabled()) "Silenciar sonidos de interfaz" else "Activar sonidos de interfaz") {
            val enabled = !repository.soundsEnabled()
            repository.setSoundsEnabled(enabled)
            Toast.makeText(this, if (enabled) "Sonidos activados." else "Sonidos silenciados.", Toast.LENGTH_SHORT).show()
            recreate()
        }
        addButton("Consultar compatibilidad de temas") {
            AlertDialog.Builder(this)
                .setTitle("Compatibilidad")
                .setMessage(
                    "Compatibles en esta versión: paquetes .xmbtheme con manifest.json, colores, fondo estático y sonidos OGG declarados. Las fuentes personalizadas y animaciones propias aún no se aplican. PTF y CTF tampoco se interpretan."
                )
                .setPositiveButton("Aceptar", null).show()
        }
        addButton("Restablecer apariencia") {
            AlertDialog.Builder(this)
                .setTitle("Restablecer apariencia")
                .setMessage("¿Restaurar el tema azul original, las ondas y los sonidos?")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Restablecer") { _, _ ->
                    repository.setActive("original_blue")
                    repository.setBackgroundMode("waves")
                    repository.setSoundsEnabled(true)
                    Toast.makeText(this, "Apariencia restablecida.", Toast.LENGTH_SHORT).show()
                    recreate()
                }.show()
        }
    }

    private fun addButton(text: String, action: () -> Unit) {
        root.addView(Button(this).apply {
            this.text = text
            isAllCaps = false
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
    }
}
