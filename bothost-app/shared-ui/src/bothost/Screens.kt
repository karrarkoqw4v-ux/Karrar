package bothost

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ───────────────────────── مدخلات ─────────────────────────
@Composable
fun FieldRow(label: String, value: String, onChange: (String) -> Unit = {}, placeholder: String = "", password: Boolean = false) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        T(label, 17, modifier = Modifier.width(96.dp))
        Ltr {
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) T(placeholder, 17, color = C.label3)
                BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(fontFamily = UiFont, fontSize = 17.sp, color = C.label),
                    cursorBrush = SolidColor(C.blue), visualTransformation = if (password) PasswordVisualTransformation('●') else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

// ───────────────────────── 1) تسجيل الدخول ─────────────────────────
@Composable
fun LoginScreen(user: String, pass: String, busy: Boolean, error: String?, onUser: (String) -> Unit = {},
                onPass: (String) -> Unit = {}, onLogin: () -> Unit = {}) = Phone {
    Column(Modifier.fillMaxSize().padding(top = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.size(128.dp).background(Brush.radialGradient(listOf(C.blue.copy(alpha = .28f), Color.Transparent)), CircleShape))
            PyLogo(70.dp)
        }
        Spacer(Modifier.height(10.dp))
        Ltr { T("PyHost", 34, Bold) }
        T("استضافة بوتات تيليجرام · بايثون", 15, color = C.label2)
        Spacer(Modifier.height(26.dp))
        Group {
            FieldRow("المستخدم", user, onUser, "اسم المستخدم")
            Hairline2(); FieldRow("كلمة السر", pass, onPass, "••••••••", password = true)
        }
        if (error != null) T(error, 14, color = C.red, modifier = Modifier.padding(horizontal = 32.dp, vertical = 10.dp))
        else SectionFooter("أول دخول ينشئ حسابك على هذا الهاتف. بوتاتك تعمل داخل الهاتف نفسه بدون سيرفر.")
        Spacer(Modifier.height(10.dp))
        FilledBtn(if (busy) "جارٍ الدخول…" else "تسجيل الدخول", Modifier.padding(horizontal = 16.dp).fillMaxWidth(), enabled = !busy, onClick = onLogin)
        Spacer(Modifier.weight(1f))
        Ltr { T("v1.0.0", 12, color = C.label3, mono = true) }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
fun Hairline2() = Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(C.sep))

// ───────────────────────── 2) لوحة التحكم ─────────────────────────
@Composable
fun UptimeStrip(strip: List<Int>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.5.dp)) {
        strip.forEach { lvl ->
            val col = when (lvl) { 2 -> C.red; 1 -> C.orange; else -> C.green }
            Box(Modifier.weight(1f).height(18.dp).clip(RoundedCornerShape(3.dp)).background(col.copy(alpha = if (lvl == 0) .8f else 1f)))
        }
    }
}

@Composable
fun StatCell(v: String, l: String, c: Color, m: Modifier) = Column(m, horizontalAlignment = Alignment.CenterHorizontally) { T(v, 22, Bold, c); T(l, 11, color = C.label2, align = TextAlign.Center) }

fun eventText(e: EventUi?): String = when (e?.kind) {
    null -> "لا توجد أحداث — السيرفر يعمل بدون أي انقطاع"
    "server_outage" -> "انقطاع غير متوقع للسيرفر ${fmtAgo(e.ts)} لمدة ${fmtDuration((e.seconds ?: 0.0).toLong())}"
    "server_restart" -> "إعادة تشغيل مخطط للسيرفر ${fmtAgo(e.ts)}"
    "bot_restart" -> "إعادة تشغيل تلقائي لبوت ${fmtAgo(e.ts)} — ${e.detail}"
    "hot_update" -> "تحديث مباشر ${fmtAgo(e.ts)} — ${e.detail}"
    "bot_crash_loop" -> "توقف بوت بسبب انهيار متكرر ${fmtAgo(e.ts)}"
    else -> e.detail
}

@Composable
fun PanelScreen(ov: OverviewUi, onBot: (String) -> Unit = {}, onNew: () -> Unit = {}, onTab: (Int) -> Unit = {}) = Phone(tab = 1, onTab = onTab) {
    LargeTitle("لوحة التحكم") { IconTile(Ic.Plus, C.blue, 32.dp).let { Box(Modifier.tap(onClick = onNew)) { it } } }
    Column(Modifier.verticalScroll(rememberScrollStateX())) {
        val s = ov.server
        val bad = s.outages > 0
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.group).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dot(if (bad) C.orange else C.green, 10.dp); T(if (bad) "السيرفر يعمل — سُجّلت انقطاعات" else "السيرفر يعمل بدون توقف", 16, Semi, if (bad) C.orange else C.green)
                Spacer(Modifier.weight(1f)); Ltr { T("${s.availability}%", 14, Semi, C.label2, mono = true) }
            }
            Ltr { T(fmtDuration(s.uptime), 34, Bold, modifier = Modifier.align(Alignment.CenterHorizontally), mono = true) }
            T("مدة التشغيل المتواصل منذ آخر إقلاع", 13, color = C.label2, modifier = Modifier.align(Alignment.CenterHorizontally))
            UptimeStrip(s.strip)
            Row(Modifier.fillMaxWidth()) { T("اليوم", 11, color = C.label3); Spacer(Modifier.weight(1f)); T("قبل 30 يوماً", 11, color = C.label3) }
            Row(Modifier.fillMaxWidth()) {
                StatCell("${s.outages}", "مرات الإطفاء", if (s.outages == 0) C.green else C.red, Modifier.weight(1f))
                StatCell("${s.autoRestarts}", "إعادة تشغيل تلقائي", C.orange, Modifier.weight(1f))
                StatCell(if (s.longestOutage == 0) "0" else fmtDuration(s.longestOutage.toLong()), "أطول انقطاع", C.label, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF2C2C2E)).padding(11.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.Top) {
                Icon(Ic.Info, 18.dp, if (s.lastEvent == null) C.green else C.orange)
                T(eventText(s.lastEvent), 13, color = C.label2, modifier = Modifier.weight(1f), lineHeight = 19)
            }
        }
        SectionHeader("الموارد")
        Group {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                listOf(Triple("المعالج", s.cpu / 100, C.blue), Triple("الذاكرة", s.ram / 100, C.orange), Triple("التخزين", s.disk / 100, C.green)).forEach { (n, p, col) ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row { T(n, 13, color = C.label2); Spacer(Modifier.weight(1f)); Ltr { T("${(p * 100).toInt()}%", 13, Semi, col, mono = true) } }
                        Bar(p.toFloat(), col)
                    }
                }
            }
        }
        SectionHeader("البوتات (${ov.bots.size})")
        if (ov.bots.isEmpty()) Group { Row_("لا توجد بوتات بعد", sub = "اضغط + لإضافة بوت جديد") }
        else Group {
            ov.bots.forEachIndexed { i, b ->
                if (i > 0) Hairline()
                val (col, label) = stateStyle(b.state)
                Row_(b.name, sub = botSub(b), tile = Ic.Terminal to col.copy(alpha = if (b.state == "stopped") .6f else 1f), chevron = true, onClick = { onBot(b.id) }) { Pill(label, col) }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun rememberScrollStateX() = androidx.compose.foundation.rememberScrollState()

fun stateStyle(s: String): Pair<Color, String> = when (s) {
    "running" -> C.green to "يعمل"; "error" -> C.red to "خطأ"; "installing" -> C.blue to "يثبّت"; "starting" -> C.blue to "يبدأ"; else -> C.gray to "متوقف"
}
fun botSub(b: BotUi): String = when {
    b.state == "running" -> "@${b.username ?: "—"} · ${fmtDuration(b.uptime)} · ${fmtSize(b.mem)}"
    b.state == "error" -> b.error.take(46)
    else -> b.username?.let { "@$it" } ?: "لم يُشغَّل بعد"
}

// ───────────────────────── 3) لوحة التشغيل (الكونسول) ─────────────────────────
@Composable
fun StepIcon(st: String) {
    val col = when (st) { "done" -> C.green; "run" -> C.blue; "fail" -> C.red; else -> C.gray }
    Box(Modifier.size(24.dp).clip(CircleShape).background(if (st == "wait") Color.Transparent else col.copy(alpha = .18f)).border(1.5.dp, col, CircleShape), contentAlignment = Alignment.Center) {
        when (st) { "done" -> Icon(Ic.Check, 14.dp, col); "fail" -> Icon(Ic.Close, 13.dp, col); "run" -> Dot(col, 8.dp); else -> {} }
    }
}

@Composable
fun ConsoleScreen(bot: BotUi, lines: List<LogLineUi>, onBack: () -> Unit = {}, onAction: (String) -> Unit = {}) = Phone(tab = 1) {
    val (col, label) = stateStyle(bot.state)
    NavInline(bot.name, "لوحة التحكم", onBack) { Pill(label, col) }
    Column(Modifier.verticalScroll(rememberScrollStateX()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (bot.state) {
                "running" -> { TintedBtn("إيقاف", Modifier.weight(1f), C.red, Ic.Stop) { onAction("stop") }; TintedBtn("إعادة تشغيل", Modifier.weight(1.3f), C.orange, Ic.Restart) { onAction("restart") }; TintedBtn("تحديث مباشر", Modifier.weight(1.3f), C.yellow, Ic.Bolt) { onAction("hotupdate") } }
                "installing", "starting" -> TintedBtn("إلغاء", Modifier.weight(1f), C.red, Ic.Close) { onAction("stop") }
                else -> { FilledBtn("تشغيل", Modifier.weight(1f), C.green, ic = Ic.Play, h = 44.dp) { onAction("start") } }
            }
        }
        Group {
            bot.steps.forEachIndexed { i, s ->
                if (i > 0) Hairline2()
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StepIcon(s.state)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        T(s.label, 15, Semi, if (s.state == "wait") C.label3 else C.label)
                        T(s.detail, 12, color = if (s.state == "fail") C.red else C.label2)
                    }
                }
            }
        }
        if (bot.state == "installing" && bot.libTotal > 0) Column(Modifier.padding(horizontal = 20.dp)) {
            Bar(bot.libDone.toFloat() / bot.libTotal, C.blue, 6.dp); Spacer(Modifier.height(4.dp))
            Row { Ltr { T("${bot.libDone}/${bot.libTotal}", 12, Semi, C.blue, mono = true) }; Spacer(Modifier.weight(1f)); T("تثبيت دقيق وحقيقي", 11, color = C.label3) }
        }
        if (bot.state == "error") Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF2A1212)).border(0.5.dp, C.red.copy(alpha = .5f), RoundedCornerShape(12.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Ic.Warn, 20.dp, C.red); T("الأخطاء", 16, Semi, C.red) }
            Ltr { T(bot.error, 12, Semi, Color(0xFFFF9B94), mono = true) }
            if (bot.hint.isNotEmpty()) T("الحل المقترح: ${bot.hint}", 13, color = C.label2, lineHeight = 19)
            if (bot.canFix) FilledBtn("إصلاح تلقائي", Modifier.fillMaxWidth(), C.red, ic = Ic.Bolt, h = 42.dp) { onAction("fix") }
        }
        Console(lines.takeLast(40), Modifier.padding(horizontal = 16.dp).fillMaxWidth())
        Spacer(Modifier.height(14.dp))
    }
}

// ───────────────────────── 4) الملفات ─────────────────────────
@Composable
fun FilesScreen(botName: String, path: String, items: List<FileUi>, onBot: () -> Unit = {}, onOpen: (FileUi) -> Unit = {}, onUp: () -> Unit = {},
                onUpload: () -> Unit = {}, onZip: () -> Unit = {}, onNewFolder: () -> Unit = {}, onDelete: (FileUi) -> Unit = {}, onNewFile: () -> Unit = {}, onTab: (Int) -> Unit = {}) = Phone(tab = 0, onTab = onTab) {
    LargeTitle("الملفات")
    Column(Modifier.verticalScroll(rememberScrollStateX())) {
        Group { Row_("البوت", onClick = onBot, chevron = true, tile = Ic.Terminal to C.indigo) { Ltr { T(botName, 17, color = C.label2) } } }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledBtn("رفع ملفات", Modifier.weight(1f), ic = Ic.Upload, h = 42.dp, onClick = onUpload)
            TintedBtn("رفع ZIP", Modifier.weight(1f), C.yellow, Ic.Zip, 42.dp, onZip)
            TintedBtn("ملف", Modifier, C.green, Ic.Plus, 42.dp, onNewFile)
            TintedBtn("مجلد", Modifier, C.teal, Ic.Plus, 42.dp, onNewFolder)
        }
        if (path.isNotEmpty()) Group { Row_("..  ${path}", onClick = onUp, tile = Ic.Back to C.gray) {} }.also { Spacer(Modifier.height(8.dp)) }
        Group {
            if (items.isEmpty()) Row_("المجلد فارغ", sub = "ارفع ملفاتك أو ملفاً مضغوطاً")
            items.forEachIndexed { i, f ->
                if (i > 0) Hairline()
                val (ic, col) = when { f.dir -> Ic.Folder to C.blue; f.secret -> Ic.Lock to C.red; f.name.endsWith(".py") -> Ic.Code to C.yellow; f.name == "requirements.txt" -> Ic.File to C.green; else -> Ic.File to C.gray }
                Row_(f.name, sub = (if (f.main) "الملف الرئيسي · " else "") + (if (f.dir) "${f.children} عنصر" else fmtSize(f.size)) + (if (f.secret) " · محمي" else ""),
                    tile = ic to col, chevron = true, onClick = { onOpen(f) }, onLong = { onDelete(f) }) { if (f.main) Pill("main", C.yellow) }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ───────────────────────── 5) المحرر ─────────────────────────
private val KW = setOf("import", "from", "def", "async", "await", "class", "return", "if", "else", "elif", "for", "in", "while", "try", "except", "with", "as", "None", "True", "False", "not", "and", "or", "pass", "raise", "lambda", "yield", "finally")

fun highlight(text: String): AnnotatedString = buildAnnotatedString {
    val cKw = Color(0xFFFF7AB2); val cStr = Color(0xFFFC6A5D); val cCom = Color(0xFF7F8C98); val cFn = Color(0xFF67B7A4); val cNum = Color(0xFFD9C97C); val cTxt = Color(0xFFE5E5EA); val cDec = Color(0xFFBF8CF3)
    val lines = text.split("\n")
    lines.forEachIndexed { li, line ->
        val ci = line.indexOf('#'); val code = if (ci >= 0 && line.substring(0, ci).count { it == '"' || it == '\'' } % 2 == 0) line.substring(0, ci) else line
        var i = 0
        while (i < code.length) {
            val ch = code[i]
            when {
                ch == '"' || ch == '\'' -> { val j = code.indexOf(ch, i + 1).let { if (it < 0) code.length - 1 else it }; withStyle(SpanStyle(color = cStr)) { append(code.substring(i, j + 1)) }; i = j + 1 }
                ch == '@' -> { val j = (i + 1 until code.length).firstOrNull { !code[it].isLetterOrDigit() && code[it] != '.' && code[it] != '_' } ?: code.length; withStyle(SpanStyle(color = cDec)) { append(code.substring(i, j)) }; i = j }
                ch.isDigit() -> { val j = (i until code.length).firstOrNull { !code[it].isDigit() } ?: code.length; withStyle(SpanStyle(color = cNum)) { append(code.substring(i, j)) }; i = j }
                ch.isLetter() || ch == '_' -> {
                    val j = (i until code.length).firstOrNull { !code[it].isLetterOrDigit() && code[it] != '_' } ?: code.length; val w = code.substring(i, j)
                    val call = j < code.length && code[j] == '('; val def = code.substring(0, i).trimEnd().endsWith("def")
                    withStyle(SpanStyle(color = if (w in KW) cKw else if (def || call) cFn else cTxt)) { append(w) }; i = j
                }
                else -> { withStyle(SpanStyle(color = cTxt)) { append(ch) }; i++ }
            }
        }
        if (code.length < line.length) withStyle(SpanStyle(color = cCom)) { append(line.substring(code.length)) }
        if (li < lines.size - 1) append("\n")
    }
}

class HighlightTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString) = TransformedText(highlight(text.text), OffsetMapping.Identity)
}

@Composable
fun EditorScreen(file: String, back: String, text: String, dirty: Boolean, onText: (String) -> Unit = {}, onBack: () -> Unit = {}, onSave: () -> Unit = {}, onHot: () -> Unit = {}, toast: String? = null) = Phone(tab = 0) {
    NavInline(file, back, onBack) { PlainBtn(if (dirty) "حفظ" else "محفوظ", if (dirty) C.blue else C.label3, onSave) }
    Column(Modifier.padding(horizontal = 16.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF2B2713)).padding(11.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Ic.Bolt, 18.dp, C.yellow); T("التحديث المباشر يطبّق التعديل والبوت يعمل — بدون انقطاع في تيليجرام.", 12, color = C.label2, modifier = Modifier.weight(1f), lineHeight = 17)
        }
        val n = text.count { it == '\n' } + 1
        Ltr {
            Row(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(12.dp)).background(C.console).border(0.5.dp, C.sep, RoundedCornerShape(12.dp)).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(vertical = 10.dp)) {
                Box(Modifier.width(40.dp), contentAlignment = Alignment.TopEnd) { T((1..n).joinToString("\n"), 11, color = Color(0xFF48484A), mono = true, modifier = Modifier.padding(end = 8.dp), lineHeight = 16, align = TextAlign.End) }
                Box(Modifier.width(0.5.dp).fillMaxHeight().background(C.sep))
                Box(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = 10.dp, end = 10.dp)) {
                    BasicTextField(text, onText, textStyle = TextStyle(fontFamily = MonoFont, fontSize = 11.sp, lineHeight = 16.sp, color = C.label), cursorBrush = SolidColor(C.blue),
                        visualTransformation = if (text.length < 40_000) HighlightTransformation() else VisualTransformation.None, modifier = Modifier.width(700.dp))
                }
            }
        }
        if (toast != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF12301C)).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Ic.Check, 20.dp, C.green); T(toast, 13, color = C.label2, modifier = Modifier.weight(1f), lineHeight = 18)
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TintedBtn("حفظ", Modifier.weight(1f), C.blue, Ic.Save, 46.dp, onSave)
            FilledBtn("حفظ وتحديث مباشر", Modifier.weight(2.2f), C.blue, ic = Ic.Bolt, h = 46.dp, onClick = onHot)
        }
    }
}

// ───────────────────────── 6) الإعدادات ─────────────────────────
@Composable
fun SettingsScreen(user: String, server: String, version: String, upd: UpdateUi?, checking: Boolean, onCheck: () -> Unit = {}, onApply: () -> Unit = {}, onLang: () -> Unit = {},
                   onLogout: () -> Unit = {}, onTab: (Int) -> Unit = {}, onServer: () -> Unit = {}, proxy: String = "", onProxy: () -> Unit = {}, autoRestart: Boolean = true, autoStart: Boolean = true) = Phone(tab = 2, onTab = onTab) {
    LargeTitle("الإعدادات")
    Column(Modifier.verticalScroll(rememberScrollStateX())) {
        Group {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(Brush.linearGradient(listOf(C.blue, C.indigo))), contentAlignment = Alignment.Center) { Ltr { T(user.take(1).uppercase(), 24, Bold) } }
                Column(Modifier.weight(1f)) { Ltr { T(user, 20, Bold) }; T("كل الملفات والتشغيل محفوظة في حسابك", 13, color = C.label2) }
            }
            Hairline(); Row_("الخادم", tile = Ic.Server to C.gray, chevron = true, onClick = onServer) { Ltr { T(server.removePrefix("https://").removePrefix("http://").take(26), 14, color = C.label2) } }
        }
        SectionHeader("التحديثات عن بُعد")
        Group {
            Row_("الإصدار الحالي", tile = Ic.Download to C.blue) { Ltr { T("v$version", 15, color = C.label2, mono = true) } }
            Hairline()
            if (upd != null && upd.available) {
                Row_("الإصدار ${upd.latest} متاح", sub = upd.notes.ifEmpty { "تحسينات وإصلاحات" }, tile = Ic.Bolt to C.green) { Pill("جديد", C.green) }
                Hairline(); Row_("تحديث الآن", titleColor = C.blue, onClick = onApply, tile = Ic.Download to C.blue)
            } else Row_(if (checking) "جارٍ التحقق…" else "التحقق من التحديثات", titleColor = C.blue, onClick = onCheck, tile = Ic.Refresh to C.blue,
                sub = when { upd == null -> null; !upd.configured -> "لم يُضبط رابط التحديثات في السيرفر"; else -> "أنت على آخر إصدار" })
        }
        SectionHeader("التشغيل")
        Group {
            Row_("إعادة التشغيل التلقائي", sub = "يعيد البوت خلال ثوانٍ عند الانهيار", tile = Ic.Restart to C.orange) { IosSwitch(autoRestart) }
            Hairline(); Row_("تشغيل البوتات مع السيرفر", sub = "بعد أي إعادة إقلاع", tile = Ic.Bolt to C.yellow) { IosSwitch(autoStart) }
            Hairline(); Row_("وكيل الاتصال (Proxy)", sub = if (proxy.isEmpty()) "غير مفعّل — لحجب تيليجرام" else "مفعّل", onClick = onProxy, chevron = true, tile = Ic.Wifi to C.teal)
            Hairline(); Row_("تثبيت المكاتب الدقيق", sub = "فحص حقيقي لـ requirements.txt", tile = Ic.Shield to C.green) { IosSwitch(true) }
        }
        SectionHeader("عام")
        Group {
            Row_("اللغة", onClick = onLang, chevron = true, tile = Ic.Globe to C.blue) { T("العربية", 17, color = C.label2) }
            Hairline(); Row_("نسخة بايثون", tile = Ic.Code to C.indigo) { Ltr { T("3.12", 15, color = C.label2, mono = true) } }
        }
        Spacer(Modifier.height(18.dp))
        Group { Row_("تسجيل الخروج", titleColor = C.red, onClick = onLogout) }
        Spacer(Modifier.height(20.dp))
    }
}

// ───────────────────────── الأوراق السفلية ─────────────────────────
@Composable
fun UploadSheet(progress: Float?, progressText: String, onFiles: () -> Unit = {}, onZip: () -> Unit = {}, onClose: () -> Unit = {}) = BottomSheet(onClose) {
    Row(verticalAlignment = Alignment.CenterVertically) { T("رفع الملفات", 20, Bold, modifier = Modifier.weight(1f)); PlainBtn("إغلاق", onClick = onClose) }
    Group(Modifier.padding(0.dp)) {
        Row_("ملفات فردية", sub = "main.py وأي ملفات أخرى", tile = Ic.Upload to C.blue, chevron = true, onClick = onFiles)
        Hairline(); Row_("ملف مضغوط ZIP", sub = "يُفكّ تلقائياً ويُسحب كل محتواه للمجلد الرئيسي", tile = Ic.Zip to C.yellow, chevron = true, onClick = onZip)
    }
    if (progress != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.elev).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row { T(progressText, 14, Semi, modifier = Modifier.weight(1f)); Ltr { T("${(progress * 100).toInt()}%", 14, Semi, C.blue, mono = true) } }
        Bar(progress, C.blue, 6.dp)
    }
}

@Composable
fun NewBotSheet(name: String, onName: (String) -> Unit = {}, onCreate: () -> Unit = {}, onClose: () -> Unit = {}, title: String = "بوت جديد", label: String = "الاسم", hint: String = "my-bot") = BottomSheet(onClose) {
    Row(verticalAlignment = Alignment.CenterVertically) { T(title, 20, Bold, modifier = Modifier.weight(1f)); PlainBtn("إلغاء", onClick = onClose) }
    Group(Modifier.padding(0.dp)) { FieldRow(label, name, onName, hint) }
    FilledBtn("إنشاء", Modifier.fillMaxWidth(), enabled = name.isNotBlank(), onClick = onCreate)
}

@Composable
fun LangSheet(onClose: () -> Unit = {}) = BottomSheet(onClose) {
    T("اللغة", 20, Bold); T("الواجهة حالياً بالعربية. الإنجليزية قيد الإعداد.", 13, color = C.label2)
    Group(Modifier.padding(0.dp)) {
        Row_("العربية", sub = "من اليمين إلى اليسار", tile = Ic.Globe to C.blue) { Icon(Ic.Check, 20.dp, C.blue) }
        Hairline(); Row_("English", sub = "قريباً", tile = Ic.Globe to C.gray, titleColor = C.label3)
    }
}

@Composable
fun ServerSheet(local: Boolean, url: String, user: String, pass: String, busy: Boolean, error: String?, onUrl: (String) -> Unit = {}, onUser: (String) -> Unit = {},
                onPass: (String) -> Unit = {}, onConnect: () -> Unit = {}, onLocal: () -> Unit = {}, onClose: () -> Unit = {}) = BottomSheet(onClose) {
    Row(verticalAlignment = Alignment.CenterVertically) { T("الخادم", 20, Bold, modifier = Modifier.weight(1f)); PlainBtn("إغلاق", onClick = onClose) }
    Group(Modifier.padding(0.dp)) { Row_("هذا الهاتف", sub = "البوتات تعمل داخل الجوال بدون سيرفر", tile = Ic.Chip to C.green, onClick = onLocal) { if (local) Icon(Ic.Check, 20.dp, C.blue) } }
    SectionFooter("أو اتصل بسيرفر PyHost خارجي (اختياري):")
    Group(Modifier.padding(0.dp)) {
        FieldRow("الرابط", url, onUrl, "https://…"); Hairline2(); FieldRow("المستخدم", user, onUser, "اسم المستخدم"); Hairline2(); FieldRow("كلمة السر", pass, onPass, "••••••••", password = true)
    }
    if (error != null) T(error, 13, color = C.red)
    FilledBtn(if (busy) "جارٍ الاتصال…" else "اتصال بالسيرفر", Modifier.fillMaxWidth(), enabled = !busy && url.isNotBlank(), onClick = onConnect)
}

@Composable
fun ProxySheet(value: String, onValue: (String) -> Unit = {}, onSave: () -> Unit = {}, onClose: () -> Unit = {}) = BottomSheet(onClose) {
    Row(verticalAlignment = Alignment.CenterVertically) { T("وكيل الاتصال", 20, Bold, modifier = Modifier.weight(1f)); PlainBtn("إغلاق", onClick = onClose) }
    T("إذا كان تيليجرام محجوباً على شبكتك (يظهر Network is unreachable)، ضع وكيل SOCKS5 أو HTTP هنا ليستخدمه البوت. اتركه فارغاً لتعطيله.", 13, color = C.label2, lineHeight = 19)
    Group(Modifier.padding(0.dp)) { FieldRow("الوكيل", value, onValue, "socks5://host:1080") }
    FilledBtn("حفظ", Modifier.fillMaxWidth(), onClick = onSave)
}

@Composable
fun DeleteSheet(name: String, onDelete: () -> Unit = {}, onClose: () -> Unit = {}) = BottomSheet(onClose) {
    T("حذف «$name»؟", 20, Bold); T("لا يمكن التراجع عن الحذف.", 13, color = C.label2)
    FilledBtn("حذف", Modifier.fillMaxWidth(), C.red, ic = Ic.Trash, onClick = onDelete)
    TintedBtn("إلغاء", Modifier.fillMaxWidth(), C.gray, onClick = onClose)
}

@Composable
fun Toast(text: String, modifier: Modifier = Modifier) = Row(modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().glass(C.elev, true, RoundedCornerShape(14.dp)).padding(13.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Ic.Info, 18.dp, Color.White); T(text, 14, Semi, modifier = Modifier.weight(1f), lineHeight = 19) }
