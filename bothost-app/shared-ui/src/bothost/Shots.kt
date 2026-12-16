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

fun main(args: Array<String>) {
    UiFont = FontFamily(Font("fonts/Cairo-r.ttf", FontWeight.Normal), Font("fonts/Cairo-b.ttf", FontWeight.Bold), Font("fonts/Cairo-b.ttf", FontWeight.SemiBold))
    MonoFont = FontFamily(Font("fonts/RobotoMono-r.ttf", FontWeight.Normal), Font("fonts/RobotoMono-b.ttf", FontWeight.Bold))
    val dir = File(args[0]).also { it.mkdirs() }
    shot(dir, "01_login") { LoginScreen() }
    shot(dir, "02_control_panel") { PanelScreen() }
    shot(dir, "03_install_libraries") { ConsoleScreen(0) }
    shot(dir, "04_bot_running") { ConsoleScreen(1) }
    shot(dir, "05_errors") { ConsoleScreen(2) }
    shot(dir, "06_files") { FilesScreen() }
    shot(dir, "07_upload_zip") { FilesScreen(overlay = true) }
    shot(dir, "08_code_editor") { EditorScreen() }
    shot(dir, "09_settings_updates") { SettingsScreen() }
    shot(dir, "10_language") { SettingsScreen(sheet = true) }
}
