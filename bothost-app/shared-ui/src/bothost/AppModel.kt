package bothost

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import kotlin.concurrent.thread

/** حالة التطبيق: تُحدَّث من خيوط خلفية وتُقرأ من الواجهة. نفس الكود على أندرويد والـJVM. */
class AppModel(val store: KeyValue, val picker: Picker, val localFactory: (() -> Api)? = null, val onReady: () -> Unit = {}, val appUpdater: AppUpdater? = null) {
    interface AppUpdater { fun check(): UpdateUi; fun install(u: UpdateUi, progress: (String) -> Unit) }
    interface KeyValue { fun get(k: String): String; fun put(k: String, v: String) }
    interface Picker { fun pick(zip: Boolean, onResult: (name: String, data: ByteArray) -> Unit) }

    var screen by mutableStateOf("login")          // login | panel | console | files | editor | settings
    var tab by mutableStateOf(1)
    var server by mutableStateOf(store.get("server"))
    var local by mutableStateOf(localFactory != null && store.get("mode") != "remote")
    var srvUrl by mutableStateOf(store.get("server")); var srvUser by mutableStateOf(store.get("user")); var srvPass by mutableStateOf("")
    var srvBusy by mutableStateOf(false); var srvError by mutableStateOf<String?>(null)
    var user by mutableStateOf(store.get("user"))
    var pass by mutableStateOf("")
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var ov by mutableStateOf<OverviewUi?>(null)
    var cur by mutableStateOf<BotUi?>(null)
    var lines by mutableStateOf<List<LogLineUi>>(emptyList())
    var path by mutableStateOf("")
    var items by mutableStateOf<List<FileUi>>(emptyList())
    var editFile by mutableStateOf("")
    var text by mutableStateOf("")
    var dirty by mutableStateOf(false)
    var toast by mutableStateOf<String?>(null)
    var sheet by mutableStateOf<String?>(null)     // upload | newbot | lang
    var newName by mutableStateOf("")
    var progress by mutableStateOf<Float?>(null)
    var progressText by mutableStateOf("")
    var upd by mutableStateOf<UpdateUi?>(null)
    var checking by mutableStateOf(false)
    var proxy by mutableStateOf("")
    var proxyEdit by mutableStateOf("")

    private var api: Api? = null
    @Volatile private var alive = true
    private var since = 0L

    private fun bg(f: () -> Unit) = thread(isDaemon = true) { try { f() } catch (e: Throwable) { toast = if (e is OutOfMemoryError) "الملف كبير جداً" else (e.message ?: "خطأ غير متوقع") } }
    var delTarget by mutableStateOf<FileUi?>(null)

    /** زر الرجوع في أندرويد */
    fun canBack() = sheet != null || screen in listOf("console", "editor") || (screen == "files" && path.isNotEmpty())
    fun back() {
        when {
            sheet != null -> sheet = null
            screen == "editor" -> closeEditor()
            screen == "console" -> { screen = "panel"; tab = 1 }
            screen == "files" && path.isNotEmpty() -> up()
        }
    }

    private fun hash(p: String, salt: ByteArray): String {
        val k = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(javax.crypto.spec.PBEKeySpec(p.toCharArray(), salt, 60000, 256))
        return k.encoded.joinToString("") { "%02x".format(it) }
    }

    fun tryAutoLogin() {
        if (local && localFactory != null) { if (store.get("session") == "1") enterLocal(); return }
        val t = store.get("token"); if (t.isEmpty() || server.isEmpty()) return
        api = Api(server, t); busy = true
        bg { try { ov = api!!.overview(); screen = "panel"; onReady() } catch (e: Exception) { api = null } finally { busy = false } }
    }

    private fun enterLocal() { api = localFactory!!(); local = true; store.put("mode", "local"); ov = api!!.overview(); screen = "panel"; tab = 1; try { proxy = api!!.getProxy() } catch (_: Exception) {}; onReady() }

    fun login() {
        busy = true; error = null
        bg {
            try {
                if (local && localFactory != null) {
                    val u = user.trim(); val sh = store.get("acc_hash")
                    if (u.isEmpty() || pass.length < 4) { error = "أدخل اسم المستخدم وكلمة سر (4 أحرف على الأقل)"; return@bg }
                    if (sh.isEmpty()) {
                        val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
                        store.put("acc_salt", salt.joinToString("") { "%02x".format(it) }); store.put("acc_hash", hash(pass, salt)); store.put("acc_user", u)
                    } else {
                        val salt = store.get("acc_salt").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                        if (u != store.get("acc_user") || hash(pass, salt) != sh) { error = "اسم المستخدم أو كلمة السر غير صحيحة"; return@bg }
                    }
                    store.put("session", "1"); store.put("user", u); pass = ""; enterLocal()
                }
            } catch (e: Exception) { error = "تعذّر الدخول: ${e.message}" } finally { busy = false }
        }
    }

    fun connectRemote() {
        srvBusy = true; srvError = null
        bg {
            try {
                val a = Api(srvUrl, ""); val t = a.login(srvUser.trim(), srvPass); api = a
                store.put("server", a.base); store.put("user", srvUser.trim()); store.put("token", t); store.put("mode", "remote"); server = a.base; srvUrl = a.base; srvPass = ""
                local = false; ov = a.overview(); cur = null; sheet = null; screen = "panel"; tab = 1
            } catch (e: ApiError) { srvError = e.message } catch (e: Exception) { srvError = "تعذّر الاتصال بالسيرفر — تحقق من الرابط" }
            finally { srvBusy = false }
        }
    }
    fun useLocal() { if (localFactory == null) return; bg { enterLocal(); cur = null; sheet = null; screen = "panel" } }

    fun logout() { store.put("token", ""); store.put("session", ""); if (!local) api = null; ov = null; cur = null; screen = "login" }

    fun startPolling() = thread(isDaemon = true) {
        while (alive) {
            try {
                val a = api
                if (a != null && screen != "login") {
                    ov = a.overview()
                    val b = cur
                    if (b != null && screen == "console") {
                        val (ls, nx, snap) = a.logs(b.id, b.name, since)
                        if (nx < since) lines = emptyList()
                        since = nx; if (ls.isNotEmpty()) lines = (lines + ls).takeLast(300); cur = snap
                    }
                }
            } catch (e: ApiError) { if (e.code == 401) { logout() } } catch (_: Exception) {}
            Thread.sleep(1200)
        }
    }
    fun stop() { alive = false }

    fun nav(t: Int) { tab = t; screen = when (t) { 0 -> "files"; 1 -> "panel"; else -> "settings" }; if (t == 0) loadFiles() }
    fun openBot(id: String) { cur = ov?.bots?.firstOrNull { it.id == id }; lines = emptyList(); since = 0; screen = "console" }
    fun action(a: String) {
        val b = cur ?: return
        cur = b.copy(state = if (a == "stop") "stopped" else "installing", error = "")   // رد فعل فوري
        bg { api!!.action(b.id, a) }
    }

    fun loadFiles() { val b = cur ?: ov?.bots?.firstOrNull() ?: run { toast = "أنشئ بوتاً أولاً من لوحة التحكم (+)"; return }; if (cur == null) cur = b; bg { items = api!!.files(b.id, path) } }
    fun newFile(n: String) { val b = cur ?: return; val name = n.trim(); if (name.isEmpty()) return; bg { api!!.writeFile(b.id, (if (path.isEmpty()) "" else "$path/") + name, "", false); loadFiles(); toast = "تم إنشاء $name" } }
    fun deleteFile() { val b = cur ?: return; val f = delTarget ?: return; delTarget = null; bg { api!!.deleteFile(b.id, (if (path.isEmpty()) "" else "$path/") + f.name); loadFiles() } }
    fun openFile(f: FileUi) {
        val b = cur ?: return
        if (f.dir) { path = (if (path.isEmpty()) "" else "$path/") + f.name; loadFiles(); return }
        val p = (if (path.isEmpty()) "" else "$path/") + f.name
        bg { text = api!!.readFile(b.id, p); editFile = p; dirty = false; toast = null; screen = "editor" }
    }
    fun up() { path = path.substringBeforeLast('/', ""); loadFiles() }
    fun edit(t: String) { text = t; dirty = true }
    fun save(hot: Boolean) {
        val b = cur ?: return
        bg { api!!.writeFile(b.id, editFile, text, hot); dirty = false; toast = if (hot) "تم الحفظ والتحديث المباشر بدون إيقاف البوت" else "تم الحفظ" }
    }
    fun closeEditor() { screen = "files"; loadFiles() }

    fun createBot() {
        val n = newName.trim(); if (n.isEmpty()) return
        bg { val b = api!!.createBot(n); cur = b; newName = ""; sheet = null; ov = api!!.overview() }
    }
    fun upload(zip: Boolean) {
        val b = cur ?: ov?.bots?.firstOrNull() ?: return; cur = b
        picker.pick(zip) { name, data ->
            progress = .3f; progressText = if (zip) "جارٍ رفع $name وفكّه…" else "جارٍ رفع $name…"
            bg { try { api!!.upload(b.id, path, name, data, zip && name.endsWith(".zip")); progress = 1f; loadFiles(); toast = "تم الرفع" } finally { Thread.sleep(600); progress = null; sheet = null } }
        }
    }
    fun mkdir(n: String) { val b = cur ?: return; bg { api!!.mkdir(b.id, (if (path.isEmpty()) "" else "$path/") + n); loadFiles() } }
    fun openProxy() { proxyEdit = proxy; sheet = "proxy" }
    fun saveProxy() { val v = proxyEdit.trim(); bg { api!!.setProxy(v); proxy = v; sheet = null; toast = "تم حفظ الوكيل — أعد تشغيل البوت" } }
    fun checkUpdate() { checking = true; bg { try { upd = appUpdater?.check() ?: api!!.updateCheck() } finally { checking = false } } }
    fun applyUpdate() {
        val u = upd ?: return
        bg { if (appUpdater != null) appUpdater.install(u) { toast = it } else { api!!.updateApply(); toast = "تم تحديث السيرفر وسيُعاد تشغيله" } }
    }
}

@Composable
fun PyHostApp(m: AppModel) {
    val ov = m.ov
    val b = m.cur
    Box2 {
        when (m.screen) {
            "login" -> LoginScreen(m.user, m.pass, m.busy, m.error, { m.user = it }, { m.pass = it }, m::login)
            "panel" -> if (ov != null) PanelScreen(ov, m::openBot, { m.sheet = "newbot" }, m::nav)
            "console" -> if (b != null) ConsoleScreen(b, m.lines, { m.screen = "panel" }, m::action)
            "files" -> FilesScreen(b?.name ?: "—", m.path, m.items, { m.screen = "panel"; m.tab = 1 }, m::openFile, m::up, { m.sheet = "upload" }, { m.sheet = "upload" }, { m.sheet = "mk" }, { m.delTarget = it }, { m.sheet = "nf" }, m::nav)
            "editor" -> EditorScreen(m.editFile.substringAfterLast('/'), "الملفات", m.text, m.dirty, m::edit, m::closeEditor, { m.save(false) }, { m.save(true) }, m.toast)
            "settings" -> SettingsScreen(m.user, if (m.local) "هذا الهاتف" else m.server, ov?.server?.version ?: "—", m.upd, m.checking, m::checkUpdate, m::applyUpdate, { m.sheet = "lang" }, m::logout, m::nav, { m.sheet = "server" }, m.proxy, m::openProxy)
        }
        val dt = m.delTarget
        if (dt != null) DeleteSheet(dt.name, m::deleteFile) { m.delTarget = null }
        val tt = m.toast
        if (tt != null && m.screen != "editor") {
            androidx.compose.runtime.LaunchedEffect(tt) { kotlinx.coroutines.delay(3500); if (m.toast == tt) m.toast = null }
            Toast(tt, Modifier.align(androidx.compose.ui.Alignment.TopCenter).padding(top = 28.dp))
        }
        when (m.sheet) {
            "upload" -> UploadSheet(m.progress, m.progressText, { m.upload(false) }, { m.upload(true) }, { m.sheet = null })
            "newbot" -> NewBotSheet(m.newName, { m.newName = it }, m::createBot, { m.sheet = null })
            "nf" -> NewBotSheet(m.newName, { m.newName = it }, { m.newFile(m.newName); m.newName = ""; m.sheet = null }, { m.sheet = null }, "ملف جديد", "الاسم", "main.py")
            "mk" -> NewBotSheet(m.newName, { m.newName = it }, { m.mkdir(m.newName.trim()); m.newName = ""; m.sheet = null }, { m.sheet = null })
            "proxy" -> ProxySheet(m.proxyEdit, { m.proxyEdit = it }, m::saveProxy) { m.sheet = null }
            "lang" -> LangSheet { m.sheet = null }
            "server" -> ServerSheet(m.local, m.srvUrl, m.srvUser, m.srvPass, m.srvBusy, m.srvError, { m.srvUrl = it }, { m.srvUser = it }, { m.srvPass = it }, m::connectRemote, m::useLocal) { m.sheet = null }
        }
    }
}
