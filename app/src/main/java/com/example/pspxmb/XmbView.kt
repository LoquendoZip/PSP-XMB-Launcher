package com.example.pspxmb

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class XmbItem(
    val title: String,
    val subtitle: String = "",
    val packageName: String? = null,
    val action: String? = null
)

data class XmbCategory(val title: String, val symbol: String, val items: List<XmbItem>)

class XmbView(
    context: Context,
    private val onItemSelected: (XmbItem) -> Unit
) : View(context) {
    private val categories = listOf(
        XmbCategory("Usuario", "●", listOf(XmbItem("Perfil", "Perfil local", action = "configure"))),
        XmbCategory("Ajustes", "⚙", listOf(
            XmbItem("Ajustes del sistema", "Abrir configuración de Android", action = "settings"),
            XmbItem("Configurar emuladores", "Asociar aplicaciones a consolas", action = "configure"),
            XmbItem("Apariencia", "Temas, fondos, sonidos y animaciones", action = "appearance")
        )),
        XmbCategory("Fotos", "▧", listOf(XmbItem("Galería", "Disponible próximamente", action = "configure"))),
        XmbCategory("Música", "♫", listOf(XmbItem("Reproductor de música", "Disponible próximamente", action = "configure"))),
        XmbCategory("Vídeo", "▶", listOf(XmbItem("Reproductor de vídeo", "Disponible próximamente", action = "configure"))),
        XmbCategory("Juego", "✚", listOf(
            XmbItem("Game Boy", "GB · Emulador por asignar", action = "configure"),
            XmbItem("Game Boy Color", "GBC · Emulador por asignar", action = "configure"),
            XmbItem("Game Boy Advance", "GBA · Emulador por asignar", action = "configure"),
            XmbItem("Nintendo Entertainment System", "NES · Emulador por asignar", action = "configure"),
            XmbItem("Super Nintendo", "SNES · Emulador por asignar", action = "configure"),
            XmbItem("Nintendo DS", "NDS · Emulador por asignar", action = "configure"),
            XmbItem("Mega Drive", "Emulador por asignar", action = "configure"),
            XmbItem("Arcade", "Emulador por asignar", action = "configure"),
            XmbItem("Master System", "Emulador por asignar", action = "configure"),
            XmbItem("Game Gear", "Emulador por asignar", action = "configure"),
            XmbItem("PlayStation", "PS1 · Emulador por asignar", action = "configure"),
            XmbItem("Nintendo 64", "Emulador por asignar", action = "configure"),
            XmbItem("PlayStation Portable", "PSP · Emulador por asignar", action = "configure"),
            XmbItem("Dreamcast", "Emulador por asignar", action = "configure")
        )),
        XmbCategory("Internet", "◎", listOf(XmbItem("Navegador", "Disponible próximamente", action = "configure")))
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var categoryIndex = 5
    private var itemIndex = 0
    private var downX = 0f
    private var downY = 0f
    private var primary = 0xFF168BEA.toInt()
    private var secondary = 0xFF061A45.toInt()
    private var textColor = 0xFFFFFFFF.toInt()
    private var customBackground: Bitmap? = null
    private var staticBackground = false

    fun setTheme(primary: Int, secondary: Int, text: Int, background: Bitmap?, staticBackground: Boolean) {
        this.primary = primary
        this.secondary = secondary
        this.textColor = text
        this.customBackground = background
        this.staticBackground = staticBackground
        invalidate()
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        drawBackground(canvas, w, h)
        drawStatus(canvas, w)
        drawCategories(canvas, w, h)
        drawItems(canvas, w, h)
        drawFooter(canvas, w, h)
    }

    private fun drawBackground(c: Canvas, w: Float, h: Float) {
        val bitmap = customBackground
        if (staticBackground && bitmap != null) {
            val scale = max(w / bitmap.width, h / bitmap.height)
            val bw = bitmap.width * scale
            val bh = bitmap.height * scale
            val dst = android.graphics.RectF((w-bw)/2, (h-bh)/2, (w+bw)/2, (h+bh)/2)
            c.drawBitmap(bitmap, null, dst, paint)
            paint.color = 0x55000000
            c.drawRect(0f, 0f, w, h, paint)
            return
        }

        paint.shader = LinearGradient(0f, 0f, w, h,
            intArrayOf(primary, secondary, 0xFF06152F.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        val wave1 = Path().apply {
            moveTo(0f, h*.28f)
            cubicTo(w*.25f, h*.08f, w*.55f, h*.55f, w, h*.24f)
            lineTo(w, h*.58f)
            cubicTo(w*.65f, h*.78f, w*.32f, h*.34f, 0f, h*.62f)
            close()
        }
        paint.color = 0x226FD2F5
        c.drawPath(wave1, paint)
        val wave2 = Path().apply {
            moveTo(0f, h*.58f)
            cubicTo(w*.28f, h*.38f, w*.68f, h*.86f, w, h*.55f)
            lineTo(w, h*.72f)
            cubicTo(w*.62f, h*.98f, w*.28f, h*.57f, 0f, h*.83f)
            close()
        }
        paint.color = 0x1E9BDFFF
        c.drawPath(wave2, paint)
    }

    private fun drawStatus(c: Canvas, w: Float) {
        paint.color = textColor
        paint.textSize = dp(13f)
        paint.textAlign = Paint.Align.RIGHT
        c.drawText("LANZADOR XMB  •  ANDROID", w-dp(18f), dp(27f), paint)
    }

    private fun drawCategories(c: Canvas, w: Float, h: Float) {
        val startY = h*.22f
        val gap = w/7.2f
        val centerX = w*.5f
        for (offset in -3..3) {
            val idx = categoryIndex + offset
            if (idx !in categories.indices) continue
            val x = centerX + offset*gap
            val selected = offset == 0
            paint.textAlign = Paint.Align.CENTER
            paint.color = if (selected) textColor else 0x99D9EEFF.toInt()
            paint.textSize = if (selected) dp(37f) else dp(28f)
            c.drawText(categories[idx].symbol, x, startY, paint)
            paint.textSize = if (selected) dp(13f) else dp(11f)
            c.drawText(categories[idx].title, x, startY+dp(24f), paint)
        }
    }

    private fun drawItems(c: Canvas, w: Float, h: Float) {
        val items = categories[categoryIndex].items
        val top = h*.40f
        val visible = 5
        val first = (itemIndex-2).coerceIn(0, max(0, items.size-visible))
        val end = min(items.size, first+visible)
        for (i in first until end) {
            val y = top+(i-first)*dp(53f)
            val selected = i == itemIndex
            if (selected) {
                paint.color = 0x44D8F2FF
                c.drawRoundRect(dp(20f), y-dp(31f), w*.78f, y+dp(12f), dp(9f), dp(9f), paint)
            }
            paint.textAlign = Paint.Align.LEFT
            paint.color = if (selected) textColor else 0xCBE4F7FF.toInt()
            paint.textSize = if (selected) dp(20f) else dp(17f)
            c.drawText(items[i].title, dp(34f), y, paint)
            if (selected && items[i].subtitle.isNotBlank()) {
                paint.color = 0xD5EAF8FF.toInt()
                paint.textSize = dp(11f)
                c.drawText(items[i].subtitle, dp(35f), y+dp(18f), paint)
            }
        }
    }

    private fun drawFooter(c: Canvas, w: Float, h: Float) {
        paint.textAlign = Paint.Align.LEFT
        paint.color = textColor
        paint.textSize = dp(11f)
        c.drawText("← → Categorías     ↑ ↓ Mover     ● Abrir", dp(18f), h-dp(22f), paint)
        paint.textAlign = Paint.Align.RIGHT
        c.drawText("${categoryIndex+1}/${categories.size}", w-dp(18f), h-dp(22f), paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> { downX=event.x; downY=event.y; return true }
            MotionEvent.ACTION_UP -> {
                val dx=event.x-downX
                val dy=event.y-downY
                if (abs(dx)>dp(45f) && abs(dx)>abs(dy)) moveCategory(if(dx<0) 1 else -1)
                else if (abs(dy)>dp(35f)) moveItem(if(dy<0) 1 else -1)
                else handleTap(event.x,event.y)
                performClick()
                return true
            }
        }
        return true
    }

    private fun handleTap(x: Float,y: Float) {
        val h=height.toFloat()
        if(y<h*.32f) {
            val gap=width/7.2f
            moveCategory(((x-width*.5f)/gap).toInt())
        } else if(y<h*.88f) {
            val items=categories[categoryIndex].items
            val relative=((y-h*.40f)/dp(53f)).toInt()
            val first=(itemIndex-2).coerceIn(0,max(0,items.size-5))
            itemIndex=(first+relative).coerceIn(0,items.lastIndex)
            onItemSelected(items[itemIndex])
        }
        invalidate()
    }

    override fun performClick(): Boolean { super.performClick(); return true }
    private fun moveCategory(delta:Int) {
        categoryIndex=(categoryIndex+delta).coerceIn(0,categories.lastIndex)
        itemIndex=0; invalidate()
    }
    private fun moveItem(delta:Int) {
        itemIndex=(itemIndex+delta).coerceIn(0,categories[categoryIndex].items.lastIndex)
        invalidate()
    }

    override fun onKeyDown(keyCode:Int,event:KeyEvent?):Boolean {
        when(keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> moveCategory(-1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> moveCategory(1)
            KeyEvent.KEYCODE_DPAD_UP -> moveItem(-1)
            KeyEvent.KEYCODE_DPAD_DOWN -> moveItem(1)
            KeyEvent.KEYCODE_DPAD_CENTER,KeyEvent.KEYCODE_ENTER ->
                onItemSelected(categories[categoryIndex].items[itemIndex])
            else -> return super.onKeyDown(keyCode,event)
        }
        return true
    }

    private fun dp(value:Float)=value*resources.displayMetrics.density
}
