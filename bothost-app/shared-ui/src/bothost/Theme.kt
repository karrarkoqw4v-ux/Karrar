package bothost

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

/** ألوان iOS (الوضع الداكن) — systemBackground / groupedBackground / separator ... */
object C {
    val bg = Color(0xFF000000)
    val group = Color(0xFF1C1C1E)
    val elev = Color(0xFF2C2C2E)
    val sep = Color(0xFF38383A)
    val label = Color(0xFFFFFFFF)
    val label2 = Color(0x99EBEBF5)
    val label3 = Color(0x4DEBEBF5)
    val blue = Color(0xFF0A84FF)
    val green = Color(0xFF30D158)
    val red = Color(0xFFFF453A)
    val orange = Color(0xFFFF9F0A)
    val yellow = Color(0xFFFFD60A)
    val indigo = Color(0xFF5E5CE6)
    val teal = Color(0xFF64D2FF)
    val gray = Color(0xFF8E8E93)
    val pyBlue = Color(0xFF3776AB)
    val pyYellow = Color(0xFFFFD43B)
    val console = Color(0xFF000000)
}

/** تُضبط من المنصة (سطح المكتب للمعاينة أو أصول أندرويد) */
var UiFont: FontFamily = FontFamily.Default
var MonoFont: FontFamily = FontFamily.Monospace

@Composable
fun T(
    text: String, size: Int = 17, weight: FontWeight = FontWeight.Normal, color: Color = C.label,
    mono: Boolean = false, modifier: Modifier = Modifier, align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, lineHeight: Int = 0,
) {
    BasicText(
        bidi(text), modifier,
        style = TextStyle(fontFamily = if (mono) MonoFont else UiFont, fontSize = size.sp, fontWeight = weight, color = color,
            textAlign = align ?: TextAlign.Unspecified, lineHeight = if (lineHeight > 0) lineHeight.sp else TextStyle.Default.lineHeight),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    )
}

val Bold = FontWeight.Bold
val Semi = FontWeight.SemiBold

/** يثبّت اتجاه النص: إذا بدأ بحرف لاتيني (أو رمز) يُعرض كـ LTR حتى لا ينقلب مثل ".env" و "@bot". */
fun bidi(t: String): String {
    val f = t.firstOrNull { it.isLetter() } ?: return t
    val arabic = f.code in 0x0600..0x06FF || f.code in 0x0750..0x077F
    return if (!arabic) "\u200E$t" else t
}
