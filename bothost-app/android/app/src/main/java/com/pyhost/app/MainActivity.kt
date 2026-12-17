package com.pyhost.app

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import bothost.*
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private var onPicked: ((String, ByteArray) -> Unit)? = null
    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val cb = onPicked ?: return@registerForActivityResult
        if (uri == null) return@registerForActivityResult
        thread {
            val name = contentResolver.query(uri, null, null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null } ?: "file"
            val data = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            cb(name, data)
        }
    }

    private lateinit var model: AppModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        val sp = getSharedPreferences("pyhost", MODE_PRIVATE)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e -> try { sp.edit().putString("last_crash", android.util.Log.getStackTraceString(e).take(1500)).commit() } catch (_: Throwable) {}; prev?.uncaughtException(t, e) }
        val am = assets
        UiFont = FontFamily(Font("fonts/PyHost-r.ttf", am, FontWeight.Normal), Font("fonts/PyHost-b.ttf", am, FontWeight.Bold), Font("fonts/PyHost-b.ttf", am, FontWeight.SemiBold))
        MonoFont = FontFamily(Font("fonts/RobotoMono-r.ttf", am, FontWeight.Normal), Font("fonts/RobotoMono-b.ttf", am, FontWeight.Bold))
        model = AppModel(object : AppModel.KeyValue {
            override fun get(k: String) = sp.getString(k, "") ?: ""
            override fun put(k: String, v: String) { sp.edit().putString(k, v).apply() }
        }, object : AppModel.Picker {
            override fun pick(zip: Boolean, onResult: (String, ByteArray) -> Unit) { onPicked = onResult; pick.launch(if (zip) "application/zip" else "*/*") }
        }, { LocalApi.ensure(this); LocalApi() }, { runOnUiThread { onLocalReady() } }, GithubUpdater(this))
        sp.getString("last_crash", null)?.let { sp.edit().remove("last_crash").apply(); model.toast = "آخر إغلاق مفاجئ: " + it.lineSequence().take(3).joinToString(" | ").take(220) }
        model.tryAutoLogin(); model.startPolling()
        setContent { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            androidx.activity.compose.BackHandler(enabled = model.canBack()) { model.back() }
            PyHostApp(model)
        } }
    }

    private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** بعد الدخول: تشغيل الخدمة الدائمة + طلب الإشعارات + استثناء توفير البطارية */
    private fun onLocalReady() {
        if (!model.local) return
        startForegroundService(android.content.Intent(this, BotService::class.java))
        if (android.os.Build.VERSION.SDK_INT >= 33) askNotif.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        val pm = getSystemService(android.os.PowerManager::class.java)
        if (!pm.isIgnoringBatteryOptimizations(packageName)) try {
            startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (_: Exception) {}
    }

    override fun onDestroy() { super.onDestroy(); model.stop() }
}
