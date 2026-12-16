package bothost

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection

@Composable
fun Ltr(content: @Composable () -> Unit) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)

@Composable
fun Card(modifier: Modifier = Modifier, pad: Dp = 14.dp, border: Color = C.border, bg: Color = C.card, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(bg).border(1.dp, border, RoundedCornerShape(18.dp)).padding(pad), content = content)
}

@Composable
fun Dot(color: Color, size: Dp = 9.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun Chip(text: String, color: Color, dot: Boolean = true) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50))
        .padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (dot) Dot(color, 7.dp)
        T(text, 12, Bold, color)
    }
}

@Composable
fun Bar(p: Float, color: Color, h: Dp = 7.dp, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(50)).background(Color(0xFF1B222C))) {
        Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(color.copy(alpha = .75f), color))))
    }
}

@Composable
fun PrimaryBtn(text: String, ic: Ic? = null, modifier: Modifier = Modifier, colors: List<Color> = listOf(C.pyBlue, C.pyBlueL), fg: Color = Color.White, h: Dp = 50.dp) {
    Row(modifier.height(h).clip(RoundedCornerShape(14.dp)).background(Brush.horizontalGradient(colors)).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        if (ic != null) Icon(ic, 20.dp, fg)
        T(text, 15, Bold, fg)
    }
}

@Composable
fun GhostBtn(text: String, ic: Ic? = null, color: Color = C.text, modifier: Modifier = Modifier, h: Dp = 42.dp) {
    Row(modifier.height(h).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = .08f)).border(1.dp, color.copy(alpha = .28f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
        if (ic != null) Icon(ic, 18.dp, color)
        T(text, 13, Bold, color)
    }
}

@Composable
fun IconBtn(ic: Ic, color: Color = C.dim, bg: Color = C.card2, size: Dp = 38.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(11.dp)).background(bg).border(1.dp, C.border, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) { Icon(ic, 19.dp, color) }
}

@Composable
fun Toggle(on: Boolean) {
    Box(Modifier.width(46.dp).height(26.dp).clip(RoundedCornerShape(50)).background(if (on) C.pyBlue else Color(0xFF28303B)), contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(Modifier.padding(3.dp).size(20.dp).clip(CircleShape).background(Color.White))
    }
}

@Composable
fun StatusBar() {
    Ltr {
        Row(Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            T("9:41", 13, Bold, C.text); Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                for (i in 1..4) Box(Modifier.width(3.dp).height((3 + i * 2).dp).clip(RoundedCornerShape(1.dp)).background(C.text))
                Spacer(Modifier.width(7.dp))
                Box(Modifier.width(22.dp).height(11.dp).clip(RoundedCornerShape(3.dp)).border(1.dp, C.text, RoundedCornerShape(3.dp)).padding(1.5.dp)) { Box(Modifier.fillMaxWidth(.8f).fillMaxHeight().clip(RoundedCornerShape(1.5.dp)).background(C.green)) }
            }
        }
    }
}

@Composable
fun TopBar(title: String, sub: String? = null, back: Boolean = false, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (back) IconBtn(Ic.Back, C.text)
        Column(Modifier.weight(1f)) { T(title, 20, Bold); if (sub != null) T(sub, 12, color = C.dim, mono = false) }
        trailing()
    }
}

@Composable
fun BottomNav(selected: Int) {
    val items = listOf(Ic.Folder to "الملفات", Ic.Dash to "لوحة التحكم", Ic.Gear to "الإعدادات")
    Row(Modifier.fillMaxWidth().background(C.surface).border(1.dp, C.border).padding(horizontal = 12.dp, vertical = 8.dp).height(56.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        items.forEachIndexed { i, (ic, label) ->
            val on = i == selected
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) C.pyBlue.copy(alpha = .16f) else Color.Transparent), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(ic, 22.dp, if (on) C.pyBlueL else C.faint)
                T(label, 11, if (on) Bold else FontWeight.Normal, if (on) C.pyBlueL else C.faint)
            }
        }
    }
}

/** إطار الهاتف: شريط الحالة + المحتوى + (اختياري) شريط تنقل سفلي */
@Composable
fun Phone(nav: Int? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(C.bg)) {
        StatusBar()
        Column(Modifier.weight(1f).fillMaxWidth(), content = content)
        if (nav != null) BottomNav(nav)
    }
}

enum class Kind { Ok, Info, Warn, Err, Dim, Cmd }
data class Line(val t: String, val kind: Kind = Kind.Info, val time: String = "")

@Composable
fun Console(lines: List<Line>, modifier: Modifier = Modifier) {
    Ltr {
        Column(modifier.clip(RoundedCornerShape(16.dp)).background(C.console).border(1.dp, C.border, RoundedCornerShape(16.dp))) {
            Row(Modifier.fillMaxWidth().background(Color(0xFF0A0D12)).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Dot(Color(0xFFFF5F57), 9.dp); Dot(Color(0xFFFEBC2E), 9.dp); Dot(Color(0xFF28C840), 9.dp)
                Spacer(Modifier.width(6.dp)); T("python main.py", 12, color = C.faint, mono = true)
            }
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                lines.forEach { l ->
                    val col = when (l.kind) { Kind.Ok -> Color(0xFF56D364); Kind.Info -> Color(0xFFC9D1D9); Kind.Warn -> Color(0xFFE3B341); Kind.Err -> Color(0xFFFF7B72); Kind.Dim -> Color(0xFF6E7681); Kind.Cmd -> C.pyBlueL }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (l.time.isNotEmpty()) T(l.time, 11, color = Color(0xFF4D5560), mono = true)
                        T(l.t, 11, if (l.kind == Kind.Err || l.kind == Kind.Ok) Bold else FontWeight.Normal, col, mono = true, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private fun hasArabic(s: String) = s.any { it in '\u0600'..'\u06FF' }

/** سطر معلومات: كل جزء مستقل حتى لا يختلط ترتيب الأرقام والحروف اللاتينية مع العربية */
@Composable
fun MetaRow(parts: List<String>, color: Color = C.dim, size: Int = 11, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { i, p ->
            if (i > 0) T("·", size, color = color)
            if (hasArabic(p)) T(p, size, color = color) else Ltr { T(p, size, color = color) }
        }
    }
}
