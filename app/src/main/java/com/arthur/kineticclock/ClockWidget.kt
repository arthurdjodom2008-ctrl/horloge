package com.arthur.kineticclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.widget.RemoteViews
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class ClockWidget : AppWidgetProvider() {

    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        ids.forEach { draw(c, m, it) }
        schedule(c)
    }

    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) {
        draw(c, m, id)
    }

    override fun onReceive(c: Context, i: Intent) {
        super.onReceive(c, i)
        when (i.action) {
            TICK, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_SET, Intent.ACTION_TIMEZONE_CHANGED -> {
                val m = AppWidgetManager.getInstance(c)
                val ids = m.getAppWidgetIds(ComponentName(c, ClockWidget::class.java))
                ids.forEach { draw(c, m, it) }
                if (ids.isNotEmpty()) schedule(c)
            }
        }
    }

    override fun onDisabled(c: Context) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(c))
    }

    companion object {
        const val TICK = "com.arthur.kineticclock.TICK"

        // N=0 E=90 S=180 W=270
        private val K = mapOf(
            '.' to intArrayOf(225, 225), 'a' to intArrayOf(90, 180), 'b' to intArrayOf(270, 180),
            'c' to intArrayOf(0, 90), 'd' to intArrayOf(0, 270), 'v' to intArrayOf(0, 180),
            'h' to intArrayOf(90, 270), 'e' to intArrayOf(90, 90), 't' to intArrayOf(0, 90, 180),
            'u' to intArrayOf(0, 180, 270)
        )
        private val G = arrayOf(
            arrayOf("ahb", "v.v", "v.v", "v.v", "v.v", "chd"),
            arrayOf("eb.", ".v.", ".v.", ".v.", ".v.", ".v."),
            arrayOf("ehb", "..v", "ahd", "v..", "v..", "chh"),
            arrayOf("ehb", "..v", "ehu", "..v", "..v", "ehd"),
            arrayOf("v.v", "v.v", "chu", "..v", "..v", "..v"),
            arrayOf("ahh", "v..", "chb", "..v", "..v", "ehd"),
            arrayOf("ahh", "v..", "ahb", "v.v", "v.v", "chd"),
            arrayOf("ehb", "..v", "..v", "..v", "..v", "..v"),
            arrayOf("ahb", "v.v", "thu", "v.v", "v.v", "chd"),
            arrayOf("ahb", "v.v", "chu", "..v", "..v", "ehd")
        )

        private fun pending(c: Context) = PendingIntent.getBroadcast(
            c, 0, Intent(c, ClockWidget::class.java).setAction(TICK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun schedule(c: Context) {
            val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val next = (System.currentTimeMillis() / 60000 + 1) * 60000
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC, next, pending(c))
            } catch (e: SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.RTC, next, pending(c))
            }
        }

        fun draw(c: Context, m: AppWidgetManager, id: Int) {
            val o = m.getAppWidgetOptions(id)
            val den = c.resources.displayMetrics.density
            var w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110) * den
            var h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110) * den
            w = max(w, 100f); h = max(h, 100f)
            val s = min(1f, 700f / max(w, h))
            w *= s; h *= s

            val dark = (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val bg = if (dark) 0xFF0D1014.toInt() else 0xFFE8E5DE.toInt()
            val disc = if (dark) 0xFF181D24.toInt() else 0xFFF7F5F0.toInt()
            val ring = if (dark) 0xFF2A323D.toInt() else 0xFFD2CDC1.toInt()
            val hand = if (dark) 0xFFF1EDE4.toInt() else 0xFF14181E.toInt()
            val dim = if (dark) 0xFF343C48.toInt() else 0xFFC6C0B3.toInt()

            val bmp = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.style = Paint.Style.FILL; p.color = bg
            cv.drawRoundRect(0f, 0f, w, h, min(w, h) * 0.1f, min(w, h) * 0.1f, p)

            val cal = Calendar.getInstance()
            val t = "%02d%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
            val pad = min(w, h) * 0.05f
            val aw = w - 2 * pad
            val ah = h - 2 * pad
            val d1 = min(aw / 6f, ah / 12.5f)
            val d2 = min(aw / 12.5f, ah / 6f)
            val stacked = d1 >= d2
            val d = max(d1, d2)
            val cw = if (stacked) 6f else 12.5f
            val chh = if (stacked) 12.5f else 6f
            val ox = (w - cw * d) / 2f
            val oy = (h - chh * d) / 2f

            for (k in 0..3) {
                val x0 = if (stacked) (k % 2) * 3f else k * 3f + (if (k >= 2) 0.5f else 0f)
                val y0 = if (stacked) (if (k < 2) 0f else 6.5f) else 0f
                val g = G[t[k] - '0']
                for (r in 0..5) for (col in 0..2) {
                    val cell = g[r][col]
                    val cx = ox + (x0 + col + 0.5f) * d
                    val cy = oy + (y0 + r + 0.5f) * d
                    p.style = Paint.Style.FILL; p.color = disc
                    cv.drawCircle(cx, cy, d * 0.47f, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = d * 0.015f; p.color = ring
                    cv.drawCircle(cx, cy, d * 0.47f, p)
                    p.strokeWidth = d * 0.085f
                    p.color = if (cell == '.') dim else hand
                    for (a in K.getValue(cell)) {
                        val rad = Math.toRadians(a.toDouble())
                        cv.drawLine(
                            cx, cy,
                            cx + (sin(rad) * 0.52 * d).toFloat(),
                            cy - (cos(rad) * 0.52 * d).toFloat(), p
                        )
                    }
                }
            }
            val rv = RemoteViews(c.packageName, R.layout.widget)
            rv.setImageViewBitmap(R.id.img, bmp)
            m.updateAppWidget(id, rv)
        }
    }
}
