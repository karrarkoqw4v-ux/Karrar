"""مدير تشغيل البوتات: فحص الملفات ← التحقق من التوكن ← تثبيت المكاتب (حقيقي) ← التشغيل ← الاتصال.
مع مراقبة وإعادة تشغيل تلقائية وتحديث مباشر وتسجيل كل انقطاع."""
import asyncio
import hashlib
import os
import re
import signal
import sys
import time
from dataclasses import dataclass, field
from pathlib import Path

import psutil

from . import store, tokens
from .files import bot_dir, code_dir

STEP_DEFS = [("files", "فحص الملفات"), ("token", "التحقق من التوكن"), ("libs", "تثبيت المكاتب"), ("start", "تشغيل البوت"), ("connect", "الاتصال بتيليجرام")]
# أسماء الاستيراد التي تختلف عن اسم الحزمة في pip
PIP_NAMES = {"telegram": "python-telegram-bot", "dotenv": "python-dotenv", "PIL": "pillow", "cv2": "opencv-python-headless", "yaml": "pyyaml",
             "bs4": "beautifulsoup4", "sklearn": "scikit-learn", "aiohttp_socks": "aiohttp-socks", "telebot": "pyTelegramBotAPI", "Crypto": "pycryptodome",
             "dateutil": "python-dateutil", "serial": "pyserial", "jwt": "pyjwt", "magic": "python-magic", "fitz": "pymupdf"}


@dataclass
class Rt:
    id: str
    steps: list = field(default_factory=lambda: [{"key": k, "label": l, "state": "wait", "detail": "بانتظار البدء"} for k, l in STEP_DEFS])
    state: str = "stopped"          # stopped | installing | starting | running | error
    proc: asyncio.subprocess.Process | None = None
    started_at: float = 0.0
    last_error: str = ""
    hint: str = ""
    fix: dict | None = None
    task: asyncio.Task | None = None
    stopping: bool = False
    busy: bool = False
    crashes: list = field(default_factory=list)
    token: dict = field(default_factory=dict)
    lib_done: int = 0
    lib_total: int = 0


RT: dict[str, Rt] = {}


def rt(bot_id: str) -> Rt:
    if bot_id not in RT:
        RT[bot_id] = Rt(bot_id)
    return RT[bot_id]


# ───────── السجلات ─────────
def log_path(bot_id: str) -> Path:
    return bot_dir(bot_id) / "run.log"


def log(bot_id: str, text: str, kind: str = "info") -> None:
    p = log_path(bot_id)
    p.parent.mkdir(parents=True, exist_ok=True)
    if p.exists() and p.stat().st_size > 3_000_000:
        keep = p.read_bytes()[-500_000:]
        p.write_bytes(keep[keep.find(b"\n") + 1:])
    with open(p, "a", encoding="utf-8") as f:
        for ln in str(text).replace("\r", "").split("\n"):
            f.write(f"{time.strftime('%H:%M:%S')}\t{kind}\t{ln}\n")


def read_log(bot_id: str, offset: int) -> tuple[list[dict], int]:
    p = log_path(bot_id)
    if not p.exists():
        return [], 0
    size = p.stat().st_size
    if offset > size or offset < 0:
        offset = max(0, size - 60_000)
    with open(p, "rb") as f:
        f.seek(offset)
        data = f.read(400_000)
    cut = data.rfind(b"\n") + 1                       # لا نقطع سطراً ناقصاً
    out = []
    for ln in data[:cut].decode("utf-8", "replace").split("\n"):
        if not ln:
            continue
        a = ln.split("\t", 2)
        out.append({"t": a[0], "k": a[1], "x": a[2]} if len(a) == 3 else {"t": "", "k": "info", "x": ln})
    return out, offset + cut


# ───────── الخطوات ─────────
def step(r: Rt, key: str, state: str, detail: str) -> None:
    for s in r.steps:
        if s["key"] == key:
            s["state"], s["detail"] = state, detail


def reset_steps(r: Rt) -> None:
    for s in r.steps:
        s["state"], s["detail"] = "wait", "بانتظار البدء"
    r.last_error, r.hint, r.fix = "", "", None
    r.lib_done = r.lib_total = 0


def reqs(bot_id: str) -> list[str]:
    p = code_dir(bot_id) / "requirements.txt"
    if not p.is_file():
        return []
    return [l.strip() for l in p.read_text(encoding="utf-8", errors="ignore").splitlines() if l.strip() and not l.strip().startswith(("#", "-"))]


def venv_py(bot_id: str) -> str:
    v = bot_dir(bot_id) / "venv" / "bin" / "python"
    return str(v) if v.exists() else sys.executable


def fail(r: Rt, key: str, msg: str, hint: str = "", fix: dict | None = None) -> None:
    step(r, key, "fail", msg)
    r.state, r.last_error, r.hint, r.fix = "error", msg, hint, fix
    log(r.id, f"✗ {msg}", "err")
    if hint:
        log(r.id, f"تلميح: {hint}", "warn")


async def _run_stream(bot_id: str, argv: list[str], cwd: Path, on_line=None, kind: str = "dim") -> int:
    p = await asyncio.create_subprocess_exec(*argv, cwd=str(cwd), stdout=asyncio.subprocess.PIPE, stderr=asyncio.subprocess.STDOUT)
    assert p.stdout
    async for raw in p.stdout:
        ln = raw.decode("utf-8", "replace").rstrip()
        if ln:
            k = "err" if ln.startswith("ERROR") else kind
            log(bot_id, ln, k)
            if on_line:
                on_line(ln)
    return await p.wait()


def analyze_failure(bot_id: str, lines: list[str]) -> tuple[str, str, dict | None]:
    """يحوّل مخرجات الفشل إلى رسالة وتلميح وإصلاح تلقائي"""
    txt = "\n".join(lines)
    m = re.search(r"No module named '([\w\.]+)'", txt)
    if m:
        mod = m.group(1).split(".")[0]
        pkg = PIP_NAMES.get(mod, mod.replace("_", "-"))
        return f"ModuleNotFoundError: No module named '{mod}'", f"أضف «{pkg}» إلى requirements.txt ثم أعد التشغيل.", {"type": "add_requirement", "package": pkg}
    m = re.search(r"No matching distribution found for ([\w\.\-]+)", txt) or re.search(r"Could not find a version that satisfies the requirement ([\w\.\-]+)", txt)
    if m:
        name = m.group(1)
        alt = name.replace("_", "-")
        if alt != name:
            return f"المكتبة غير موجودة: {name}", f"الاسم الصحيح على pip غالباً: {alt}", {"type": "rename_requirement", "old": name, "new": alt}
        return f"المكتبة غير موجودة: {name}", "تأكد من اسم المكتبة وإصدارها في requirements.txt", None
    m = re.search(r"SyntaxError.*", txt)
    if m:
        return m.group(0)[:160], "يوجد خطأ كتابة في الكود، افتح الملف وصحّحه.", None
    if "InvalidToken" in txt or "Unauthorized" in txt:
        return "رفض تيليجرام التوكن", "تأكد من التوكن في الكود أو ملف .env", None
    last = next((l for l in reversed(lines) if l.strip()), "توقف البوت")
    return last[:200], "", None


# ───────── خط التشغيل ─────────
async def pipeline(bot_id: str, *, hot: bool = False) -> None:
    r = rt(bot_id)
    if r.busy:
        return
    r.busy = True
    try:
        base = code_dir(bot_id)
        if not hot:
            reset_steps(r)
        if not hot:
            r.state = "installing"
        log(bot_id, "─── بدء التشغيل ───" if not hot else "─── تحديث مباشر ───", "cmd")
        # 1) الملفات
        step(r, "files", "run", "جارٍ الفحص…")
        if not (base / "main.py").is_file():
            return fail(r, "files", "الملف الرئيسي main.py غير موجود", "ارفع ملف main.py في المجلد الرئيسي للبوت.")
        rq = reqs(bot_id)
        step(r, "files", "done", f"main.py موجود · {len(rq)} مكتبات في requirements.txt" if rq else "main.py موجود · لا يوجد requirements.txt")
        log(bot_id, f"✓ main.py موجود، {len(rq)} مكتبة مطلوبة", "ok")
        # 2) التوكن
        step(r, "token", "run", "جارٍ التحقق…")
        toks = tokens.find_tokens(bot_id)
        if not toks:
            step(r, "token", "done", "لم يُعثر على توكن في الملفات (تخطّي)")
            log(bot_id, "لم يُعثر على توكن في الملفات — سيتابع التشغيل", "warn")
            r.token = {}
        else:
            res = await asyncio.to_thread(tokens.check, toks[0])
            r.token = res
            if res["ok"]:
                step(r, "token", "done", f"صالح · @{res['username']}")
                log(bot_id, f"✓ التوكن صالح: @{res['username']}", "ok")
            elif res.get("network"):
                step(r, "token", "done", "تعذّر التحقق (شبكة) — سيتابع")
                log(bot_id, res["error"], "warn")
            else:
                return fail(r, "token", res["error"], "غيّر التوكن في الكود أو ملف .env من BotFather.")
        # 3) المكاتب (فقط إن وُجد requirements.txt)
        if rq:
            sig = hashlib.sha256("\n".join(rq).encode()).hexdigest()
            sigf = bot_dir(bot_id) / "venv" / ".req.sha"
            if sigf.exists() and sigf.read_text() == sig and (bot_dir(bot_id) / "venv" / "bin" / "python").exists():
                step(r, "libs", "done", f"{len(rq)} مكتبات مثبّتة مسبقاً (دون تغيير)")
                log(bot_id, "✓ المكاتب مثبّتة ولم تتغير", "ok")
            else:
                step(r, "libs", "run", "إنشاء البيئة المعزولة…")
                r.lib_total, r.lib_done = len(rq), 0
                if not (bot_dir(bot_id) / "venv" / "bin" / "python").exists():
                    log(bot_id, "$ python -m venv venv", "cmd")
                    if await _run_stream(bot_id, [sys.executable, "-m", "venv", "venv"], bot_dir(bot_id)) != 0:
                        return fail(r, "libs", "فشل إنشاء البيئة المعزولة (venv)", "ثبّت python3-venv على السيرفر.")
                log(bot_id, "$ pip install -r requirements.txt", "cmd")
                seen: list[str] = []

                def on_line(ln: str) -> None:
                    m = re.match(r"(?:Collecting|Requirement already satisfied:)\s+([A-Za-z0-9_.\-]+)", ln)
                    if m and m.group(1).lower() not in seen:
                        seen.append(m.group(1).lower())
                        r.lib_done = min(len(seen), max(r.lib_total, len(seen)))
                        step(r, "libs", "run", f"المكتبة {min(r.lib_done, r.lib_total)} من {r.lib_total} · {m.group(1)}")
                    seen_lines.append(ln)
                seen_lines: list[str] = []
                rc = await _run_stream(bot_id, [venv_py(bot_id), "-m", "pip", "install", "-r", "requirements.txt", "--disable-pip-version-check", "--no-input"], base, on_line)
                if rc != 0:
                    msg, hint, fix = analyze_failure(bot_id, seen_lines[-25:])
                    return fail(r, "libs", msg, hint, fix)
                sigf.write_text(sig)
                step(r, "libs", "done", f"{len(rq)} مكتبات ثُبّتت بنجاح")
                log(bot_id, f"✓ تم تثبيت {len(rq)} مكتبات", "ok")
        else:
            # لا مكاتب للتثبيت، لكن نعطي البوت بيئة معزولة فارغة حتى لا يرى مكتبات السيرفر
            if not (bot_dir(bot_id) / "venv" / "bin" / "python").exists():
                log(bot_id, "$ python -m venv venv", "cmd")
                if await _run_stream(bot_id, [sys.executable, "-m", "venv", "venv"], bot_dir(bot_id)) != 0:
                    return fail(r, "libs", "فشل إنشاء البيئة المعزولة (venv)", "ثبّت python3-venv على السيرفر.")
            step(r, "libs", "done", "لا يوجد requirements.txt — لا حاجة لتثبيت مكاتب")
        # 4) التشغيل (+ تبديل سريع عند التحديث المباشر)
        gap = await _swap_process(bot_id, hot)
        if gap is not None and hot:
            store.event("hot_update", bot_id, f"تحديث مباشر، توقف {gap:.1f} ثانية", gap)
            log(bot_id, f"⚡ تم التحديث المباشر — الانقطاع {gap:.1f} ثانية (رسائل تيليجرام لا تضيع)", "warn")
        # 5) الاتصال
        await _connect_check(bot_id)
    except Exception as e:  # noqa: BLE001
        fail(r, "start", f"خطأ داخلي: {e}")
    finally:
        if hot and r.proc and r.proc.returncode is None and r.state == "error":
            r.state = "running"            # فشل التحديث لكن النسخة القديمة ما زالت تعمل
        r.busy = False


async def _swap_process(bot_id: str, hot: bool) -> float | None:
    r = rt(bot_id)
    t0 = time.time()
    if r.proc and r.proc.returncode is None:
        await _terminate(r)
    step(r, "start", "run", "جارٍ تشغيل main.py…")
    r.state = "starting"
    await _spawn(bot_id)
    return time.time() - t0 if hot else None


async def _terminate(r: Rt) -> None:
    r.stopping = True
    p = r.proc
    if p and p.returncode is None:
        try:
            os.killpg(p.pid, signal.SIGTERM)
        except (ProcessLookupError, PermissionError):
            p.terminate()
        try:
            await asyncio.wait_for(p.wait(), 6)
        except asyncio.TimeoutError:
            try:
                os.killpg(p.pid, signal.SIGKILL)
            except (ProcessLookupError, PermissionError):
                p.kill()
            await p.wait()
    r.stopping = False


async def _spawn(bot_id: str) -> None:
    r = rt(bot_id)
    env = {k: v for k, v in os.environ.items() if not k.startswith("PYHOST_")}
    env["PYTHONUNBUFFERED"] = "1"
    py = venv_py(bot_id)
    log(bot_id, "$ python main.py", "cmd")
    r.proc = await asyncio.create_subprocess_exec(py, "-u", "main.py", cwd=str(code_dir(bot_id)), env=env, stdout=asyncio.subprocess.PIPE,
                                                  stderr=asyncio.subprocess.STDOUT, start_new_session=True)
    r.started_at = time.time()
    r.tail: list[str] = []
    asyncio.create_task(_pump(bot_id, r.proc))
    asyncio.create_task(_watch(bot_id, r.proc))


async def _pump(bot_id: str, proc) -> None:
    r = rt(bot_id)
    assert proc.stdout
    async for raw in proc.stdout:
        ln = raw.decode("utf-8", "replace").rstrip()
        if ln:
            r.tail = (getattr(r, "tail", []) + [ln])[-40:]
            k = "err" if re.search(r"Traceback|Error|ERROR|Exception", ln) else "info"
            log(bot_id, ln, k)


async def _connect_check(bot_id: str) -> None:
    r = rt(bot_id)
    step(r, "start", "done", f"العملية {r.proc.pid}")
    step(r, "connect", "run", "فحص الاتصال…")
    for _ in range(12):                      # ننتظر حتى 6 ثوانٍ لنتأكد أنه لم ينهار عند الإقلاع
        await asyncio.sleep(0.5)
        if r.proc.returncode is not None:
            break
    if r.proc.returncode is not None:
        msg, hint, fix = analyze_failure(bot_id, list(getattr(r, "tail", [])))
        step(r, "start", "fail", f"توقف بالرمز {r.proc.returncode}")
        return fail(r, "connect", msg, hint, fix)
    lat = ""
    if r.token.get("ok"):
        res = await asyncio.to_thread(tokens.check, (tokens.find_tokens(bot_id) or [""])[0])
        lat = f" · زمن الاستجابة {res.get('latency_ms', '—')}ms" if res.get("ok") else ""
    step(r, "connect", "done", "متصل" + lat)
    r.state = "running"
    log(bot_id, f"✅ البوت يعمل الآن بنجاح{lat}", "ok")


async def _watch(bot_id: str, proc) -> None:
    code = await proc.wait()
    r = rt(bot_id)
    if r.proc is not proc or r.stopping or r.busy:     # أثناء خط التشغيل الفحصُ يتولاه خط التشغيل نفسه
        return
    row = store.one("SELECT desired FROM bots WHERE id=?", (bot_id,))
    if not row or not row["desired"] or r.state == "error":
        if r.state == "running":
            r.state = "stopped"
        return
    last = next((l for l in reversed(getattr(r, "tail", [])) if l.strip()), "")
    now = time.time()
    r.crashes = [t for t in r.crashes if now - t < 120] + [now]
    log(bot_id, f"⚠ توقف البوت بالرمز {code} — {last[:120]}", "err")
    if len(r.crashes) > 5:
        store.q("UPDATE bots SET desired=0 WHERE id=?", (bot_id,))
        msg, hint, fix = analyze_failure(bot_id, list(getattr(r, "tail", [])))
        r.state, r.last_error, r.hint, r.fix = "error", "انهيار متكرر: " + msg, hint, fix
        store.event("bot_crash_loop", bot_id, msg)
        return
    delay = [1, 2, 5, 10, 30][min(len(r.crashes) - 1, 4)]
    store.q("UPDATE bots SET restarts=restarts+1 WHERE id=?", (bot_id,))
    store.event("bot_restart", bot_id, f"خرج بالرمز {code}: {last[:100]}", delay)
    r.state = "starting"
    log(bot_id, f"↻ إعادة تشغيل تلقائية بعد {delay} ث", "warn")
    await asyncio.sleep(delay)
    if r.proc is proc and not r.stopping:
        await _spawn(bot_id)
        asyncio.create_task(_connect_check(bot_id))


# ───────── واجهة التحكم ─────────
def start(bot_id: str) -> None:
    store.q("UPDATE bots SET desired=1 WHERE id=?", (bot_id,))
    r = rt(bot_id)
    if r.state in ("running",) and r.proc and r.proc.returncode is None:
        return
    r.state = "installing"          # فوراً، حتى لا يقرأ التطبيق حالة الخطأ القديمة
    reset_steps(r)
    r.task = asyncio.create_task(pipeline(bot_id))


async def stop(bot_id: str) -> None:
    store.q("UPDATE bots SET desired=0 WHERE id=?", (bot_id,))
    r = rt(bot_id)
    if r.task and not r.task.done():
        r.task.cancel()
    await _terminate(r)
    r.state = "stopped"
    r.busy = False
    reset_steps(r)
    log(bot_id, "■ تم إيقاف البوت", "warn")


async def restart(bot_id: str) -> None:
    await stop(bot_id)
    start(bot_id)


def hotupdate(bot_id: str) -> None:
    store.q("UPDATE bots SET desired=1 WHERE id=?", (bot_id,))
    r = rt(bot_id)
    running = bool(r.proc and r.proc.returncode is None)
    r.task = asyncio.create_task(pipeline(bot_id, hot=running))


def snapshot(bot_id: str) -> dict:
    r = rt(bot_id)
    alive = bool(r.proc and r.proc.returncode is None)
    mem = 0
    if alive:
        try:
            mem = psutil.Process(r.proc.pid).memory_info().rss
        except psutil.Error:
            pass
    row = store.one("SELECT * FROM bots WHERE id=?", (bot_id,))
    return {"state": r.state if r.state != "running" or alive else "stopped", "steps": r.steps, "pid": r.proc.pid if alive else None,
            "uptime": int(time.time() - r.started_at) if alive else 0, "mem": mem, "restarts": row["restarts"] if row else 0,
            "error": r.last_error, "hint": r.hint, "fix": r.fix, "lib": [r.lib_done, r.lib_total],
            "username": r.token.get("username") if r.token else None}


async def autostart_all() -> None:
    for b in store.rows("SELECT id FROM bots WHERE desired=1 AND autostart=1"):
        start(b["id"])
        await asyncio.sleep(1.0)
