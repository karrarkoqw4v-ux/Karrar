"""اختبار شامل حقيقي للسيرفر: يشغّل uvicorn فعلياً ويمرّ بكل الخطوات (بدون أي محاكاة)"""
import io, json, os, subprocess, sys, tempfile, time, zipfile
import httpx

PORT = 18787
home = tempfile.mkdtemp(prefix="pyhost_t_")
env = {**os.environ, "PYHOST_HOME": home, "PYHOST_PORT": str(PORT), "PYHOST_HOST": "127.0.0.1", "PYHOST_USER": "tester", "PYHOST_PASS": "test-pass-123"}
env.pop("HTTPS_PROXY", None) if False else None
subprocess.run([sys.executable, "-m", "pyhost", "setup"], env=env, check=True, capture_output=True)
srv = subprocess.Popen([sys.executable, "-m", "pyhost", "serve"], env=env, stdout=open(home + "/srv.log", "w"), stderr=subprocess.STDOUT)
B = f"http://127.0.0.1:{PORT}"
c = httpx.Client(base_url=B, timeout=30, trust_env=False)
ok = lambda cond, msg: print(("PASS " if cond else "FAIL ") + msg) or (cond or sys.exit(1))
try:
    for _ in range(50):
        try: c.get("/api/ping"); break
        except Exception: time.sleep(0.2)
    ok(c.get("/api/ping").json()["ok"], "ping")
    ok(c.post("/api/login", json={"username": "tester", "password": "bad"}).status_code == 401, "كلمة سر خاطئة تُرفض")
    tok = c.post("/api/login", json={"username": "tester", "password": "test-pass-123"}).json()["token"]
    h = {"Authorization": "Bearer " + tok}
    ok(c.get("/api/overview").status_code == 401, "بدون توكن مرفوض")
    ov = c.get("/api/overview", headers=h).json(); ok("server" in ov and ov["server"]["outages"] == 0, "overview")
    bot = c.post("/api/bots", headers=h, json={"name": "t-bot"}).json(); bid = bot["id"]
    ok(c.post("/api/bots", headers=h, json={"name": "../x"}).status_code == 400, "اسم بوت خبيث مرفوض")

    # ZIP داخل مجلد واحد + ملف خبيث (zip-slip)
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        z.writestr("proj/main.py", "import time\nprint('hello from bot', flush=True)\nwhile True:\n    time.sleep(1)\n")
        z.writestr("proj/requirements.txt", "six\n")
        z.writestr("proj/sub/data.txt", "x")
    r = c.put(f"/api/bots/{bid}/upload", params={"name": "p.zip", "extract": 1}, content=buf.getvalue(), headers=h).json()
    ok(r["files"] == 3 and r["stripped"] == "proj", f"ZIP فُكّ وسُحب للمجلد الرئيسي {r}")
    evil = io.BytesIO()
    with zipfile.ZipFile(evil, "w") as z: z.writestr("../../evil.txt", "x")
    ok(c.put(f"/api/bots/{bid}/upload", params={"name": "e.zip", "extract": 1}, content=evil.getvalue(), headers=h).status_code == 400, "zip-slip مرفوض")
    names = [i["name"] for i in c.get(f"/api/bots/{bid}/files", headers=h).json()["items"]]
    ok({"main.py", "requirements.txt", "sub"} <= set(names), f"الملفات {names}")
    ok(c.get(f"/api/bots/{bid}/file", params={"path": "../../etc/passwd"}, headers=h).status_code == 400, "تسلل المسارات مرفوض")

    def wait_state(want, t=120):
        end = time.time() + t
        while time.time() < end:
            s = c.get(f"/api/bots/{bid}/logs", headers=h).json()
            if s["state"] in want: return s
            time.sleep(1)
        return s
    c.post(f"/api/bots/{bid}/start", headers=h)
    s = wait_state({"running", "error"})
    ok(s["state"] == "running", f"البوت يعمل بعد تثبيت المكاتب فعلياً: {[x['state'] for x in s['steps']]}")
    ok(s["pid"] and "venv" in str(os.listdir(f"{home}/bots/{bid}")), "venv حقيقي")
    txt = "\n".join(l["x"] for l in c.get(f"/api/bots/{bid}/logs", headers=h).json()["lines"])
    ok("Collecting six" in txt or "already satisfied" in txt, "سجل pip حقيقي")
    ok("hello from bot" in txt, "مخرجات البوت في السجل")
    pid1 = s["pid"]

    # تحديث مباشر
    c.put(f"/api/bots/{bid}/file", headers=h, json={"path": "main.py", "content": "import time\nprint('v2 live', flush=True)\nwhile True:\n    time.sleep(1)\n", "hot": True})
    time.sleep(2); s = wait_state({"running", "error"})
    txt = "\n".join(l["x"] for l in c.get(f"/api/bots/{bid}/logs", params={"since": 0}, headers=h).json()["lines"])
    ok(s["state"] == "running" and s["pid"] != pid1 and "v2 live" in txt and "تم التحديث المباشر" in txt, "تحديث مباشر: عملية جديدة والكود الجديد يعمل")

    # انهيار + إعادة تشغيل تلقائي
    os.kill(s["pid"], 9); time.sleep(5)
    s2 = c.get(f"/api/bots/{bid}", headers=h).json()
    ok(s2["restarts"] >= 1, f"إعادة تشغيل تلقائي بعد القتل (restarts={s2['restarts']})")
    ev = c.get("/api/events", headers=h).json()
    ok(any(e["kind"] == "bot_restart" for e in ev), "سُجّل الحدث مع السبب")

    # مكتبة ناقصة → خطأ → إصلاح تلقائي
    bot2 = c.post("/api/bots", headers=h, json={"name": "broken"}).json(); b2 = bot2["id"]
    c.put(f"/api/bots/{b2}/file", headers=h, json={"path": "main.py", "content": "import tabulate\nprint('ok tabulate')\nimport time\nwhile True: time.sleep(1)\n"})
    c.post(f"/api/bots/{b2}/start", headers=h)
    end = time.time() + 60
    while time.time() < end:
        s = c.get(f"/api/bots/{b2}", headers=h).json()
        if s["state"] == "error": break
        time.sleep(1)
    ok(s["state"] == "error" and "tabulate" in s["error"] and s["fix"], f"خطأ ModuleNotFound مُكتشف مع حل: {s['error']} | {s['hint']}")
    c.post(f"/api/bots/{b2}/fix", headers=h)
    end = time.time() + 120
    while time.time() < end:
        s = c.get(f"/api/bots/{b2}", headers=h).json()
        if s["state"] in ("running", "error"): break
        time.sleep(1)
    ok(s["state"] == "running", "الإصلاح التلقائي ثبّت tabulate وشغّل البوت")

    # توكن مزيف يُرفض فعلياً من تيليجرام
    bot3 = c.post("/api/bots", headers=h, json={"name": "badtoken"}).json(); b3 = bot3["id"]
    c.put(f"/api/bots/{b3}/file", headers=h, json={"path": "main.py", "content": "TOKEN='1234567890:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA'\nprint(1)\n"})
    c.post(f"/api/bots/{b3}/start", headers=h); time.sleep(8)
    s = c.get(f"/api/bots/{b3}", headers=h).json()
    ok(s["state"] == "error" and s["steps"][1]["state"] == "fail", f"التوكن المزيف مرفوض: {s['steps'][1]['detail']}")

    # إيقاف
    c.post(f"/api/bots/{bid}/stop", headers=h); time.sleep(1)
    ok(c.get(f"/api/bots/{bid}", headers=h).json()["state"] == "stopped", "إيقاف")
    print("ALL PASSED")
finally:
    srv.terminate()
    try: srv.wait(10)
    except Exception: srv.kill()
    print(open(home + "/srv.log").read()[-600:])
