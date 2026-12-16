package bothost

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val KW = setOf("import", "from", "def", "async", "await", "class", "return", "if", "else", "elif", "for", "in", "while", "try", "except", "with", "as", "None", "True", "False", "not", "and", "or", "pass", "raise")
private val CKW = Color(0xFFFF7B72); private val CSTR = Color(0xFFA5D6FF); private val CCOM = Color(0xFF6E7681); private val CDEC = Color(0xFFD2A8FF)
private val CFN = Color(0xFFD2A8FF); private val CNUM = Color(0xFF79C0FF); private val CTXT = Color(0xFFC9D1D9)

private fun highlight(line: String) = buildAnnotatedString {
    val ci = line.indexOf('#'); val code = if (ci >= 0) line.substring(0, ci) else line
    var i = 0
    while (i < code.length) {
        val ch = code[i]
        when {
            ch == '"' || ch == '\'' -> { val j = code.indexOf(ch, i + 1).let { if (it < 0) code.length - 1 else it }; withStyle(SpanStyle(color = CSTR)) { append(code.substring(i, j + 1)) }; i = j + 1 }
            ch == '@' -> { val j = (i + 1 until code.length).firstOrNull { !code[it].isLetterOrDigit() && code[it] != '.' && code[it] != '_' } ?: code.length; withStyle(SpanStyle(color = CDEC)) { append(code.substring(i, j)) }; i = j }
            ch.isDigit() -> { val j = (i until code.length).firstOrNull { !code[it].isDigit() } ?: code.length; withStyle(SpanStyle(color = CNUM)) { append(code.substring(i, j)) }; i = j }
            ch.isLetter() || ch == '_' -> {
                val j = (i until code.length).firstOrNull { !code[it].isLetterOrDigit() && code[it] != '_' } ?: code.length; val w = code.substring(i, j)
                val isCall = j < code.length && code[j] == '('
                val prevDef = code.substring(0, i).trimEnd().endsWith("def")
                withStyle(SpanStyle(color = if (w in KW) CKW else if (prevDef || isCall) CFN else CTXT)) { append(w) }; i = j
            }
            else -> { withStyle(SpanStyle(color = CTXT)) { append(ch) }; i++ }
        }
    }
    if (ci >= 0) withStyle(SpanStyle(color = CCOM)) { append(line.substring(ci)) }
}

@Composable
fun EditorScreen() = Phone(nav = 0) {
    TopBar("main.py", "voice-bot", back = true) { Chip("محفوظ", C.green) }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostBtn("حفظ", Ic.Save, C.text, Modifier.weight(1f), h = 46.dp)
            PrimaryBtn("حفظ وتحديث مباشر", Ic.Bolt, Modifier.weight(2.2f), colors = listOf(C.pyBlue, C.pyBlueL), h = 46.dp)
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.pyYellow.copy(alpha = .10f)).border(1.dp, C.pyYellow.copy(alpha = .35f), RoundedCornerShape(12.dp)).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Ic.Bolt, 18.dp, C.pyYellow); T("التحديث المباشر يطبّق التعديل والبوت يعمل — بدون إيقاف ولا انقطاع في تيليجرام.", 12, color = C.dim, modifier = Modifier.weight(1f), lineHeight = 18)
        }
        val code = listOf(
            "import asyncio, os", "from aiogram import Bot, Dispatcher, F", "from aiogram.filters import CommandStart", "from dotenv import load_dotenv", "",
            "load_dotenv()", "TOKEN = os.environ[\"BOT_TOKEN\"]", "dp = Dispatcher()", "", "@dp.message(CommandStart())", "async def start(m):",
            "    # رسالة الترحيب", "    await m.answer(WELCOME)", "", "@dp.message(F.text)", "async def convert(m):", "    text = m.text.strip()",
            "    if len(text) > 300:", "        return await m.answer(\"النص طويل\")", "    await synth(text, 3)", "", "async def main():", "    bot = Bot(TOKEN)", "    await dp.start_polling(bot)")
        Ltr {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.console).border(1.dp, C.border, RoundedCornerShape(16.dp)).padding(vertical = 10.dp)) {
                Column(Modifier.width(34.dp), horizontalAlignment = Alignment.End) { code.indices.forEach { T("${it + 1}", 11, color = Color(0xFF454D58), mono = true, modifier = Modifier.padding(end = 8.dp), lineHeight = 16) } }
                Box(Modifier.width(1.dp).height((code.size * 16).dp).background(C.border))
                Column(Modifier.padding(start = 10.dp)) { code.forEach { BasicText(highlight(it), style = TextStyle(fontFamily = MonoFont, fontSize = 11.sp, lineHeight = 16.sp)) } }
            }
        }
        Ltr {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.card2).border(1.dp, C.border, RoundedCornerShape(12.dp)).padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("Tab", "(", ")", "[", "]", "{", "}", ":", "\"", "'", "#").forEach { T(it, 15, Bold, C.pyBlueL, mono = true) }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF0E1A14)).border(1.dp, C.green.copy(alpha = .5f), RoundedCornerShape(14.dp)).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Ic.Check, 20.dp, C.green)
            Column { T("تم التحديث المباشر", 14, Bold, C.green); T("طُبّق التعديل خلال 0.4 ثانية — البوت لم يتوقف", 12, color = C.dim) }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
fun SetRow(ic: Ic, title: String, sub: String? = null, icCol: Color = C.pyBlueL, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(icCol.copy(alpha = .13f)), contentAlignment = Alignment.Center) { Icon(ic, 19.dp, icCol) }
        Column(Modifier.weight(1f)) { T(title, 14, Bold); if (sub != null) T(sub, 11, color = C.dim) }
        trailing()
    }
}

@Composable
fun SettingsScreen(sheet: Boolean = false) {
    Box(Modifier.fillMaxSize()) {
        Phone(nav = 2) {
            TopBar("الإعدادات", "الحساب والتحديثات والتشغيل")
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Card(pad = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(46.dp).clip(CircleShape).background(Brush.linearGradient(listOf(C.pyBlue, C.pyYellow))), contentAlignment = Alignment.Center) { Ltr { T("N", 20, Bold, Color.White) } }
                        Column(Modifier.weight(1f)) { Ltr { T("nnyl", 17, Bold) }; T("حسابك · كل الملفات والتشغيل محفوظة فيه", 11, color = C.dim) }
                        Chip("نشط", C.green)
                    }
                }
                Card(pad = 12.dp, border = C.pyBlue.copy(alpha = .5f), bg = Color(0xFF0E1522)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Ic.Download, 20.dp, C.pyBlueL); T("التحديثات عن بُعد", 15, Bold); Spacer(Modifier.weight(1f)); Ltr { T("v1.0.0", 12, color = C.dim, mono = true) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = .3f)).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Ltr { T("v1.1.0", 14, Bold, C.green, mono = true) }; Chip("جديد", C.green, false) }
                            MetaRow(listOf("محرر أسرع", "تثبيت أدق للمكاتب", "إصلاحات", "4.2 MB")) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { GhostBtn("التحقق من التحديثات", Ic.Refresh, C.pyBlueL, Modifier.weight(1f), h = 40.dp); PrimaryBtn("تحديث الآن", Ic.Download, Modifier.weight(1f), h = 40.dp) }
                }
                Card(pad = 8.dp) {
                    SetRow(Ic.Globe, "اللغة", "العربية · English") { Chip("العربية", C.pyBlueL, false) }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.border))
                    SetRow(Ic.Restart, "إعادة التشغيل التلقائي عند الانهيار", "يعيد البوت خلال ثوانٍ", C.orange) { Toggle(true) }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.border))
                    SetRow(Ic.Bolt, "تشغيل البوتات تلقائياً مع السيرفر", "بعد أي إعادة إقلاع", C.pyYellow) { Toggle(true) }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.border))
                    SetRow(Ic.Shield, "تثبيت المكاتب الدقيق", "فحص حقيقي لـ requirements.txt", C.green) { Toggle(true) }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.border))
                    SetRow(Ic.Save, "نسخة احتياطية يومية", "تُحفظ ملفاتك وبياناتك", C.pyBlueL) { Toggle(true) }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.border))
                    SetRow(Ic.Code, "نسخة بايثون", "ملف التشغيل الرئيسي main.py", C.pyYellow) { Ltr { T("3.12.3", 13, Bold, C.dim, mono = true) } }
                }
            }
        }
        if (sheet) LanguageSheet()
    }
}

@Composable
fun LanguageSheet() {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .62f)), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(C.surface).border(1.dp, C.border, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(44.dp).height(4.dp).clip(RoundedCornerShape(50)).background(C.border))
            T("اختيار اللغة", 19, Bold)
            T("تتغير الواجهة كاملة فوراً (النصوص والاتجاه)", 12, color = C.dim)
            listOf(Triple("العربية", "RTL · الواجهة من اليمين", true), Triple("English", "LTR · Left-to-right layout", false)).forEach { (n, s, on) ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (on) C.pyBlue.copy(alpha = .14f) else C.card).border(1.dp, if (on) C.pyBlueL else C.border, RoundedCornerShape(16.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Ic.Globe, 24.dp, if (on) C.pyBlueL else C.faint)
                    Column(Modifier.weight(1f)) { T(n, 16, Bold); T(s, 12, color = C.dim) }
                    if (on) Icon(Ic.Check, 22.dp, C.pyBlueL)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
