"""واجهة PyHost البرمجية (REST) — يستهلكها تطبيق الأندرويد"""
import asyncio
import json
import os
import re
import shutil
import time
import uuid
import urllib.request
from contextlib import asynccontextmanager

import psutil
from fastapi import Depends, FastAPI, Header, HTTPException, Request
from fastapi.responses import JSONResponse

from . import VERSION, auth, config, files, runner, store

BOOT = time.time()


def need_user(authorization: str = Header(default="")) -> str:
    u = auth.verify(authorization.removeprefix("Bearer ").strip())
    if not u:
        raise HTTPException(401, "غير مصرّح")
    return u


async def heartbeat() -> None:
    while True:
        store.kv_set("heartbeat", str(int(time.time())))
        await asyncio.sleep(15)


def startup_accounting() -> None:
    """يسجّل ما إذا كان السيرفر انقطع قبل هذا الإقلاع (انقطاع غير مخطط) أم أُعيد تشغيله عمداً"""
    hb = int(store.kv_get("heartbeat", "0") or 0)
    clean = store.kv_get("clean_stop", "0") == "1"
    now = int(time.time())
    if hb:
        gap = max(0, now - hb)
        if clean:
            store.event("server_restart", None, "إعادة تشغيل مخطط للسيرفر", gap)
        else:
            store.event("server_outage", None, "انقطاع غير متوقع (انطفاء الجهاز أو الكهرباء أو الشبكة)", gap)
    else:
        store.event("server_first_start", None, "أول تشغيل للسيرفر", 0)
    store.kv_set("clean_stop", "0")
    store.kv_set("boot_ts", str(now))


@asynccontextmanager
async def lifespan(app: FastAPI):
    config.ensure_dirs()
    store.db()
    startup_accounting()
    hb = asyncio.create_task(heartbeat())
    asyncio.create_task(runner.autostart_all())
    yield
    hb.cancel()
    for b in store.rows("SELECT id FROM bots"):
        r = runner.rt(b["id"])
        if r.proc and r.proc.returncode is None:
            await runner._terminate(r)         # إيقاف نظيف؛ desired يبقى 1 فيعود تلقائياً
    store.kv_set("clean_stop", "1")
    store.kv_set("heartbeat", str(int(time.time())))


app = FastAPI(title="PyHost", version=VERSION, lifespan=lifespan)


@app.exception_handler(files.FileError)
async def file_err(_: Request, e: files.FileError):
    return JSONResponse({"error": str(e)}, status_code=400)


def bot_or_404(bot_id: str):
    row = store.one("SELECT * FROM bots WHERE id=?", (bot_id,))
    if not row:
        raise HTTPException(404, "البوت غير موجود")
    return row


@app.get("/api/ping")
def ping():
    return {"ok": True, "app": "PyHost", "version": VERSION}


@app.post("/api/login")
async def login(request: Request):
    body = await request.json()
    tok = auth.login(str(body.get("username", "")), str(body.get("password", "")), request.client.host if request.client else "")
    if not tok:
        raise HTTPException(401, "اسم المستخدم أو كلمة السر غير صحيحة")
    return {"token": tok, "username": body["username"]}


def bot_view(row) -> dict:
    d = runner.snapshot(row["id"])
    return {"id": row["id"], "name": row["name"], **d}


def server_stats() -> dict:
    vm, du = psutil.virtual_memory(), shutil.disk_usage(config.HOME)
    boot_ts = int(store.kv_get("boot_ts", str(int(BOOT))))
    day = 86400
    since = int(time.time()) - 30 * day
    ev = store.rows("SELECT * FROM events WHERE ts>=? ORDER BY ts DESC", (since,))
    outages = [e for e in ev if e["kind"] == "server_outage"]
    restarts = [e for e in ev if e["kind"] == "bot_restart"]
    strip = []
    for i in range(29, -1, -1):
        a = int(time.time()) - (i + 1) * day
        b = a + day
        lvl = 0
        for e in ev:
            if a <= e["ts"] < b:
                if e["kind"] == "server_outage":
                    lvl = 2
                elif e["kind"] in ("bot_restart", "bot_crash_loop") and lvl < 1:
                    lvl = 1
        strip.append(lvl)
    down = sum((e["seconds"] or 0) for e in outages)
    last = next((e for e in ev if e["kind"] in ("server_outage", "bot_restart", "server_restart", "bot_crash_loop", "hot_update")), None)
    return {"uptime": int(time.time() - boot_ts), "boot_ts": boot_ts, "outages": len(outages), "auto_restarts": len(restarts),
            "longest_outage": int(max([e["seconds"] or 0 for e in outages], default=0)),
            "availability": round(100 * (1 - down / (30 * day)), 2), "strip": strip,
            "last_event": {"ts": last["ts"], "kind": last["kind"], "detail": last["detail"], "seconds": last["seconds"]} if last else None,
            "cpu": psutil.cpu_percent(interval=None), "ram": vm.percent, "ram_used": vm.used, "ram_total": vm.total,
            "disk": round(100 * du.used / du.total, 1), "disk_used": du.used, "disk_total": du.total, "version": VERSION}


@app.get("/api/overview")
def overview(_: str = Depends(need_user)):
    return {"server": server_stats(), "bots": [bot_view(b) for b in store.rows("SELECT * FROM bots ORDER BY created")]}


@app.get("/api/events")
def events(_: str = Depends(need_user)):
    return [dict(e) for e in store.rows("SELECT * FROM events ORDER BY ts DESC LIMIT 60")]


NAME_RE = re.compile(r"^[\w\-\. ]{1,40}$", re.U)


@app.post("/api/bots")
async def create_bot(request: Request, _: str = Depends(need_user)):
    name = str((await request.json()).get("name", "")).strip()
    if not NAME_RE.match(name):
        raise HTTPException(400, "اسم غير صالح (حروف وأرقام ونقطة وشرطة فقط)")
    bid = uuid.uuid4().hex[:10]
    files.code_dir(bid).mkdir(parents=True, exist_ok=True)
    store.q("INSERT INTO bots(id,name,created) VALUES(?,?,?)", (bid, name, int(time.time())))
    return bot_view(store.one("SELECT * FROM bots WHERE id=?", (bid,)))


@app.get("/api/bots/{bid}")
def get_bot(bid: str, _: str = Depends(need_user)):
    return bot_view(bot_or_404(bid))


@app.delete("/api/bots/{bid}")
async def delete_bot(bid: str, _: str = Depends(need_user)):
    bot_or_404(bid)
    await runner.stop(bid)
    shutil.rmtree(files.bot_dir(bid), ignore_errors=True)
    store.q("DELETE FROM bots WHERE id=?", (bid,))
    runner.RT.pop(bid, None)
    return {"ok": True}


@app.post("/api/bots/{bid}/fix")
async def auto_fix(bid: str, _: str = Depends(need_user)):
    bot_or_404(bid)
    fx = runner.rt(bid).fix
    if not fx:
        raise HTTPException(400, "لا يوجد إصلاح تلقائي لهذا الخطأ")
    p = files.code_dir(bid) / "requirements.txt"
    lines = p.read_text(encoding="utf-8").splitlines() if p.exists() else []
    if fx["type"] == "add_requirement":
        if not any(l.strip().lower().startswith(fx["package"].lower()) for l in lines):
            lines.append(fx["package"])
    elif fx["type"] == "rename_requirement":
        lines = [fx["new"] if l.strip() == fx["old"] else l for l in lines]
    p.write_text("\n".join(lines) + "\n", encoding="utf-8")
    runner.log(bid, f"🛠 تم الإصلاح التلقائي: {fx}", "warn")
    runner.start(bid)
    return {"ok": True, "fix": fx}


@app.get("/api/bots/{bid}/logs")
def get_logs(bid: str, since: int = 0, _: str = Depends(need_user)):
    bot_or_404(bid)
    lines, nxt = runner.read_log(bid, since)
    return {"lines": lines, "next": nxt, **runner.snapshot(bid)}


@app.get("/api/bots/{bid}/files")
def list_files(bid: str, path: str = "", _: str = Depends(need_user)):
    bot_or_404(bid)
    return {"path": path, "items": files.listing(bid, path)}


@app.get("/api/bots/{bid}/file")
def read_file(bid: str, path: str, _: str = Depends(need_user)):
    bot_or_404(bid)
    return {"path": path, "content": files.read_text(bid, path)}


@app.put("/api/bots/{bid}/file")
async def write_file(bid: str, request: Request, _: str = Depends(need_user)):
    bot_or_404(bid)
    b = await request.json()
    files.write_text(bid, str(b["path"]), str(b["content"]))
    if b.get("hot"):
        runner.hotupdate(bid)
    return {"ok": True}


@app.post("/api/bots/{bid}/mkdir")
async def make_dir(bid: str, request: Request, _: str = Depends(need_user)):
    bot_or_404(bid)
    files.mkdir(bid, str((await request.json())["path"]))
    return {"ok": True}


@app.delete("/api/bots/{bid}/file")
def del_file(bid: str, path: str, _: str = Depends(need_user)):
    bot_or_404(bid)
    files.delete(bid, path)
    return {"ok": True}


@app.post("/api/bots/{bid}/rename")
async def ren_file(bid: str, request: Request, _: str = Depends(need_user)):
    bot_or_404(bid)
    b = await request.json()
    files.rename(bid, str(b["path"]), str(b["to"]))
    return {"ok": True}


@app.put("/api/bots/{bid}/upload")
async def upload(bid: str, request: Request, name: str, path: str = "", extract: int = 0, _: str = Depends(need_user)):
    bot_or_404(bid)
    data = await request.body()
    if len(data) > config.MAX_UPLOAD:
        raise HTTPException(413, "الملف أكبر من الحد المسموح")
    return {"ok": True, **files.save_upload(bid, path, name, data, bool(extract))}


# ───────── التحديثات عن بُعد ─────────
def _manifest() -> dict:
    if not config.UPDATE_URL:
        return {}
    with urllib.request.urlopen(config.UPDATE_URL, timeout=15) as r:
        return json.load(r)


def _newer(a: str, b: str) -> bool:
    f = lambda v: tuple(int(x) for x in re.findall(r"\d+", v)[:3])  # noqa: E731
    return f(a) > f(b)


@app.post("/api/bots/{bid}/{action}")
async def control(bid: str, action: str, _: str = Depends(need_user)):
    bot_or_404(bid)
    if action == "start":
        runner.start(bid)
    elif action == "stop":
        await runner.stop(bid)
    elif action == "restart":
        await runner.restart(bid)
    elif action == "hotupdate":
        runner.hotupdate(bid)
    else:
        raise HTTPException(404, "إجراء غير معروف")
    return {"ok": True}


@app.get("/api/update/check")
def update_check(_: str = Depends(need_user)):
    if not config.UPDATE_URL:
        return {"current": VERSION, "available": False, "configured": False}
    try:
        m = _manifest()
    except Exception as e:  # noqa: BLE001
        raise HTTPException(502, f"تعذّر الاتصال بخادم التحديثات: {e}")
    return {"current": VERSION, "latest": m.get("version"), "available": _newer(m.get("version", "0"), VERSION), "configured": True,
            "notes": m.get("notes", ""), "size": m.get("size"), "apk": m.get("apk_url")}


@app.post("/api/update/apply")
async def update_apply(_: str = Depends(need_user)):
    m = _manifest()
    if not _newer(m.get("version", "0"), VERSION):
        return {"ok": True, "updated": False}
    import hashlib, zipfile, io
    data = urllib.request.urlopen(m["server_url"], timeout=60).read()
    if m.get("sha256") and hashlib.sha256(data).hexdigest() != m["sha256"]:
        raise HTTPException(400, "فشل التحقق من سلامة ملف التحديث (sha256)")
    pkg = os.path.dirname(os.path.abspath(__file__))
    z = zipfile.ZipFile(io.BytesIO(data))
    for i in z.infolist():
        if i.filename.startswith("pyhost/") and i.filename.endswith(".py") and ".." not in i.filename:
            dest = os.path.join(os.path.dirname(pkg), i.filename)
            with z.open(i) as s, open(dest, "wb") as o:
                o.write(s.read())
    store.event("server_update", None, f"تحديث إلى {m['version']}")
    store.kv_set("clean_stop", "1")
    asyncio.get_event_loop().call_later(1.5, lambda: os._exit(0))     # يعيده systemd تلقائياً
    return {"ok": True, "updated": True, "version": m["version"]}
