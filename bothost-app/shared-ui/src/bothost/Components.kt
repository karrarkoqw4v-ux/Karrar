package bothost

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp

@Composable
fun Ltr(content: @Composable () -> Unit) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)

val Squircle = RoundedCornerShape(13.dp)

/** نقرة مع تغذية راجعة مرئية (شفافية عند الضغط) + نقرة مطوّلة اختيارية — بدون هذا لا يظهر أي رد فعل على الأندرويد */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.tap(enabled: Boolean = true, onLong: (() -> Unit)? = null, onClick: () -> Unit): Modifier = composed {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    this.graphicsLayer { alpha = if (pressed) .55f else 1f; val s = if (pressed) .97f else 1f; scaleX = s; scaleY = s }
        .combinedClickable(interactionSource = src, indication = null, enabled = enabled, onLongClick = onLong, onClick = onClick)
}

// ───── أزرار زجاجية "مائية" (Liquid Glass) ─────
/** سطح زجاجي: تدرّج شفاف + حافة لامعة + لمعة علوية */
fun Modifier.glass(color: Color, strong: Boolean, shape: androidx.compose.ui.graphics.Shape = Squircle): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(if (strong) listOf(color.copy(alpha = .95f), color.copy(alpha = .62f)) else listOf(color.copy(alpha = .30f), color.copy(alpha = .12f))))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (strong) .55f else .38f), Color.White.copy(alpha = .05f), color.copy(alpha = .35f))), shape)
    .drawBehind {
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (strong) .30f else .16f), Color.Transparent), endY = size.height * .55f),
            topLeft = androidx.compose.ui.geometry.Offset(size.width * .04f, 1.5f), size = androidx.compose.ui.geometry.Size(size.width * .92f, size.height * .5f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height * .3f))
    }

@Composable
fun FilledBtn(text: String, modifier: Modifier = Modifier, color: Color = C.blue, fg: Color = Color.White, ic: Ic? = null, h: Dp = 50.dp, enabled: Boolean = true, onClick: () -> Unit = {}) {
    Row(modifier.height(h).alpha(if (enabled) 1f else .45f).glass(color, true).tap(enabled, onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        if (ic != null) Icon(ic, 19.dp, fg)
        T(text, 17, Semi, fg)
    }
}

@Composable
fun TintedBtn(text: String, modifier: Modifier = Modifier, color: Color = C.blue, ic: Ic? = null, h: Dp = 44.dp, onClick: () -> Unit = {}) {
    Row(modifier.height(h).glass(color, false).tap(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
        if (ic != null) Icon(ic, 18.dp, color)
        T(text, 15, Semi, color)
    }
}

@Composable
fun PlainBtn(text: String, color: Color = C.blue, onClick: () -> Unit = {}) {
    Box(Modifier.tap(onClick = onClick).padding(horizontal = 6.dp, vertical = 8.dp)) { T(text, 17, FontWeight.Normal, color) }
}

@Composable
fun IosSwitch(on: Boolean, onChange: (Boolean) -> Unit = {}) = Ltr {
    Box(Modifier.width(51.dp).height(31.dp).clip(RoundedCornerShape(50)).background(if (on) C.green else Color(0xFF39393D)).tap { onChange(!on) },
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(Modifier.padding(2.dp).size(27.dp).clip(CircleShape).background(Color.White))
    }
}

// ───── قوائم مجمّعة (Inset Grouped) ─────
@Composable
fun SectionHeader(text: String) = T(text, 13, color = C.label2, modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 22.dp, bottom = 7.dp))

@Composable
fun SectionFooter(text: String) = T(text, 13, color = C.label2, lineHeight = 18, modifier = Modifier.padding(horizontal = 32.dp, vertical = 7.dp))

@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.group), content = content)
}

@Composable
fun Hairline() = Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(0.5.dp).background(C.sep))

@Composable
fun IconTile(ic: Ic, color: Color, size: Dp = 30.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(7.dp)).background(color), contentAlignment = Alignment.Center) { Icon(ic, size * 0.62f, Color.White) }
}

@Composable
fun Row_(title: String, modifier: Modifier = Modifier, sub: String? = null, tile: Pair<Ic, Color>? = null, titleColor: Color = C.label, chevron: Boolean = false,
         onClick: (() -> Unit)? = null, onLong: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().let { if (onClick != null) it.tap(onLong = onLong, onClick = onClick) else it }.heightIn(min = 46.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (tile != null) IconTile(tile.first, tile.second)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) { T(title, 17, color = titleColor); if (sub != null) T(sub, 13, color = C.label2) }
        trailing()
        if (chevron) Icon(Ic.ChevL, 15.dp, C.label3)
    }
}

@Composable
fun Dot(color: Color, size: Dp = 9.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun Pill(text: String, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = .18f)).padding(horizontal = 9.dp, vertical = 3.dp)) { T(text, 12, Semi, color) }
}

@Composable
fun Bar(p: Float, color: Color, h: Dp = 5.dp, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(50)).background(Color(0xFF3A3A3C))) {
        Box(Modifier.fillMaxWidth(p.coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(color))
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit = {}) {
    Row(modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF1C1C1E)).padding(2.dp)) {
        options.forEachIndexed { i, o ->
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(if (i == selected) Color(0xFF636366) else Color.Transparent).tap { onSelect(i) }, contentAlignment = Alignment.Center) {
                T(o, 13, if (i == selected) Semi else FontWeight.Normal)
            }
        }
    }
}

// ───── الشريط العلوي والسفلي ─────
@Composable
fun StatusBar() = Ltr {
    Row(Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically) {
        T("9:41", 15, Semi); Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            for (i in 1..4) Box(Modifier.width(3.dp).height((3 + i * 2).dp).clip(RoundedCornerShape(1.dp)).background(C.label))
            Spacer(Modifier.width(7.dp))
            Box(Modifier.width(24.dp).height(12.dp).clip(RoundedCornerShape(4.dp)).border(1.dp, C.label3, RoundedCornerShape(4.dp)).padding(1.5.dp)) { Box(Modifier.fillMaxWidth(.8f).fillMaxHeight().clip(RoundedCornerShape(2.5.dp)).background(C.label)) }
        }
    }
}

/** عنوان كبير (Large Title) كما في تطبيقات iPhone */
@Composable
fun LargeTitle(title: String, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        T(title, 34, Bold, modifier = Modifier.weight(1f)); trailing()
    }
}

/** شريط تنقل صغير: رجوع + عنوان في المنتصف */
@Composable
fun NavInline(title: String, back: String, onBack: () -> Unit = {}, trailing: @Composable RowScope.() -> Unit = {}) {
    Box(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp)) {
        Row(Modifier.align(Alignment.CenterStart).tap(onClick = onBack).padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Icon(Ic.Back, 20.dp, C.blue); T(back, 17, color = C.blue)
        }
        Ltr { T(title, 17, Semi, modifier = Modifier.align(Alignment.Center)) }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}

@Composable
fun TabBar(selected: Int, onSelect: (Int) -> Unit = {}) {
    val items = listOf(Ic.Folder to "الملفات", Ic.Dash to "لوحة التحكم", Ic.Gear to "الإعدادات")
    Column(Modifier.fillMaxWidth().background(Color(0xEB1C1C1E))) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(C.sep))
        Row(Modifier.fillMaxWidth().height(58.dp).padding(top = 6.dp)) {
            items.forEachIndexed { i, (ic, l) ->
                val on = i == selected
                Column(Modifier.weight(1f).tap { onSelect(i) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Icon(ic, 25.dp, if (on) C.blue else C.gray); T(l, 10, if (on) Semi else FontWeight.Normal, if (on) C.blue else C.gray)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun Phone(tab: Int? = null, onTab: (Int) -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(C.bg)) {
        Column(Modifier.weight(1f).fillMaxWidth(), content = content)
        if (tab != null) TabBar(tab, onTab)
    }
}

/** ورقة سفلية (Sheet) */
@Composable
fun BottomSheet(onDismiss: () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)).clickable(onClick = onDismiss), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(Color(0xFF1C1C1E)).clickable(enabled = false) {}.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(38.dp).height(5.dp).clip(RoundedCornerShape(50)).background(Color(0xFF48484A)))
            content()
            Spacer(Modifier.height(6.dp))
        }
    }
}

// ───── الكونسول ─────
enum class Kind { Ok, Info, Warn, Err, Dim, Cmd }

fun kindOf(k: String) = when (k) { "ok" -> Kind.Ok; "warn" -> Kind.Warn; "err" -> Kind.Err; "dim" -> Kind.Dim; "cmd" -> Kind.Cmd; else -> Kind.Info }

@Composable
fun Console(lines: List<LogLineUi>, modifier: Modifier = Modifier, title: String = "python main.py") = Ltr {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(C.console).border(0.5.dp, C.sep, RoundedCornerShape(12.dp))) {
        Row(Modifier.fillMaxWidth().background(Color(0xFF111113)).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Dot(Color(0xFFFF5F57), 9.dp); Dot(Color(0xFFFEBC2E), 9.dp); Dot(Color(0xFF28C840), 9.dp)
            Spacer(Modifier.width(6.dp)); T(title, 12, color = Color(0xFF8E8E93), mono = true)
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            lines.forEach { l ->
                val col = when (kindOf(l.k)) { Kind.Ok -> Color(0xFF32D74B); Kind.Info -> Color(0xFFE5E5EA); Kind.Warn -> Color(0xFFFFD60A); Kind.Err -> Color(0xFFFF6961); Kind.Dim -> Color(0xFF8E8E93); Kind.Cmd -> Color(0xFF64D2FF) }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (l.t.isNotEmpty()) T(l.t, 10, color = Color(0xFF636366), mono = true)
                    T(l.x, 11, if (kindOf(l.k) == Kind.Err || kindOf(l.k) == Kind.Ok) Bold else FontWeight.Normal, col, mono = true, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun Box2(content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) = androidx.compose.foundation.layout.Box { content() }
