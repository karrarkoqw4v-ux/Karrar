package bothost

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class Ic { Dash, Folder, File, Gear, Play, Stop, Restart, Upload, Zip, Check, Warn, Close, Bolt, Edit, Save, Globe, Download,
    Lock, User, Eye, Code, Terminal, Plus, Chip, Back, ChevL, Search, Shield, Refresh, Info, Trash, Server, Wifi }

@Composable
fun Icon(ic: Ic, size: Dp = 22.dp, tint: Color = C.label, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { draw(ic, tint) }
}

private fun DrawScope.draw(ic: Ic, c: Color) {
    val k = size.minDimension / 24f
    val sw = 1.8f * k
    val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun o(x: Float, y: Float) = Offset(x * k, y * k)
    fun line(a: Offset, b: Offset) = drawLine(c, a, b, strokeWidth = sw, cap = StrokeCap.Round)
    fun path(vararg pts: Pair<Float, Float>, close: Boolean = false, fill: Boolean = false) {
        val p = Path(); pts.forEachIndexed { i, (x, y) -> if (i == 0) p.moveTo(x * k, y * k) else p.lineTo(x * k, y * k) }
        if (close) p.close(); drawPath(p, c, style = if (fill) Fill else st)
    }
    fun rr(x: Float, y: Float, w: Float, h: Float, r: Float, fill: Boolean = false) =
        drawRoundRect(c, o(x, y), Size(w * k, h * k), CornerRadius(r * k), style = if (fill) Fill else st)
    when (ic) {
        Ic.Dash -> { rr(3f, 3f, 7f, 7f, 2f); rr(14f, 3f, 7f, 7f, 2f); rr(3f, 14f, 7f, 7f, 2f); rr(14f, 14f, 7f, 7f, 2f) }
        Ic.Folder -> path(3f to 7f, 3f to 19f, 21f to 19f, 21f to 9f, 11f to 9f, 9f to 6f, 4f to 6f, close = true)
        Ic.File -> { path(6f to 3f, 14f to 3f, 19f to 8f, 19f to 21f, 6f to 21f, close = true); path(14f to 3f, 14f to 8f, 19f to 8f) }
        Ic.Gear -> {
            drawCircle(c, 3.2f * k, o(12f, 12f), style = st); drawCircle(c, 7.2f * k, o(12f, 12f), style = st)
            for (i in 0 until 8) { val a = Math.toRadians(i * 45.0); val ca = Math.cos(a).toFloat(); val sa = Math.sin(a).toFloat()
                line(o(12f + 7.2f * ca, 12f + 7.2f * sa), o(12f + 10f * ca, 12f + 10f * sa)) }
        }
        Ic.Play -> path(7f to 4f, 20f to 12f, 7f to 20f, close = true, fill = true)
        Ic.Stop -> rr(5f, 5f, 14f, 14f, 3f, fill = true)
        Ic.Restart -> { drawArc(c, -40f, 300f, false, o(4.5f, 4.5f), Size(15f * k, 15f * k), style = st); path(15f to 2f, 19.5f to 5f, 15.5f to 8f) }
        Ic.Upload -> { line(o(12f, 16f), o(12f, 4f)); path(7f to 9f, 12f to 4f, 17f to 9f); path(4f to 16f, 4f to 20f, 20f to 20f, 20f to 16f) }
        Ic.Download -> { line(o(12f, 4f), o(12f, 16f)); path(7f to 11f, 12f to 16f, 17f to 11f); path(4f to 16f, 4f to 20f, 20f to 20f, 20f to 16f) }
        Ic.Zip -> { rr(5f, 3f, 14f, 18f, 2.5f); for (i in 0 until 4) rr(10.5f, 3f + i * 2.6f, 3f, 1.6f, 0.5f, fill = i % 2 == 0); rr(9.5f, 13f, 5f, 4f, 1.2f) }
        Ic.Check -> path(4.5f to 12.5f, 10f to 18f, 19.5f to 7f)
        Ic.Warn -> { path(12f to 3.5f, 21.5f to 20f, 2.5f to 20f, close = true); line(o(12f, 9.5f), o(12f, 14.5f)); drawCircle(c, 1f * k, o(12f, 17.3f)) }
        Ic.Close -> { line(o(5f, 5f), o(19f, 19f)); line(o(19f, 5f), o(5f, 19f)) }
        Ic.Bolt -> path(13f to 2f, 5f to 13.5f, 11f to 13.5f, 10f to 22f, 19f to 10f, 13f to 10f, close = true, fill = true)
        Ic.Edit -> { path(4f to 20f, 5f to 15f, 16f to 4f, 20f to 8f, 9f to 19f, close = true); line(o(14f, 6f), o(18f, 10f)) }
        Ic.Save -> { path(4f to 4f, 17f to 4f, 20f to 7f, 20f to 20f, 4f to 20f, close = true); rr(8f, 4f, 7f, 5f, 1f); rr(7f, 13f, 10f, 7f, 1f) }
        Ic.Globe -> { drawCircle(c, 9f * k, o(12f, 12f), style = st); drawOval(c, o(8f, 3f), Size(8f * k, 18f * k), style = st); line(o(3f, 12f), o(21f, 12f)) }
        Ic.Lock -> { rr(5f, 11f, 14f, 10f, 2.5f); drawArc(c, 180f, 180f, false, o(8f, 3f), Size(8f * k, 10f * k), style = st) }
        Ic.User -> { drawCircle(c, 4f * k, o(12f, 8f), style = st); drawArc(c, 200f, 140f, false, o(4f, 13f), Size(16f * k, 16f * k), style = st) }
        Ic.Eye -> { val p = Path(); p.moveTo(2f * k, 12f * k); p.quadraticBezierTo(12f * k, 2f * k, 22f * k, 12f * k); p.quadraticBezierTo(12f * k, 22f * k, 2f * k, 12f * k); drawPath(p, c, style = st); drawCircle(c, 3f * k, o(12f, 12f), style = st) }
        Ic.Code -> { path(8f to 7f, 3f to 12f, 8f to 17f); path(16f to 7f, 21f to 12f, 16f to 17f); line(o(14f, 5f), o(10f, 19f)) }
        Ic.Terminal -> { rr(3f, 4f, 18f, 16f, 3f); path(7f to 9f, 11f to 12f, 7f to 15f); line(o(13f, 15.5f), o(17f, 15.5f)) }
        Ic.Plus -> { line(o(12f, 5f), o(12f, 19f)); line(o(5f, 12f), o(19f, 12f)) }
        Ic.Chip -> { rr(6f, 6f, 12f, 12f, 2f); rr(9.5f, 9.5f, 5f, 5f, 1f, fill = true)
            for (i in 0 until 3) { val p = 8.5f + i * 3.5f; line(o(p, 2.5f), o(p, 6f)); line(o(p, 18f), o(p, 21.5f)); line(o(2.5f, p), o(6f, p)); line(o(18f, p), o(21.5f, p)) } }
        Ic.Back -> path(9f to 5f, 16f to 12f, 9f to 19f)
        Ic.ChevL -> path(15f to 5f, 8f to 12f, 15f to 19f)
        Ic.Trash -> { path(4f to 7f, 20f to 7f); path(9f to 7f, 9f to 4f, 15f to 4f, 15f to 7f); path(6f to 7f, 7f to 20f, 17f to 20f, 18f to 7f); line(o(10f, 11f), o(10f, 16f)); line(o(14f, 11f), o(14f, 16f)) }
        Ic.Server -> { rr(3f, 4f, 18f, 7f, 2.5f); rr(3f, 13f, 18f, 7f, 2.5f); drawCircle(c, 1f * k, o(7f, 7.5f)); drawCircle(c, 1f * k, o(7f, 16.5f)) }
        Ic.Wifi -> { drawArc(c, 215f, 110f, false, o(2f, 6f), Size(20f * k, 20f * k), style = st); drawArc(c, 220f, 100f, false, o(6f, 10f), Size(12f * k, 12f * k), style = st); drawCircle(c, 1.2f * k, o(12f, 18f)) }
        Ic.Search -> { drawCircle(c, 6.5f * k, o(10.5f, 10.5f), style = st); line(o(15.5f, 15.5f), o(20f, 20f)) }
        Ic.Shield -> { path(12f to 3f, 20f to 6f, 20f to 12f, 12f to 21f, 4f to 12f, 4f to 6f, close = true); path(8.5f to 12f, 11f to 14.5f, 15.5f to 9.5f) }
        Ic.Refresh -> { drawArc(c, 20f, 290f, false, o(4f, 4f), Size(16f * k, 16f * k), style = st); path(18f to 2.5f, 19.5f to 7.5f, 14.5f to 8f) }
        Ic.Info -> { drawCircle(c, 9f * k, o(12f, 12f), style = st); line(o(12f, 11f), o(12f, 16.5f)); drawCircle(c, 1f * k, o(12f, 7.8f)) }
    }
}

/** شعار بايثون المبسّط (أزرق + أصفر) */
@Composable
fun PyLogo(size: Dp = 44.dp, gap: Color = C.bg) {
    Canvas(Modifier.size(size)) {
        val k = this.size.minDimension / 24f
        fun rr(x: Float, y: Float, w: Float, h: Float, r: Float, col: Color, stroke: Float = 0f) =
            if (stroke == 0f) drawRoundRect(col, Offset(x * k, y * k), Size(w * k, h * k), CornerRadius(r * k))
            else drawRoundRect(col, Offset(x * k, y * k), Size(w * k, h * k), CornerRadius(r * k), style = Stroke(stroke * k))
        rr(1f, 1f, 15.5f, 15.5f, 6f, C.pyBlue)
        rr(9f, 9f, 14f, 14f, 5.5f, gap, stroke = 2.2f)
        rr(9f, 9f, 14f, 14f, 5.5f, C.pyYellow)
        drawCircle(Color.White, 1.3f * k, Offset(6.4f * k, 6f * k))
        drawCircle(Color(0xFF3B3B3B), 1.3f * k, Offset(17.6f * k, 18f * k))
    }
}
