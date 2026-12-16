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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class St { Done, Run, Fail, Wait }

@Composable
fun StepRow(label: String, detail: List<String>, st: St, last: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.Top) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val col = when (st) { St.Done -> C.green; St.Run -> C.pyBlueL; St.Fail -> C.red; St.Wait -> C.faint }
            Box(Modifier.size(24.dp).clip(CircleShape).background(col.copy(alpha = .15f)).border(1.5.dp, col, CircleShape), contentAlignment = Alignment.Center) {
                when (st) { St.Done -> Icon(Ic.Check, 14.dp, col); St.Fail -> Icon(Ic.Close, 13.dp, col); St.Run -> Dot(col, 8.dp); St.Wait -> {} }
            }
            if (!last) Box(Modifier.width(2.dp).height(10.dp).background(C.border))
        }
        Column(Modifier.weight(1f).padding(top = 1.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            T(label, 13, Bold, if (st == St.Wait) C.faint else C.text)
            MetaRow(detail, if (st == St.Fail) C.red else C.dim, 11)
        }
    }
}

@Composable
fun ConsoleScreen(state: Int) = Phone(nav = 1) {
    val (chipTxt, chipCol) = when (state) { 0 -> "جارٍ التثبيت" to C.pyBlueL; 1 -> "يعمل" to C.green; else -> "خطأ" to C.red }
    TopBar("voice-bot".takeIf { state != 2 } ?: "matrix-bot", "لوحة التشغيل", back = true) { Chip(chipTxt, chipCol) }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state == 1) { GhostBtn("إيقاف", Ic.Stop, C.red, Modifier.weight(1f)); GhostBtn("إعادة تشغيل", Ic.Restart, C.orange, Modifier.weight(1.3f)); GhostBtn("تحديث مباشر", Ic.Bolt, C.pyYellow, Modifier.weight(1.3f)) }
            else if (state == 0) { GhostBtn("إلغاء", Ic.Close, C.red, Modifier.weight(1f)); GhostBtn("عرض الملفات", Ic.Folder, C.text, Modifier.weight(1.5f)) }
            else { GhostBtn("تشغيل", Ic.Play, C.green, Modifier.weight(1f)); GhostBtn("فتح الملف", Ic.Code, C.pyBlueL, Modifier.weight(1.2f)); GhostBtn("الملفات", Ic.Folder, C.text, Modifier.weight(1f)) }
        }
        Card(pad = 10.dp) {
            when (state) {
                1 -> { StepRow("فحص الملفات", listOf("main.py", "موجود", "4 مكتبات في requirements.txt"), St.Done); StepRow("التحقق من التوكن", listOf("صالح", "@STT5AR_bot"), St.Done); StepRow("تثبيت المكاتب", listOf("4 من 4 مكتبات", "ثُبّتت بنجاح"), St.Done)
                    StepRow("تشغيل البوت", listOf("العملية 2481", "71 MB"), St.Done); StepRow("الاتصال بتيليجرام", listOf("متصل", "زمن الاستجابة 38ms"), St.Done, true) }
                0 -> { StepRow("فحص الملفات", listOf("main.py", "موجود", "7 مكتبات في requirements.txt"), St.Done); StepRow("التحقق من التوكن", listOf("صالح", "@Thefalln1bot"), St.Done)
                    StepRow("تثبيت المكاتب", listOf("المكتبة 4 من 7", "aiohttp 3.10.5"), St.Run); StepRow("تشغيل البوت", listOf("بانتظار التثبيت"), St.Wait); StepRow("الاتصال بتيليجرام", listOf("بانتظار التشغيل"), St.Wait, true) }
                else -> { StepRow("فحص الملفات", listOf("main.py", "موجود", "5 مكتبات في requirements.txt"), St.Done); StepRow("التحقق من التوكن", listOf("صالح", "@z2n5bot"), St.Done)
                    StepRow("تثبيت المكاتب", listOf("فشل", "مكتبة غير موجودة"), St.Fail); StepRow("تشغيل البوت", listOf("لم يبدأ"), St.Wait); StepRow("الاتصال بتيليجرام", listOf("لم يبدأ"), St.Wait, true) }
            }
            if (state == 0) { Spacer(Modifier.height(10.dp)); Bar(.57f, C.pyBlueL, 8.dp); Spacer(Modifier.height(4.dp)); Row { T("57%", 12, Bold, C.pyBlueL); Spacer(Modifier.weight(1f)); T("تثبيت دقيق وحقيقي — بدون استعجال", 11, color = C.faint) } }
        }
        if (state == 2) {
            Card(pad = 10.dp, border = C.red.copy(alpha = .45f), bg = Color(0xFF1A0E10)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Ic.Warn, 20.dp, C.red); T("الأخطاء (1)", 15, Bold, C.red) }
                Spacer(Modifier.height(6.dp))
                Ltr { T("ModuleNotFoundError: No module named 'aiohttp_socks'", 12, Bold, Color(0xFFFF9B94), mono = true) }
                Spacer(Modifier.height(4.dp))
                T("الحل المقترح: أضف المكتبة إلى requirements.txt ثم أعد التشغيل.", 12, color = C.dim)
                Spacer(Modifier.height(8.dp))
                PrimaryBtn("إصلاح تلقائي", Ic.Bolt, Modifier.fillMaxWidth(), colors = listOf(C.red, Color(0xFFFF7B72)), h = 38.dp)
            }
        }
        val lines = when (state) {
            1 -> listOf(
                Line("$ python main.py", Kind.Cmd), Line("✓ token verified: @STT5AR_bot", Kind.Ok, "08:00:02"),
                Line("INFO aiogram.dispatcher: Start polling", Kind.Info, "08:00:03"), Line("INFO voicebot: started @STT5AR_bot", Kind.Info, "08:00:03"),
                Line("✅ bot is running successfully", Kind.Ok, "08:00:03"), Line("INFO update 368110925 handled (821 ms)", Kind.Dim, "08:04:11"),
                Line("INFO update 368110926 handled (155 ms)", Kind.Dim, "08:04:19"), Line("RELOAD main.py updated live (no stop)", Kind.Warn, "08:11:47"),
                Line("INFO update 368110931 handled (302 ms)", Kind.Dim, "08:12:05"))
            0 -> listOf(
                Line("$ pip install -r requirements.txt", Kind.Cmd), Line("Collecting aiogram==3.13.1", Kind.Info), Line("  Downloading aiogram-3.13.1 (592 kB)", Kind.Dim),
                Line("Collecting python-dotenv", Kind.Info), Line("  Using cached python_dotenv-1.0.1", Kind.Dim),
                Line("Collecting aiohttp<3.11,>=3.9", Kind.Info), Line("  Downloading aiohttp-3.10.5 (1.2 MB)", Kind.Dim),
                Line("Installing collected packages: aiohttp, aiogram", Kind.Warn), Line("█████████░░░░░░░ 57%  4/7", Kind.Cmd))
            else -> listOf(
                Line("$ pip install -r requirements.txt", Kind.Cmd), Line("Collecting aiogram>=3.13", Kind.Info), Line("Collecting python-dotenv", Kind.Info),
                Line("ERROR: Could not find a matching version", Kind.Err), Line("  requirement aiohttp_socks (versions: none)", Kind.Err),
                Line("ERROR: No matching distribution: aiohttp_socks", Kind.Err), Line("✗ install failed — start aborted", Kind.Err, "08:02:41"),
                Line("hint: the package name is aiohttp-socks", Kind.Warn))
        }
        Console(lines, Modifier.fillMaxWidth())
    }
}

@Composable
fun FileRow(ic: Ic, name: String, meta: List<String>, tag: String? = null, tagCol: Color = C.pyBlueL, icCol: Color = C.pyBlueL) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.card).border(1.dp, C.border, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(icCol.copy(alpha = .12f)), contentAlignment = Alignment.Center) { Icon(ic, 21.dp, icCol) }
        Column(Modifier.weight(1f)) { Ltr { T(name, 15, Bold) }; MetaRow(meta) }
        if (tag != null) Chip(tag, tagCol, false)
        Icon(Ic.Edit, 17.dp, C.faint)
    }
}

@Composable
fun FilesScreen(overlay: Boolean = false) {
    Box(Modifier.fillMaxSize()) {
        Phone(nav = 0) {
            TopBar("الملفات", "bots / voice-bot") { IconBtn(Ic.Search) }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryBtn("رفع ملفات", Ic.Upload, Modifier.weight(1f), h = 44.dp)
                    GhostBtn("رفع ZIP", Ic.Zip, C.pyYellow, Modifier.weight(1f), h = 44.dp)
                    GhostBtn("جديد", Ic.Plus, C.text, h = 44.dp)
                }
                FileRow(Ic.Code, "main.py", listOf("الملف الرئيسي", "14.2 KB", "عُدّل قبل 3 د"), "الرئيسي", C.pyYellow, C.pyYellow)
                FileRow(Ic.File, "requirements.txt", listOf("4 مكتبات", "62 B", "عُدّل أمس"), "pip", C.green, C.green)
                FileRow(Ic.Lock, ".env", listOf("متغيرات سرية", "القيم مخفية"), "محمي", C.red, C.red)
                FileRow(Ic.Folder, "voices/", listOf("30 ملفاً", "988 KB"), null, C.pyBlueL, C.pyBlueL)
                FileRow(Ic.Folder, "tools/", listOf("1 ملف", "3 KB"), null, C.pyBlueL, C.pyBlueL)
                FileRow(Ic.File, "users.db", listOf("قاعدة بيانات", "48 KB", "تُحفظ تلقائياً"), "بيانات", C.orange, C.orange)
                Card(pad = 12.dp) {
                    Row { T("مساحة التخزين", 13, Bold); Spacer(Modifier.weight(1f)); Ltr { T("1.4 GB / 20 GB", 12, color = C.dim, mono = true) } }
                    Spacer(Modifier.height(8.dp)); Bar(.07f, C.pyBlueL)
                }
            }
        }
        if (overlay) UploadSheet()
    }
}

@Composable
fun UploadSheet() {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .62f)), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(C.surface).border(1.dp, C.border, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(44.dp).height(4.dp).clip(RoundedCornerShape(50)).background(C.border))
            Row(verticalAlignment = Alignment.CenterVertically) { T("رفع الملفات", 19, Bold); Spacer(Modifier.weight(1f)); IconBtn(Ic.Close) }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.card).border(1.dp, C.pyBlue.copy(alpha = .5f), RoundedCornerShape(16.dp)).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(13.dp)).background(C.pyBlue.copy(alpha = .18f)), contentAlignment = Alignment.Center) { Icon(Ic.Upload, 25.dp, C.pyBlueL) }
                Column(Modifier.weight(1f)) { T("ملفات فردية", 16, Bold); T("اختر ملفاً أو عدة ملفات (main.py وغيرها)", 12, color = C.dim) }
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.card).border(1.dp, C.pyYellow.copy(alpha = .5f), RoundedCornerShape(16.dp)).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(13.dp)).background(C.pyYellow.copy(alpha = .16f)), contentAlignment = Alignment.Center) { Icon(Ic.Zip, 25.dp, C.pyYellow) }
                Column(Modifier.weight(1f)) { T("ملف مضغوط ZIP", 16, Bold); T("يُفكّ تلقائياً ويُسحب كل محتواه إلى مجلد البوت", 12, color = C.dim) }
            }
            Card(pad = 12.dp, bg = C.card2) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Ic.Zip, 18.dp, C.pyYellow); Ltr { T("reactions-bot.zip", 14, Bold) }; Spacer(Modifier.weight(1f)); Ltr { T("68%", 13, Bold, C.pyBlueL, mono = true) } }
                Spacer(Modifier.height(8.dp)); Bar(.68f, C.pyBlueL, 8.dp); Spacer(Modifier.height(6.dp))
                T("جارٍ فك الضغط… 24 من 35 ملفاً · تُنقل إلى المجلد الرئيسي", 12, color = C.dim)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
