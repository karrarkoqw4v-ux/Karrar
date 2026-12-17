package bothost

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class ApiError(val code: Int, msg: String) : Exception(msg)

/** عميل REST للسيرفر (HttpURLConnection فقط — يعمل على أندرويد وJVM) */
open class Api(base: String, var token: String = "") {
    val base = base.trim().trimEnd('/').let { if (it.startsWith("http")) it else "http://$it" }
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    open fun call(method: String, path: String, body: ByteArray? = null, ctype: String = "application/json", timeout: Int = 20000): String {
        val c = URL(base + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method; c.connectTimeout = 10000; c.readTimeout = timeout
            if (token.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", ctype); c.setFixedLengthStreamingMode(body.size); c.outputStream.use { it.write(body) } }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            if (code >= 400) {
                val msg = try { JSONObject(text).optString("detail", text) } catch (e: Exception) { text.take(120) }
                throw ApiError(code, if (code == 401 && token.isEmpty().not() && path != "/api/login") "انتهت الجلسة — سجّل الدخول من جديد" else msg)
            }
            return text
        } finally { c.disconnect() }
    }
    private fun json(method: String, path: String, o: JSONObject? = null) = JSONObject(call(method, path, o?.toString()?.toByteArray()).ifBlank { "{}" })

    fun login(user: String, pass: String): String {
        val r = json("POST", "/api/login", JSONObject().put("username", user).put("password", pass))
        token = r.getString("token"); return token
    }

    private fun parseSteps(a: JSONArray?) = (0 until (a?.length() ?: 0)).map { val o = a!!.getJSONObject(it); StepUi(o.getString("key"), o.getString("label"), o.getString("state"), o.optString("detail")) }
    private fun parseBot(o: JSONObject): BotUi {
        val lib = o.optJSONArray("lib")
        return BotUi(o.getString("id").ifEmpty { "" }, o.optString("name"), o.optString("state", "stopped"), parseSteps(o.optJSONArray("steps")),
            if (o.isNull("pid")) null else o.getInt("pid"), o.optLong("uptime"), o.optLong("mem"), o.optInt("restarts"), o.optString("error"), o.optString("hint"),
            !o.isNull("fix") && o.opt("fix") != null && o.opt("fix").toString().isNotEmpty() && o.opt("fix") != false, lib?.optInt(0) ?: 0, lib?.optInt(1) ?: 0,
            if (o.isNull("username")) null else o.optString("username"))
    }
    private fun parseBotSnap(id: String, name: String, o: JSONObject) = parseBot(JSONObject(o.toString()).put("id", id).put("name", name))

    fun overview(): OverviewUi {
        val o = JSONObject(call("GET", "/api/overview")); val s = o.getJSONObject("server")
        val strip = s.getJSONArray("strip"); val le = s.optJSONObject("last_event")
        val server = ServerUi(s.getLong("uptime"), s.getInt("outages"), s.getInt("auto_restarts"), s.getInt("longest_outage"), s.getDouble("availability"),
            (0 until strip.length()).map { strip.getInt(it) },
            le?.let { EventUi(it.getLong("ts"), it.getString("kind"), it.optString("detail"), if (it.isNull("seconds")) null else it.getDouble("seconds")) },
            s.getDouble("cpu"), s.getDouble("ram"), s.getDouble("disk"), s.getLong("ram_used"), s.getLong("ram_total"), s.getLong("disk_used"), s.getLong("disk_total"), s.getString("version"))
        val bots = o.getJSONArray("bots")
        return OverviewUi(server, (0 until bots.length()).map { parseBot(bots.getJSONObject(it)) })
    }

    fun createBot(name: String) = parseBot(json("POST", "/api/bots", JSONObject().put("name", name)))
    fun deleteBot(id: String) { call("DELETE", "/api/bots/$id") }
    fun action(id: String, a: String) { call("POST", "/api/bots/$id/$a", ByteArray(0)) }

    /** سجلات البوت + لقطة الحالة؛ يرجع (الأسطر، الإزاحة التالية، حالة البوت) */
    fun logs(id: String, name: String, since: Long): Triple<List<LogLineUi>, Long, BotUi> {
        val o = JSONObject(call("GET", "/api/bots/$id/logs?since=$since"))
        val a = o.getJSONArray("lines")
        return Triple((0 until a.length()).map { val l = a.getJSONObject(it); LogLineUi(l.getString("t"), l.getString("k"), l.getString("x")) }, o.getLong("next"), parseBotSnap(id, name, o))
    }

    fun files(id: String, path: String): List<FileUi> {
        val a = JSONObject(call("GET", "/api/bots/$id/files?path=${enc(path)}")).getJSONArray("items")
        return (0 until a.length()).map { val f = a.getJSONObject(it); FileUi(f.getString("name"), f.getBoolean("dir"), f.getLong("size"), f.getLong("mtime"), f.getInt("children"), f.getBoolean("secret"), f.getBoolean("main")) }
    }
    fun readFile(id: String, path: String) = JSONObject(call("GET", "/api/bots/$id/file?path=${enc(path)}")).getString("content")
    fun writeFile(id: String, path: String, content: String, hot: Boolean) { json("PUT", "/api/bots/$id/file", JSONObject().put("path", path).put("content", content).put("hot", hot)) }
    fun deleteFile(id: String, path: String) { call("DELETE", "/api/bots/$id/file?path=${enc(path)}") }
    fun mkdir(id: String, path: String) { json("POST", "/api/bots/$id/mkdir", JSONObject().put("path", path)) }
    fun upload(id: String, dir: String, name: String, data: ByteArray, extract: Boolean) { call("PUT", "/api/bots/$id/upload?name=${enc(name)}&path=${enc(dir)}&extract=${if (extract) 1 else 0}", data, "application/octet-stream", 120000) }

    fun updateCheck(): UpdateUi { val o = JSONObject(call("GET", "/api/update/check")); return UpdateUi(o.optString("current"), o.optString("latest").ifEmpty { null }, o.optBoolean("available"), o.optBoolean("configured"), o.optString("notes")) }
    fun updateApply() { json("POST", "/api/update/apply") }
    fun getProxy(): String = JSONObject(call("GET", "/api/proxy")).optString("proxy")
    fun setProxy(v: String) { json("PUT", "/api/proxy", JSONObject().put("proxy", v)) }
}
