"""PyHost Local — يشغّل بوتات بايثون داخل الهاتف نفسه (Chaquopy). يحاكي نفس REST الخاص بالسيرفر
حتى تعمل نفس الواجهة: handle(method, path, body_bytes) -> (status, json_text)."""
import asyncio, ctypes, io, json, os, re, shutil, sys, threading, time, traceback, urllib.parse, urllib.request, uuid, zipfile

VERSION = "1.0.0-local"
HOME = None
SKIP_TOKEN = False  # (غير مستخدم الآن: لا يُفحص التوكن قبل التثبيت)
BOOT = time.time()
_lock = threading.RLock()
_rt = {}
STEP_DEFS = [("files", "فحص الملفات"), ("token", "التحقق من التوكن"), ("libs", "تثبيت المكتبات"), ("start", "تشغيل البوت"), ("connect", "الاتصال بتيليجرام")]
TOKEN_RE = re.compile(r"(?<![0-9A-Za-z_])(\d{8,11}:[A-Za-z0-9_-]{35})(?![A-Za-z0-9_-])")
PIP_NAMES = {"telegram": "python-telegram-bot", "dotenv": "python-dotenv", "PIL": "pillow", "yaml": "pyyaml", "bs4": "beautifulsoup4",
             "telebot": "pyTelegramBotAPI", "dateutil": "python-dateutil", "jwt": "pyjwt"}
NATIVE_BUNDLED = {"aiohttp", "multidict", "yarl", "frozenlist", "aiosignal", "propcache"}
MAX_UPLOAD = 60 * 1024 * 1024


class FileError(Exception):
    pass


# ───────────── تخزين ─────────────
def init(data_dir):
    global HOME
    HOME = data_dir
    os.makedirs(os.path.join(HOME, "bots"), exist_ok=True)
    now = time.time()
    last = float(_kv("hb", "0")); clean = _kv("clean", "1") == "1"
    if last and not clean and now - last > 60:
        _event("server_outage", "انقطع التشغيل (الهاتف أو التطبيق أُغلق)", now - last)
    elif last:
        _event("server_restart", "أُعيد تشغيل الخدمة", None)
    _kv_set("clean", "0"); _kv_set("boot", str(now))
    threading.Thread(target=_heartbeat, daemon=True).start()


def _p(*a): return os.path.join(HOME, *a)


def _load(name, default):
    try:
        with open(_p(name), encoding="utf-8") as f: return json.load(f)
    except Exception: return default


def _save(name, data):
    tmp = _p(name + ".tmp")
    with open(tmp, "w", encoding="utf-8") as f: json.dump(data, f, ensure_ascii=False)
    os.replace(tmp, _p(name))


def _kv(k, d=""): return _load("kv.json", {}).get(k, d)
def _kv_set(k, v):
    with _lock:
        x = _load("kv.json", {}); x[k] = v; _save("kv.json", x)


def _event(kind, detail, seconds):
    with _lock:
        ev = _load("events.json", []); ev.append({"ts": int(time.time()), "kind": kind, "detail": detail, "seconds": seconds}); _save("events.json", ev[-200:])


def _heartbeat():
    while True:
        _kv_set("hb", str(time.time())); time.sleep(5)


def mark_clean_stop(): _kv_set("clean", "1")


def _bots(): return _load("bots.json", {})
def code_dir(bid): return _p("bots", bid, "code")


# ───────────── ملفات ─────────────
def safe(bid, rel):
    base = os.path.realpath(code_dir(bid))
    p = os.path.realpath(os.path.join(base, (rel or "").lstrip("/")))
    if p != base and not p.startswith(base + os.sep): raise FileError("مسار غير مسموح")
    return p


def listing(bid, rel=""):
    d = safe(bid, rel)
    if not os.path.isdir(d): raise FileError("المجلد غير موجود")
    out = []
    for n in sorted(os.listdir(d), key=lambda x: (not os.path.isdir(os.path.join(d, x)), x.lower())):
        if n in ("__pycache__", ".libs"): continue
        p = os.path.join(d, n); isd = os.path.isdir(p)
        out.append({"name": n, "dir": isd, "size": 0 if isd else os.path.getsize(p), "mtime": int(os.path.getmtime(p)),
                    "children": len(os.listdir(p)) if isd else 0, "secret": n == ".env", "main": n == "main.py" and not rel.strip("/")})
    return out


def extract_zip(bid, data, dest=""):
    zf = zipfile.ZipFile(io.BytesIO(data)); names = [i for i in zf.infolist() if not i.is_dir()]
    if len(names) > 5000 or sum(i.file_size for i in names) > 300 * 1024 * 1024: raise FileError("الملف المضغوط كبير جداً")
    tops = {i.filename.split("/")[0] for i in names}
    strip = len(tops) == 1 and all("/" in i.filename for i in names)
    base = safe(bid, dest); n = 0
    for i in names:
        rel = i.filename.split("/", 1)[1] if strip else i.filename
        if not rel or ".." in rel.split("/") or rel.startswith("/") or (i.external_attr >> 28) == 0xA: continue
        t = os.path.realpath(os.path.join(base, rel))
        if not t.startswith(os.path.realpath(base) + os.sep): raise FileError("مسار غير آمن داخل الملف المضغوط")
        os.makedirs(os.path.dirname(t), exist_ok=True)
        with zf.open(i) as s, open(t, "wb") as o: shutil.copyfileobj(s, o)
        n += 1
    return n


# ───────────── حالة التشغيل ─────────────
class Rt:
    def __init__(self, bid):
        self.id = bid; self.reset(); self.log = []; self.base = 0; self.thread = None; self.loop = None; self.state = "stopped"
        self.started = 0.0; self.gen = 0; self.err = ""; self.hint = ""; self.fix = None; self.user = None; self.busy = False; self.crashes = []

    def reset(self):
        self.steps = [{"key": k, "label": l, "state": "wait", "detail": "بانتظار البدء"} for k, l in STEP_DEFS]; self.lib = [0, 0]

    def add(self, kind, text):
        for ln in str(text).splitlines() or [""]:
            if not ln.strip() and kind != "cmd": continue
            self.log.append({"t": time.strftime("%H:%M:%S"), "k": kind, "x": ln[:600]})
        if len(self.log) > 3000: d = len(self.log) - 2500; del self.log[:d]; self.base += d

    def step(self, key, state, detail=None):
        for s in self.steps:
            if s["key"] == key:
                s["state"] = state
                if detail is not None: s["detail"] = detail


def rt(bid):
    with _lock:
        if bid not in _rt: _rt[bid] = Rt(bid)
        return _rt[bid]


class _Router(io.TextIOBase):
    """يوجّه print/logging لكل بوت إلى سجلّه حسب الخيط"""
    def __init__(self, orig, kind): self.orig = orig; self.kind = kind; self.buf = {}
    def writable(self): return True
    def write(self, s):
        bid = getattr(threading.current_thread(), "bot_id", None)
        if bid is None:
            try: return self.orig.write(s)
            except Exception: return len(s)
        b = self.buf.get(bid, "") + s
        *lines, rest = b.split("\n"); self.buf[bid] = rest
        r = rt(bid)
        for ln in lines:
            k = self.kind
            if k == "info" and re.search(r"Traceback|Error|Exception", ln): k = "err"
            elif re.search(r"\bWARNING\b", ln): k = "warn"
            elif re.search(r"\b(ERROR|CRITICAL)\b|Traceback|Error:", ln): k = "err"
            r.add(k, ln)
            if not getattr(r, "diagged", False) and re.search(r"Errno 101|Network is unreachable|Max retries exceeded|ConnectionError", ln):
                r.diagged = True; threading.Thread(target=diag, args=(r,), daemon=True).start()
        return len(s)
    def flush(self): pass


def diag(r):
    """فحص الشبكة من داخل الهاتف ويكتب النتيجة في سجل البوت"""
    import socket
    res = {}
    r.add("warn", "— فحص الشبكة من داخل الهاتف —")
    for host in ("api.telegram.org", "pypi.org", "www.google.com"):
        try: infos = socket.getaddrinfo(host, 443, type=socket.SOCK_STREAM)
        except Exception as e: r.add("err", f"{host}: فشل DNS ({e})"); res[host] = False; continue
        ok = False
        for fam, _, _, _, addr in infos[:4]:
            try:
                c = socket.socket(fam, socket.SOCK_STREAM); c.settimeout(5); c.connect(addr[:2]); c.close(); ok = True
                r.add("ok", f"{host} ← {addr[0]} متصل ✓"); break
            except Exception as e: r.add("err", f"{host} ← {addr[0]}: {e}")
        res[host] = ok
    if not res.get("api.telegram.org") and (res.get("pypi.org") or res.get("www.google.com")):
        r.add("warn", "الإنترنت يعمل لكن تيليجرام لا يصل من هذه الشبكة (محجوب غالباً). الحل: شغّل VPN يشمل كل التطبيقات، أو ضع وكيلاً (Proxy) في الإعدادات ← وكيل الاتصال.")
    elif not any(res.values()):
        r.add("warn", "لا يوجد اتصال بالإنترنت من التطبيق. تأكد من الواي فاي/البيانات وأن التطبيق غير مقيّد في الخلفية.")


def _install_hooks():
    if isinstance(sys.stdout, _Router): return
    import socket
    _gai = socket.getaddrinfo
    def _v4_first(*a, **k):
        out = _gai(*a, **k)
        return sorted(out, key=lambda x: 0 if x[0] == socket.AF_INET else 1)
    socket.getaddrinfo = _v4_first
    sys.stdout = _Router(sys.stdout, "info"); sys.stderr = _Router(sys.stderr, "info")
    try:  # لا إشارات خارج الخيط الرئيسي
        import asyncio.unix_events as ue
        ue._UnixSelectorEventLoop.add_signal_handler = lambda *a, **k: None
        ue._UnixSelectorEventLoop.remove_signal_handler = lambda *a, **k: False
    except Exception: pass
    import signal
    _orig = signal.signal
    def _sig(*a, **k):
        if threading.current_thread() is threading.main_thread(): return _orig(*a, **k)
    signal.signal = _sig
    _ol = asyncio.new_event_loop
    def _nl(*a, **k):
        l = _ol(*a, **k); bid = getattr(threading.current_thread(), "bot_id", None)
        if bid: rt(bid).loop = l
        return l
    asyncio.new_event_loop = _nl


# ───────────── تثبيت المكتبات (بايثون صرف) ─────────────
def _libs(bid): return os.path.join(code_dir(bid), ".libs")


def _marker_ok(marker):
    if not marker: return True
    if "extra" in marker: return False
    m = re.sub(r'python_version\s*([<>=!]=?)\s*["\'](\d+)\.(\d+)["\']', lambda x: f"({sys.version_info[0]},{sys.version_info[1]}){x.group(1)}({x.group(2)},{x.group(3)})", marker)
    env = {"sys_platform": "linux", "platform_system": "Linux", "os_name": "posix", "implementation_name": "cpython", "platform_python_implementation": "CPython",
           "python_full_version": "3.12.0", "platform_machine": "aarch64", "platform_release": "", "platform_version": "", "implementation_version": "3.12.0"}
    try: return bool(eval(m, {"__builtins__": {}}, env))
    except Exception: return True


def _norm(n): return re.sub(r"[-_.]+", "-", n).lower()


def _pip_install(req, libs, done, log):
    m = re.match(r"\s*([A-Za-z0-9_.\-]+)\s*(\[[^\]]*\])?\s*(.*)", req)
    if not m: return
    name = m.group(1); rest = m.group(3).split(";")[0].strip(); marker = req.split(";", 1)[1].strip() if ";" in req else ""
    if not _marker_ok(marker) or _norm(name) in done: return
    done.add(_norm(name))
    if _norm(name) in NATIVE_BUNDLED:
        log("dim", f"{name}: مضمّنة في التطبيق"); return
    pin = re.search(r"==\s*([\w\.\-]+)", rest)
    url = f"https://pypi.org/pypi/{name}/{pin.group(1)}/json" if pin else f"https://pypi.org/pypi/{name}/json"
    try:
        with urllib.request.urlopen(url, timeout=30) as r: info = json.load(r)
    except Exception as e:
        raise RuntimeError(f"No matching distribution found for {name} ({e})")
    ver = info["info"]["version"]
    whl = [u for u in info["urls"] if u["filename"].endswith("-none-any.whl")]
    if not whl:
        raise RuntimeError(f"{name}=={ver} غير مدعومة على الهاتف (تحتاج بناءً أصلياً، ليست بايثون صرف)")
    log("cmd", f"pip install {name}=={ver}")
    with urllib.request.urlopen(whl[0]["url"], timeout=120) as r: data = r.read()
    zipfile.ZipFile(io.BytesIO(data)).extractall(libs)
    log("ok", f"✓ {name} {ver}")
    for d in info["info"].get("requires_dist") or []:
        _pip_install(d, libs, done, log)


def _requirements(bid):
    p = os.path.join(code_dir(bid), "requirements.txt")
    if not os.path.isfile(p): return None
    out = []
    for ln in open(p, encoding="utf-8", errors="ignore"):
        ln = ln.split("#")[0].strip()
        if ln and not ln.startswith("-"): out.append(ln)
    return out


# ───────────── خط التشغيل ─────────────
def find_tokens(bid):
    base = code_dir(bid); found = []
    names = [".env", "main.py", "config.py", "settings.py"] + sorted(n for n in os.listdir(base) if n.endswith(".py"))[:15]
    for n in dict.fromkeys(names):
        p = os.path.join(base, n)
        try:
            if os.path.isfile(p) and os.path.getsize(p) < 3_000_000:
                for t in TOKEN_RE.findall(open(p, encoding="utf-8", errors="ignore").read()):
                    if t not in found: found.append(t)
        except OSError: pass
    return found


def get_me(token):
    try:
        with urllib.request.urlopen(f"https://api.telegram.org/bot{token}/getMe", timeout=15) as r: d = json.load(r)
        return (True, d["result"].get("username")) if d.get("ok") else (False, d.get("description", "رفض تيليجرام التوكن"))
    except urllib.error.HTTPError as e: return False, "التوكن غير صالح أو ملغى" if e.code in (401, 404) else f"خطأ HTTP {e.code}"
    except Exception as e: return False, f"تعذّر الاتصال بتيليجرام: {e}"


def analyze(lines):
    txt = "\n".join(lines)
    m = re.search(r"No module named '([\w\.]+)'", txt)
    if m:
        mod = m.group(1).split(".")[0]; pkg = PIP_NAMES.get(mod, mod.replace("_", "-"))
        return f"ModuleNotFoundError: No module named '{mod}'", f"أضف «{pkg}» إلى requirements.txt ثم أعد التشغيل.", {"type": "add_requirement", "package": pkg}
    m = re.search(r"No matching distribution found for ([\w\.\-]+)", txt)
    if m:
        n = m.group(1); alt = n.replace("_", "-")
        if alt != n: return f"المكتبة غير موجودة: {n}", f"الاسم الصحيح غالباً: {alt}", {"type": "rename_requirement", "old": n, "new": alt}
        return f"المكتبة غير موجودة: {n}", "تأكد من الاسم في requirements.txt", None
    m = re.search(r"SyntaxError.*", txt)
    if m: return m.group(0)[:160], "يوجد خطأ كتابة في الكود، افتح الملف وصحّحه.", None
    if "InvalidToken" in txt or "Unauthorized" in txt: return "التوكن غير صالح", "استبدل التوكن من BotFather.", None
    last = [l for l in lines if l.strip()]
    return (last[-1][:200] if last else "توقف البوت"), "راجع السجل أعلاه.", None


def _kill(r):
    th = r.thread; r.gen += 1
    if r.loop is not None:
        try: r.loop.call_soon_threadsafe(r.loop.stop)
        except Exception: pass
    if th and th.is_alive():
        ctypes.pythonapi.PyThreadState_SetAsyncExc(ctypes.c_ulong(th.ident), ctypes.py_object(SystemExit))
        th.join(6)
    r.thread = None; r.loop = None


def _run_main(bid, gen):
    r = rt(bid); th = threading.current_thread(); th.bot_id = bid
    d = code_dir(bid); before = set(sys.modules)
    saved_path = list(sys.path); saved_env = dict(os.environ)
    try:
        os.chdir(d)
        for p in (_libs(bid), d):
            if p in sys.path: sys.path.remove(p)
            sys.path.insert(0, p)
        px = _kv("proxy", "").strip()
        if px:
            for k in ("HTTPS_PROXY", "HTTP_PROXY", "ALL_PROXY", "https_proxy", "http_proxy", "all_proxy"): os.environ[k] = px
            r.add("info", f"وكيل الاتصال مفعّل: {px.split('@')[-1]}")
        envf = os.path.join(d, ".env")
        if os.path.isfile(envf):
            for ln in open(envf, encoding="utf-8", errors="ignore"):
                if "=" in ln and not ln.strip().startswith("#"):
                    k, v = ln.split("=", 1); os.environ[k.strip()] = v.strip().strip("\"'")
        r.add("cmd", "$ python main.py")
        asyncio.set_event_loop(None)
        import runpy
        runpy.run_path(os.path.join(d, "main.py"), run_name="__main__")
        r.add("warn", "انتهى البوت من التنفيذ")
    except SystemExit: pass
    except BaseException:
        r.add("err", traceback.format_exc())
    finally:
        sys.path[:] = saved_path
        os.environ.clear(); os.environ.update(saved_env)
        for m in set(sys.modules) - before:
            f = getattr(sys.modules.get(m), "__file__", None) or ""
            if f.startswith(d) or f.startswith(_libs(bid)): sys.modules.pop(m, None)
        try:
            l = r.loop
            if l and not l.is_closed(): l.close()
        except Exception: pass


def start(bid):
    r = rt(bid)
    if r.busy: return
    _install_hooks()
    r.busy = True; r.state = "installing"; r.err = r.hint = ""; r.fix = None; r.reset(); r.diagged = False
    _set_desired(bid, 1)
    threading.Thread(target=_pipeline, args=(bid,), daemon=True).start()


def _fail(r, step, msg, hint="", fix=None):
    r.step(step, "fail", msg); r.state = "error"; r.err = msg; r.hint = hint; r.fix = fix; r.busy = False; r.add("err", msg)


def _pipeline(bid):
    r = rt(bid)
    try:
        _kill(r)
        d = code_dir(bid)
        r.step("files", "run", "يفحص الملفات"); r.add("info", "فحص الملفات…")
        if not os.path.isfile(os.path.join(d, "main.py")): return _fail(r, "files", "الملف main.py غير موجود", "ارفع main.py أو ملفاً مضغوطاً يحتويه.")
        try: compile(open(os.path.join(d, "main.py"), encoding="utf-8").read(), "main.py", "exec")
        except SyntaxError as e: return _fail(r, "files", f"SyntaxError: {e.msg} (سطر {e.lineno})", "صحّح الخطأ في الكود.")
        r.step("files", "done", "main.py موجود وسليم")
        r.step("token", "run", "يبحث عن التوكن"); toks = find_tokens(bid)
        r.step("token", "done", "تم العثور على توكن" if toks else "لا يوجد توكن ظاهر — يُكمل التثبيت")
        r.add("info", "التوكن لا يُفحص قبل التثبيت؛ يتصل البوت بتيليجرام بعد التشغيل.")
        reqs = _requirements(bid)
        if _kv("proxy", "").lower().startswith("socks") and reqs is not None and not any("pysocks" in q.lower() for q in reqs): reqs = reqs + ["PySocks"]
        if reqs is None: r.step("libs", "done", "لا يوجد requirements.txt — تخطّي")
        else:
            libs = _libs(bid); os.makedirs(libs, exist_ok=True); r.lib = [0, len(reqs)]; done = set()
            r.step("libs", "run", f"0 من {len(reqs)}"); hp = os.path.join(libs, ".reqhash"); hv = str(hash(tuple(reqs)) if False else "|".join(reqs))
            if os.path.isfile(hp) and open(hp).read() == hv:
                r.lib = [len(reqs), len(reqs)]; r.step("libs", "done", f"{len(reqs)} مكتبة مثبّتة مسبقاً"); reqs = []
            try:
                for i, q in enumerate(reqs):
                    _pip_install(q, libs, done, r.add); r.lib[0] = i + 1; r.step("libs", "run", f"{i + 1} من {len(reqs)}")
            except Exception as e:
                msg = str(e); r.add("err", msg); h, hint, fx = analyze([msg]) if "No matching" in msg else (msg[:160], "هذه المكتبة تحتاج بناءً أصلياً — جرّب بديلاً بايثون صرف.", None)
                return _fail(r, "libs", h, hint, fx)
            if reqs: open(hp, "w").write(hv); r.step("libs", "done", f"تم تثبيت {len(reqs)} مكتبة")
        r.step("start", "run", "يشغّل python main.py"); r.state = "starting"
        gen = r.gen + 1; r.gen = gen; r.started = time.time()
        th = threading.Thread(target=_run_main, args=(bid, gen), daemon=True, name=f"bot-{bid}"); r.thread = th; th.start()
        r.step("start", "done", "main.py يعمل"); r.step("connect", "run", "ينتظر الاتصال")
        t0 = time.time()
        while time.time() - t0 < 5:
            if not th.is_alive(): break
            time.sleep(.5)
        if not th.is_alive():
            lines = [l["x"] for l in r.log[-40:]]; h, hint, fx = analyze(lines); return _fail(r, "connect", h, hint, fx)
        r.step("connect", "done", "يعمل"); r.state = "running"; r.busy = False; r.add("ok", "✓ البوت يعمل الآن")
        threading.Thread(target=_watch, args=(bid, gen), daemon=True).start()
    except Exception as e:
        _fail(r, "start", f"{type(e).__name__}: {e}")


def _watch(bid, gen):
    r = rt(bid)
    while r.gen == gen and r.thread is not None:
        time.sleep(2)
        if r.thread and not r.thread.is_alive() and r.gen == gen and not r.busy:
            now = time.time(); r.crashes = [c for c in r.crashes if now - c < 120] + [now]
            if _bots().get(bid, {}).get("desired") != 1: return
            if len(r.crashes) > 5:
                r.state = "error"; r.err = "توقف بعد انهيارات متكررة"; r.hint = "راجع السجل وأصلح الخطأ."; _event("bot_crash_loop", _bots().get(bid, {}).get("name", ""), None); return
            r.add("warn", "البوت توقف — إعادة تشغيل تلقائية…"); _event("bot_restart", _bots().get(bid, {}).get("name", ""), None)
            _bump_restarts(bid); time.sleep(min(2 ** len(r.crashes), 20)); start(bid); return


def _set_desired(bid, v):
    with _lock:
        b = _bots()
        if bid in b: b[bid]["desired"] = v; _save("bots.json", b)


def _bump_restarts(bid):
    with _lock:
        b = _bots()
        if bid in b: b[bid]["restarts"] = b[bid].get("restarts", 0) + 1; _save("bots.json", b)


def stop(bid):
    r = rt(bid); _set_desired(bid, 0); _kill(r); r.state = "stopped"; r.busy = False; r.add("warn", "تم إيقاف البوت"); r.reset()


def autostart():
    for bid, b in _bots().items():
        if b.get("desired") == 1 and b.get("autostart", 1): start(bid)


def apply_fix(bid):
    r = rt(bid); fx = r.fix
    if not fx: raise FileError("لا يوجد إصلاح تلقائي")
    p = os.path.join(code_dir(bid), "requirements.txt"); cur = open(p, encoding="utf-8").read() if os.path.isfile(p) else ""
    if fx["type"] == "add_requirement": cur = (cur.rstrip("\n") + "\n" if cur else "") + fx["package"] + "\n"
    elif fx["type"] == "rename_requirement": cur = re.sub(r"(?m)^" + re.escape(fx["old"]) + r"\b", fx["new"], cur)
    open(p, "w", encoding="utf-8").write(cur); r.add("ok", "تم تعديل requirements.txt تلقائياً"); start(bid)


def snapshot(bid):
    r = rt(bid); alive = bool(r.thread and r.thread.is_alive()); row = _bots().get(bid, {})
    st = r.state if r.state != "running" or alive else "stopped"
    return {"state": st, "steps": r.steps, "pid": os.getpid() if alive else None, "uptime": int(time.time() - r.started) if alive else 0, "mem": 0,
            "restarts": row.get("restarts", 0), "error": r.err, "hint": r.hint, "fix": r.fix, "lib": r.lib, "username": r.user}


def stats():
    now = time.time(); up = now - float(_kv("boot", str(BOOT))); ev = _load("events.json", []); day = 86400
    out = [e for e in ev if e["kind"] == "server_outage" and now - e["ts"] < 30 * day]; down = sum(e["seconds"] or 0 for e in out)
    strip = []
    for i in range(30):
        a = now - (29 - i) * day; s = sum(e["seconds"] or 0 for e in out if a - day < e["ts"] <= a)
        strip.append(2 if s > 3600 else 1 if s > 0 else 0)
    last = ev[-1] if ev else None
    ram_t = ram_u = 0
    try:
        mi = {l.split(":")[0]: int(l.split()[1]) * 1024 for l in open("/proc/meminfo") if ":" in l}; ram_t = mi["MemTotal"]; ram_u = ram_t - mi.get("MemAvailable", 0)
    except Exception: pass
    du = shutil.disk_usage(HOME)
    return {"uptime": int(up), "outages": len(out), "auto_restarts": sum(1 for e in ev if e["kind"] == "bot_restart"), "longest_outage": int(max([e["seconds"] or 0 for e in out], default=0)),
            "availability": round(100 * (1 - min(down, 30 * day) / (30 * day)), 2), "strip": strip, "last_event": last, "cpu": 0.0, "ram": round(100 * ram_u / ram_t, 1) if ram_t else 0.0,
            "ram_used": ram_u, "ram_total": ram_t, "disk": round(100 * du.used / du.total, 1), "disk_used": du.used, "disk_total": du.total, "version": VERSION}


# ───────────── REST محاكى ─────────────
NAME_RE = re.compile(r"^[\w\-\. ]{1,40}$", re.U)


def handle(method, path, body=b""):
    try:
        body = bytes(body) if body is not None else b""
        u = urllib.parse.urlparse(path); q = {k: v[0] for k, v in urllib.parse.parse_qs(u.query).items()}; segs = [s for s in u.path.split("/") if s]
        j = (lambda: json.loads(body.decode("utf-8") or "{}")) if body else (lambda: {})
        ok = lambda o: (200, json.dumps(o, ensure_ascii=False))
        if u.path == "/api/overview":
            return ok({"server": stats(), "bots": [{"id": i, "name": b["name"], **snapshot(i)} for i, b in _bots().items()]})
        if u.path == "/api/proxy":
            if method == "PUT": v = str(j().get("proxy", "")).strip(); _kv_set("proxy", v); return ok({"ok": True, "proxy": v})
            return ok({"proxy": _kv("proxy", "")})
        if u.path == "/api/update/check": return ok({"current": VERSION, "available": False, "configured": False})
        if u.path == "/api/bots" and method == "POST":
            n = str(j().get("name", "")).strip()
            if not NAME_RE.match(n): return 400, json.dumps({"detail": "اسم غير صالح (حروف وأرقام ونقطة وشرطة فقط)"})
            bid = uuid.uuid4().hex[:10]; os.makedirs(code_dir(bid), exist_ok=True)
            with _lock: b = _bots(); b[bid] = {"name": n, "created": int(time.time()), "desired": 0}; _save("bots.json", b)
            return ok({"id": bid, "name": n, **snapshot(bid)})
        if len(segs) >= 3 and segs[:2] == ["api", "bots"]:
            bid = segs[2]
            if bid not in _bots(): return 404, json.dumps({"detail": "البوت غير موجود"})
            tail = "/".join(segs[3:])
            if not tail and method == "DELETE": stop(bid); shutil.rmtree(_p("bots", bid), ignore_errors=True); _rt.pop(bid, None); b = _bots(); b.pop(bid); _save("bots.json", b); return ok({"ok": True})
            if not tail: return ok({"id": bid, "name": _bots()[bid]["name"], **snapshot(bid)})
            if tail == "logs":
                r = rt(bid); since = int(q.get("since", 0)); i = max(0, since - r.base)
                return ok({"lines": r.log[i:], "next": r.base + len(r.log), **snapshot(bid)})
            if tail == "files": return ok({"path": q.get("path", ""), "items": listing(bid, q.get("path", ""))})
            if tail == "file" and method == "GET":
                p = safe(bid, q["path"])
                if not os.path.isfile(p): raise FileError("الملف غير موجود")
                if os.path.getsize(p) > 300_000: raise FileError("الملف كبير جداً للتحرير هنا (أكثر من 300KB)")
                return ok({"path": q["path"], "content": open(p, encoding="utf-8", errors="replace").read()})
            if tail == "file" and method == "PUT":
                b = j(); p = safe(bid, str(b["path"]))
                if os.path.isdir(p): raise FileError("هذا مجلد")
                os.makedirs(os.path.dirname(p), exist_ok=True); open(p + ".tmp~", "w", encoding="utf-8").write(str(b["content"])); os.replace(p + ".tmp~", p)
                if b.get("hot") and rt(bid).state in ("running", "error"): rt(bid).add("ok", "تحديث مباشر…"); _event("hot_update", _bots()[bid]["name"], None); start(bid)
                return ok({"ok": True})
            if tail == "file" and method == "DELETE":
                p = safe(bid, q["path"])
                if p == os.path.realpath(code_dir(bid)): raise FileError("لا يمكن حذف المجلد الرئيسي")
                shutil.rmtree(p) if os.path.isdir(p) else os.remove(p); return ok({"ok": True})
            if tail == "mkdir": os.makedirs(safe(bid, str(j()["path"])), exist_ok=True); return ok({"ok": True})
            if tail == "upload":
                if len(body) > MAX_UPLOAD: raise FileError("الملف كبير جداً")
                name = os.path.basename(q.get("name", "file")); dest = q.get("path", "")
                if q.get("extract") == "1" and name.lower().endswith(".zip"): n = extract_zip(bid, body, dest); return ok({"ok": True, "extracted": n})
                p = safe(bid, os.path.join(dest, name)); os.makedirs(os.path.dirname(p), exist_ok=True); open(p, "wb").write(body); return ok({"ok": True})
            if tail == "fix" and method == "POST": apply_fix(bid); return ok({"ok": True})
            if method == "POST" and tail in ("start", "stop", "restart", "hotupdate"):
                if tail == "stop": stop(bid)
                else: start(bid)
                return ok({"ok": True})
        return 404, json.dumps({"detail": "غير موجود"})
    except FileError as e: return 400, json.dumps({"detail": str(e)}, ensure_ascii=False)
    except KeyError as e: return 400, json.dumps({"detail": f"حقل ناقص: {e}"}, ensure_ascii=False)
    except Exception as e: return 500, json.dumps({"detail": f"{type(e).__name__}: {e}"}, ensure_ascii=False)
