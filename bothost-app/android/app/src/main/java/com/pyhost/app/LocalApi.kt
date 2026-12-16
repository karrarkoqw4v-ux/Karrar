package com.pyhost.app

import android.content.Context
import bothost.Api
import bothost.ApiError
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONObject

/** نفس واجهة Api لكن تُنفَّذ داخل الهاتف عبر بايثون المدمج (بدون شبكة وبدون سيرفر). */
class LocalApi : Api("http://local") {
    override fun call(method: String, path: String, body: ByteArray?, ctype: String, timeout: Int): String {
        val r = module().callAttr("handle", method, path, body ?: ByteArray(0)).asList()
        val code = r[0].toInt(); val text = r[1].toString()
        if (code >= 400) throw ApiError(code, try { JSONObject(text).optString("detail", text) } catch (e: Exception) { text.take(120) })
        return text
    }

    companion object {
        @Volatile private var started = false
        fun module() = Python.getInstance().getModule("pyhost_local")
        @Synchronized fun ensure(ctx: Context) {
            if (started) return
            if (!Python.isStarted()) Python.start(AndroidPlatform(ctx.applicationContext))
            module().callAttr("init", ctx.applicationContext.filesDir.absolutePath + "/pyhost")
            started = true
            Thread { try { module().callAttr("autostart") } catch (_: Exception) {} }.start()
        }
    }
}
