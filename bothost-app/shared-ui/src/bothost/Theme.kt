package bothost

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

/** ألوان اللوحة السوداء (مستوحاة من لوحات استضافة بايثون) */
object C {
    val bg = Color(0xFF07090C)
    val surface = Color(0xFF0D1117)
    val card = Color(0xFF12171E)
    val card2 = Color(0xFF171D26)
    val border = Color(0xFF222A35)
    val text = Color(0xFFE6EDF3)
    val dim = Color(0xFF8B98A7)
    val faint = Color(0xFF5B6675)
    val pyBlue = Color(0xFF3776AB)
    val pyBlueL = Color(0xFF5CA2DD)
    val pyYellow = Color(0xFFFFD43B)
    val green = Color(0xFF3FB950)
    val red = Color(0xFFF85149)
    val orange = Color(0xFFE3A008)
    val console = Color(0xFF020305)
}

/** تُضبط من المنصة (سطح المكتب للمعاينة، أو موارد أندرويد) */
var UiFont: FontFamily = FontFamily.Default
var MonoFont: FontFamily = FontFamily.Monospace

@Composable
fun T(
    text: String, size: Int = 14, weight: FontWeight = FontWeight.Normal, color: Color = C.text,
    mono: Boolean = false, modifier: Modifier = Modifier, align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE,
    lineHeight: Int = 0,
) {
    BasicText(
        text, modifier,
        style = TextStyle(
            fontFamily = if (mono) MonoFont else UiFont, fontSize = size.sp, fontWeight = weight, color = color,
            textAlign = align ?: TextAlign.Unspecified,
            lineHeight = if (lineHeight > 0) lineHeight.sp else TextStyle.Default.lineHeight,
        ),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    )
}

val Bold = FontWeight.Bold
