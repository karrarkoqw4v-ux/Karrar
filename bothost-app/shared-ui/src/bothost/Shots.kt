package bothost

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

@OptIn(ExperimentalComposeUiApi::class)
fun shot(dir: File, name: String, content: @Composable () -> Unit) {
    val scene = ImageComposeScene(width = 1080, height = 2340, density = Density(2.625f)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { content() }
    }
    scene.render(0L); val img = scene.render(16_000_000L)
    File(dir, "$name.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
    scene.close(); println("shot $name")
}

private fun step(k: String, l: String, s: String, d: String) = StepUi(k, l, s, d)
private fun steps(vararg st: String) = listOf(
    step("files", "فحص الملفات", st[0], "main.py · requirements.txt"), step("token", "التحقق من التوكن", st[1], "@demo_bot"),
    step("libs", "تثبيت المكتبات", st[2], "5 من 8 مكتبات"), step("start", "تشغيل البوت", st[3], "python main.py"), step("connect", "الاتصال بتيليجرام", st[4], "يعمل"))
private fun bot(id: String, n: String, st: String, s: List<StepUi>, err: String = "", hint: String = "") =
    BotUi(id, n, st, s, 4182, 98_000, 64_000_000, 0, err, hint, hint.isNotEmpty(), 5, 8, if (st == "stopped") null else "demo_bot")

val sampleOv = OverviewUi(
    ServerUi(1_000_000, 0, 2, 0, 99.98, List(30) { if (it == 12) 1 else 0 }, EventUi(System.currentTimeMillis() / 1000 - 7200, "bot_restart", "بوت المبيعات", null),
        23.0, 41.0, 18.0, 1, 2, 1, 10, "1.0.0"),
    listOf(bot("a", "sales-bot", "running", steps("done", "done", "done", "done", "done")), bot("b", "support-bot", "error", steps("done", "done", "fail", "wait", "wait"), "ModuleNotFoundError: tabulate", "pip install tabulate"),
        bot("c", "news-bot", "stopped", steps("wait", "wait", "wait", "wait", "wait"))))

val sampleLog = listOf(
    LogLineUi("14:02:11", "cmd", "$ python main.py"), LogLineUi("14:02:12", "ok", "✓ تم الاتصال بتيليجرام @demo_bot"), LogLineUi("14:02:13", "info", "Bot started, polling…"),
    LogLineUi("14:05:40", "warn", "slow response 1.8s"), LogLineUi("14:07:02", "err", "ModuleNotFoundError: No module named 'tabulate'"))

val sampleCode = "import os\nfrom telegram.ext import Application\n\n# بوت تجريبي\nTOKEN = os.getenv(\"TOKEN\")\n\nasync def start(update, ctx):\n    await update.message.reply_text(\"أهلاً 👋\")\n\napp = Application.builder().token(TOKEN).build()\napp.run_polling()\n"

fun main(args: Array<String>) {
    UiFont = FontFamily(Font("fonts/PyHost-r.ttf", FontWeight.Normal), Font("fonts/PyHost-b.ttf", FontWeight.Bold), Font("fonts/PyHost-b.ttf", FontWeight.SemiBold))
    MonoFont = FontFamily(Font("fonts/RobotoMono-r.ttf", FontWeight.Normal), Font("fonts/RobotoMono-b.ttf", FontWeight.Bold))
    val dir = File(args[0]).also { it.mkdirs() }
    val b = sampleOv.bots
    shot(dir, "01_login") { LoginScreen("https://host.example.com", "nnyl", "password", false, null) }
    shot(dir, "02_control_panel") { PanelScreen(sampleOv) }
    shot(dir, "03_install_libraries") { ConsoleScreen(b[0].copy(state = "installing", steps = steps("done", "done", "run", "wait", "wait")), sampleLog.take(3)) }
    shot(dir, "04_bot_running") { ConsoleScreen(b[0], sampleLog.take(4)) }
    shot(dir, "05_errors") { ConsoleScreen(b[1], sampleLog) }
    val files = listOf(FileUi("main.py", false, 2400, 0, 0, false, true), FileUi("requirements.txt", false, 64, 0, 0, false, false), FileUi(".env", false, 80, 0, 0, true, false), FileUi("handlers", true, 0, 0, 4, false, false))
    shot(dir, "06_files") { FilesScreen("sales-bot", "", files) }
    shot(dir, "07_upload_zip") { Box2 { FilesScreen("sales-bot", "", files); UploadSheet(0.62f, "جارٍ رفع bot.zip وفكّه…") } }
    shot(dir, "08_code_editor") { EditorScreen("main.py", "الملفات", sampleCode, true, toast = "تم الحفظ والتحديث المباشر بدون إيقاف البوت") }
    shot(dir, "09_settings_updates") { SettingsScreen("nnyl", "https://host.example.com", "1.0.0", UpdateUi("1.0.0", "1.1.0", true, true, "تحسين سرعة الإقلاع"), false) }
    shot(dir, "10_language") { Box2 { SettingsScreen("nnyl", "https://host.example.com", "1.0.0", null, false); LangSheet() } }
}

@Composable
fun Box2(content: @Composable () -> Unit) = androidx.compose.foundation.layout.Box { content() }
