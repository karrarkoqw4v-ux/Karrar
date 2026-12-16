package bothost

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun Field(label: String, value: String, ic: Ic, trailing: Ic? = null) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        T(label, 13, Bold, C.dim)
        Row(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(14.dp)).background(C.card).border(1.dp, C.border, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(ic, 20.dp, C.faint)
            Ltr { T(value, 16, color = C.text, modifier = Modifier.weight(1f)) }
            if (trailing != null) Icon(trailing, 20.dp, C.faint)
        }
    }
}

@Composable
fun LoginScreen() = Phone {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(64.dp))
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.size(150.dp).background(Brush.radialGradient(listOf(C.pyBlue.copy(alpha = .35f), Color.Transparent)), CircleShape))
            PyLogo(78.dp)
        }
        Spacer(Modifier.height(14.dp))
        Ltr { T("PyHost", 36, Bold) }
        T("استضافة بوتات تيليجرام · بايثون", 14, color = C.dim)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("يعمل 24 ساعة", C.green); Chip("Python 3.12", C.pyYellow, false) }
        Spacer(Modifier.height(36.dp))
        Field("اسم المستخدم", "nnyl", Ic.User)
        Spacer(Modifier.height(16.dp))
        Field("كلمة السر", "• • • • • • • •", Ic.Lock, Ic.Eye)
        Spacer(Modifier.height(22.dp))
        PrimaryBtn("تسجيل الدخول", Ic.Lock, Modifier.fillMaxWidth(), h = 54.dp)
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Ic.Shield, 18.dp, C.green); T("كل ملفاتك وبياناتك محفوظة في حسابك", 13, color = C.dim)
        }
        Spacer(Modifier.weight(1f))
        Ltr { T("v1.0.0", 12, color = C.faint, mono = true) }
        Spacer(Modifier.height(22.dp))
    }
}

data class BotRow(val name: String, val user: String, val status: Int, val up: String, val ram: String)

@Composable
fun UptimeStrip() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until 30) {
            val col = if (i == 12 || i == 27) C.orange else C.green
            Box(Modifier.weight(1f).height(20.dp).clip(RoundedCornerShape(3.dp)).background(col.copy(alpha = if (i == 12 || i == 27) .9f else .75f)))
        }
    }
}

@Composable
fun Stat(value: String, label: String, color: Color = C.text, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) { T(value, 20, Bold, color); T(label, 11, color = C.dim, align = TextAlign.Center) }
}

@Composable
fun PanelScreen() = Phone(nav = 1) {
    TopBar("لوحة التحكم", "مرحباً nnyl") { IconBtn(Ic.Refresh); Box(Modifier.size(38.dp).clip(CircleShape).background(Brush.linearGradient(listOf(C.pyBlue, C.pyYellow))), contentAlignment = Alignment.Center) { Ltr { T("N", 16, Bold, Color.White) } } }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // بطاقة وقت التشغيل — الإطفاء
        Card(border = C.green.copy(alpha = .35f), bg = Color(0xFF0E1A14)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dot(C.green, 10.dp); T("السيرفر يعمل بدون توقف", 15, Bold, C.green); Spacer(Modifier.weight(1f)); Chip("99.98%", C.green, false)
            }
            Spacer(Modifier.height(2.dp))
            Ltr { T("42d 07h 18m", 30, Bold, modifier = Modifier.align(Alignment.CenterHorizontally), mono = true) }
            T("مدة التشغيل المتواصل منذ آخر إقلاع", 12, color = C.dim, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(8.dp))
            UptimeStrip()
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth()) { T("قبل 30 يوماً", 10, color = C.faint); Spacer(Modifier.weight(1f)); T("اليوم", 10, color = C.faint) }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth()) {
                Stat("0", "مرات الإطفاء", C.green, Modifier.weight(1f)); Stat("2", "إعادة تشغيل تلقائي", C.orange, Modifier.weight(1f)); Stat("4 ث", "أطول انقطاع", C.text, Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = .3f)).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Icon(Ic.Info, 17.dp, C.orange)
                T("آخر إعادة تشغيل تلقائي: قبل 3 أيام — السبب: انقطاع شبكة مؤقت، عاد البوت خلال 4 ثوانٍ.", 12, color = C.dim, modifier = Modifier.weight(1f), lineHeight = 18)
            }
        }
        // الموارد
        Card {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                listOf(Triple("المعالج", .12f, C.pyBlueL), Triple("الذاكرة", .41f, C.pyYellow), Triple("التخزين", .23f, C.green)).forEach { (n, p, col) ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row { T(n, 12, color = C.dim); Spacer(Modifier.weight(1f)); Ltr { T("${(p * 100).toInt()}%", 12, Bold, col, mono = true) } }
                        Bar(p, col)
                    }
                }
            }
        }
        // البوتات
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            T("بوتاتي", 17, Bold); Spacer(Modifier.width(8.dp)); Chip("4", C.pyBlueL, false); Spacer(Modifier.weight(1f)); GhostBtn("بوت جديد", Ic.Plus, C.pyBlueL, h = 36.dp)
        }
        val bots = listOf(
            BotRow("reactions-bot", "@Thefalln1bot", 0, "42 يوم", "58 MB"),
            BotRow("voice-bot", "@STT5AR_bot", 0, "12 يوم", "71 MB"),
            BotRow("matrix-bot", "@z2n5bot", 2, "—", "—"),
            BotRow("test-bot", "@my_test_bot", 1, "—", "—"),
        )
        bots.forEach { BotCard(it) }
    }
}

@Composable
fun BotCard(b: BotRow) {
    val (col, label) = when (b.status) { 0 -> C.green to "يعمل"; 2 -> C.red to "خطأ"; else -> C.dim to "متوقف" }
    Card(pad = 10.dp, border = if (b.status == 2) C.red.copy(alpha = .4f) else C.border) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(col.copy(alpha = .12f)), contentAlignment = Alignment.Center) { Icon(Ic.Terminal, 20.dp, col) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Ltr { T(b.name, 14, Bold) }
                val meta = when (b.status) { 0 -> listOf(b.user, b.up, b.ram); 2 -> listOf(b.user, "فشل تثبيت المكتبات"); else -> listOf(b.user) }
                MetaRow(meta, if (b.status == 2) C.red else C.dim, 10)
            }
            Chip(label, col)
        }
    }
}
