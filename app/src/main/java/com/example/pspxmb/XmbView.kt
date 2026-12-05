package com.example.pspxmb

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.content.Intent
import android.os.BatteryManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class XmbItem(
    val title: String,
    val subtitle: String = "",
    val packageName: String? = null,
    val action: String? = null,
    val icon: Drawable? = null
)

data class XmbCategory(val title: String, val symbol: String, val items: List<XmbItem>)

class XmbView(
    context: Context,
    private val onItemSelected: (XmbItem) -> Unit
) : View(context) {
    private val categories = mutableListOf(
        XmbCategory("Usuario", "●", listOf(XmbItem("Perfil", "Perfil local", action = "configure"))),
        XmbCategory("Ajustes", "⚙", listOf(
            XmbItem("Ajustes del sistema", "Abrir configuración de Android", action = "settings"),
            XmbItem("Configurar emuladores", "Asociar aplicaciones a consolas", action = "emulators"),
            XmbItem("Apariencia", "Temas, fondos, sonidos y animaciones", action = "appearance")
        )),
        XmbCategory("Fotos", "▧", listOf(XmbItem("Galería", "Disponible próximamente", action = "configure"))),
        XmbCategory("Música", "♫", listOf(XmbItem("Reproductor de música", "Disponible próximamente", action = "configure"))),
        XmbCategory("Vídeo", "▶", listOf(XmbItem("Reproductor de vídeo", "Disponible próximamente", action = "configure"))),
        XmbCategory("Juego", "✚", listOf(
            XmbItem("Biblioteca de juegos", "Detectar y organizar ROM desde una carpeta", action = "library"),
            XmbItem("Game Boy", "GB · Abrir emulador asignado", packageName = "gb", action = "launch_system"),
            XmbItem("Game Boy Color", "GBC · Abrir emulador asignado", packageName = "gbc", action = "launch_system"),
            XmbItem("Game Boy Advance", "GBA · Abrir emulador asignado", packageName = "gba", action = "launch_system"),
            XmbItem("Nintendo Entertainment System", "NES · Abrir emulador asignado", packageName = "nes", action = "launch_system"),
            XmbItem("Super Nintendo", "SNES · Abrir emulador asignado", packageName = "snes", action = "launch_system"),
            XmbItem("Nintendo DS", "NDS · Abrir emulador asignado", packageName = "nds", action = "launch_system"),
            XmbItem("Mega Drive", "Abrir emulador asignado", packageName = "megadrive", action = "launch_system"),
            XmbItem("Arcade", "Abrir emulador asignado", packageName = "arcade", action = "launch_system"),
            XmbItem("Master System", "Abrir emulador asignado", packageName = "mastersystem", action = "launch_system"),
            XmbItem("Game Gear", "Abrir emulador asignado", packageName = "gamegear", action = "launch_system"),
            XmbItem("PlayStation", "PS1 · Abrir emulador asignado", packageName = "ps1", action = "launch_system"),
            XmbItem("Nintendo 64", "Abrir emulador asignado", packageName = "n64", action = "launch_system"),
            XmbItem("PlayStation Portable", "PSP · Abrir emulador asignado", packageName = "psp", action = "launch_system"),
            XmbItem("Dreamcast", "Abrir emulador asignado", packageName = "dreamcast", action = "launch_system")
        )),
        XmbCategory("Internet", "◎", listOf(XmbItem("Navegador", "Disponible próximamente", action = "configure"))),
        XmbCategory("Aplicaciones", "▣", loadAndroidApps())
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var categoryIndex = 5
    private var itemIndex = 0
    private var categorySlide = 0f
    private var categoryAnimator: ValueAnimator? = null
    private var downX = 0f
    private var downY = 0f
    private var primary = 0xFF168BEA.toInt()
    private var secondary = 0xFF061A45.toInt()
    private var textColor = 0xFFFFFFFF.toInt()
    private var customBackground: Bitmap? = null
    private var staticBackground = false

    private data class MenuLayout(
        val top: Float,
        val bottom: Float,
        val rowHeight: Float,
        val visibleCount: Int,
        val firstIndex: Int
    )

    private fun loadAndroidApps(): List<XmbItem> {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return runCatching { pm.queryIntentActivities(launcherIntent, 0) }
            .getOrDefault(emptyList())
            .mapNotNull { info ->
                val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
                if (packageName == context.packageName) return@mapNotNull null
                val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(packageName)
                val icon = runCatching { info.loadIcon(pm) }.getOrNull()
                XmbItem(label, "Aplicación Android", packageName = packageName, action = "android_app", icon = icon)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.title.lowercase(Locale.ROOT) }
    }

    fun refreshAndroidApps() {
        val index = categories.indexOfFirst { it.title == "Aplicaciones" }
        val updated = XmbCategory("Aplicaciones", "▣", loadAndroidApps())
        if (index >= 0) categories[index] = updated else categories.add(updated)
        invalidate()
    }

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
        if (w <= 0f || h <= 0f) return
        drawBackground(canvas, w, h)
        drawStatus(canvas, w, h)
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

    private fun drawStatus(c: Canvas, w: Float, h: Float) {
        val compact = h < dp(430f)
        paint.textSize = dp(if (compact) 10f else 12f)
        paint.color = 0xE6FFFFFF.toInt()
        paint.textAlign = Paint.Align.LEFT
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val battery = (context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 }?.let { "$it%" } ?: "--"
        c.drawText("$time   ·   $battery", dp(14f), dp(22f), paint)
        paint.textAlign = Paint.Align.RIGHT
        c.drawText("PSP XMB", w-dp(14f), dp(22f), paint)
        paint.color = 0x55FFFFFF
        c.drawRect(dp(14f), dp(30f), w-dp(14f), dp(31f), paint)
        postInvalidateDelayed(1000L)
    }

    private fun drawCategories(c: Canvas, w: Float, h: Float) {
        val compact = h < dp(430f)
        val startY = if (compact) h*.19f else h*.22f
        val gap = w/5.2f
        val centerX = w*.5f
        for (offset in -2..2) {
            val idx = categoryIndex + offset
            if (idx !in categories.indices) continue
            val x = centerX + (offset+categorySlide)*gap
            val selected = offset == 0
            paint.textAlign = Paint.Align.CENTER
            if (selected) {
                paint.style = Paint.Style.FILL
                paint.color = 0x334FC7FF
                c.drawCircle(x, startY-dp(10f), dp(27f), paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(1.2f)
                paint.color = 0xAA9DEBFF.toInt()
                c.drawCircle(x, startY-dp(10f), dp(27f), paint)
                paint.style = Paint.Style.FILL
            }
            paint.color = if (selected) textColor else 0x99D9EEFF.toInt()
            paint.textSize = dp(if (selected) if (compact) 29f else 35f else if (compact) 23f else 27f)
            c.drawText(categories[idx].symbol, x, startY, paint)
            paint.textSize = dp(if (selected) 12f else 10f)
            drawCenteredEllipsized(c, categories[idx].title, x, startY+dp(21f), gap*.88f, paint)
        }
    }

    private fun menuLayout(h: Float, itemCount: Int): MenuLayout {
        val compact = h < dp(430f)
        val top = if (compact) h*.34f else h*.39f
        val bottom = if (compact) h-dp(48f) else h-dp(58f)
        val available = max(dp(1f), bottom-top)
        val preferredRow = dp(if (compact) 43f else 51f)
        val visible = min(itemCount.coerceAtLeast(1), max(1, (available/preferredRow).toInt()))
        val rowHeight = min(preferredRow, available/visible)
        val first = (itemIndex-visible/2).coerceIn(0, max(0, itemCount-visible))
        return MenuLayout(top, bottom, rowHeight, visible, first)
    }

    private fun drawItems(c: Canvas, w: Float, h: Float) {
        val items = categories[categoryIndex].items
        if (items.isEmpty()) return
        val layout = menuLayout(h, items.size)
        val compact = h < dp(430f)
        for (i in layout.firstIndex until min(items.size, layout.firstIndex+layout.visibleCount)) {
            val row = i-layout.firstIndex
            val centerY = layout.top + row*layout.rowHeight + layout.rowHeight*.5f
            val selected = i == itemIndex
            if (selected) {
                paint.color = 0x44D8F2FF
                c.drawRoundRect(dp(14f), centerY-layout.rowHeight*.43f, w-dp(14f),
                    centerY+layout.rowHeight*.43f, dp(9f), dp(9f), paint)
            }
            paint.textAlign = Paint.Align.LEFT
            paint.color = if (selected) textColor else 0xCBE4F7FF.toInt()
            paint.textSize = dp(if (selected) if (compact) 16f else 19f else if (compact) 14f else 16f)
            val icon = items[i].icon
            val iconSize = dp(24f).toInt()
            val left = if (icon != null) dp(54f) else dp(27f)
            if (icon != null) {
                icon.setBounds(dp(18f).toInt(), (centerY-iconSize/2).toInt(),
                    dp(18f).toInt()+iconSize, (centerY+iconSize/2).toInt())
                icon.draw(c)
            }
            val maxTextWidth = w-left-dp(20f)
            val titleY = if (selected && items[i].subtitle.isNotBlank() && layout.rowHeight >= dp(38f))
                centerY-dp(if (compact) 3f else 5f) else centerY+paint.textSize*.34f
            drawEllipsized(c, items[i].title, left, titleY, maxTextWidth, paint)

            if (selected && items[i].subtitle.isNotBlank() && layout.rowHeight >= dp(38f)) {
                paint.color = 0xD5EAF8FF.toInt()
                paint.textSize = dp(if (compact) 9f else 10f)
                drawEllipsized(c, items[i].subtitle, left+dp(1f),
                    centerY+dp(if (compact) 12f else 15f), maxTextWidth, paint)
            }
        }

        if (items.size > layout.visibleCount) {
            paint.color = 0x99FFFFFF.toInt()
            paint.textAlign = Paint.Align.RIGHT
            paint.textSize = dp(10f)
            c.drawText("${itemIndex+1} / ${items.size}", w-dp(20f), layout.bottom+dp(15f), paint)
        }
    }

    private fun drawFooter(c: Canvas, w: Float, h: Float) {
        paint.textAlign = Paint.Align.LEFT
        paint.color = textColor
        paint.textSize = dp(if (h < dp(430f)) 9f else 10f)
        c.drawText("← → Categorías   ↑ ↓ Mover   ● Abrir", dp(14f), h-dp(16f), paint)
        paint.textAlign = Paint.Align.RIGHT
        c.drawText("${categoryIndex+1}/${categories.size}", w-dp(14f), h-dp(16f), paint)
    }

    private fun drawEllipsized(c: Canvas, value: String, x: Float, y: Float, maxWidth: Float, targetPaint: Paint) {
        if (targetPaint.measureText(value) <= maxWidth) {
            c.drawText(value, x, y, targetPaint)
            return
        }
        val suffix = "…"
        val available = max(0f, maxWidth-targetPaint.measureText(suffix))
        val count = targetPaint.breakText(value, true, available, null)
        c.drawText(value.substring(0, count).trimEnd()+suffix, x, y, targetPaint)
    }

    private fun drawCenteredEllipsized(c: Canvas, value: String, centerX: Float, y: Float, maxWidth: Float, targetPaint: Paint) {
        val suffix = "…"
        val shown = if (targetPaint.measureText(value) <= maxWidth) value else {
            val count = targetPaint.breakText(value, true, max(0f, maxWidth-targetPaint.measureText(suffix)), null)
            value.substring(0, count).trimEnd()+suffix
        }
        c.drawText(shown, centerX, y, targetPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> { downX=event.x; downY=event.y; return true }
            MotionEvent.ACTION_UP -> {
                val dx=event.x-downX
                val dy=event.y-downY
                if (abs(dx)>dp(40f) && abs(dx)>abs(dy)) moveCategory(if(dx<0) 1 else -1)
                else if (abs(dy)>dp(30f)) moveItem(if(dy<0) 1 else -1)
                else handleTap(event.x,event.y)
                performClick()
                return true
            }
        }
        return true
    }

    private fun handleTap(x: Float,y: Float) {
        val h=height.toFloat()
        if(y<h*.31f) {
            val gap=width/5.2f
            moveCategory(((x-width*.5f)/gap).toInt())
        } else {
            val items=categories[categoryIndex].items
            val layout=menuLayout(h, items.size)
            if (y >= layout.top && y <= layout.bottom) {
                val row=((y-layout.top)/layout.rowHeight).toInt().coerceIn(0, layout.visibleCount-1)
                itemIndex=(layout.firstIndex+row).coerceIn(0,items.lastIndex)
                invalidate()
                onItemSelected(items[itemIndex])
            }
        }
    }

    override fun performClick(): Boolean { super.performClick(); return true }

    private fun moveCategory(delta:Int) {
        val next = (categoryIndex+delta).coerceIn(0,categories.lastIndex)
        if (next == categoryIndex) return
        val actualDelta = next-categoryIndex
        categoryIndex = next
        itemIndex = 0
        categoryAnimator?.cancel()
        categoryAnimator = ValueAnimator.ofFloat(actualDelta.toFloat(), 0f).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                categorySlide = it.animatedValue as Float
                invalidate()
            }
            start()
        }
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

    override fun onDetachedFromWindow() {
        categoryAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    private fun dp(value:Float)=value*resources.displayMetrics.density
}
