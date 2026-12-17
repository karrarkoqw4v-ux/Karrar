package com.pyhost.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import bothost.AppModel
import bothost.UpdateUi
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** تحديث التطبيق نفسه بدون أي رابط يدخله المستخدم: يقرأ version.json المنشور تلقائياً من مستودع البناء. */
class GithubUpdater(private val ctx: Context) : AppModel.AppUpdater {
    private val base = "https://raw.githubusercontent.com/karrarkoqw4v-ux/Karrar/ccr-a3115199-ehhgzi/bothost-app/dist/"
    private var apkUrl = base + "PyHost.apk"

    private fun cur(): Long = ctx.packageManager.getPackageInfo(ctx.packageName, 0).let { if (android.os.Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong() }
    private fun get(url: String): ByteArray {
        val c = URL(url + "?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 60000
        try { if (c.responseCode != 200) throw Exception("تعذّر الوصول لملف التحديث (${c.responseCode})"); return c.inputStream.readBytes() } finally { c.disconnect() }
    }

    override fun check(): UpdateUi {
        val j = JSONObject(String(get(base + "version.json")))
        apkUrl = base + "PyHost.apk"
        val code = j.getLong("versionCode")
        return UpdateUi(ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "", j.optString("versionName"), code > cur(), true, "")
    }

    override fun install(u: UpdateUi, progress: (String) -> Unit) {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            progress("اسمح بتثبيت التطبيقات من PyHost ثم اضغط تحديث مرة ثانية")
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return
        }
        progress("جارٍ تنزيل التحديث…")
        val f = File(ctx.cacheDir, "apk").also { it.mkdirs() }.let { File(it, "PyHost.apk") }
        val c = URL(apkUrl).openConnection() as HttpURLConnection; c.connectTimeout = 10000; c.readTimeout = 60000
        try { c.inputStream.use { i -> f.outputStream().use { o -> i.copyTo(o) } } } finally { c.disconnect() }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        progress("اكتمل التنزيل — أكمل التثبيت")
    }
}
