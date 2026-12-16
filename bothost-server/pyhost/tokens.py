"""البحث عن توكنات تيليجرام في الكود والتحقق منها فعلياً عبر getMe"""
import json
import re
import time
import urllib.request

from . import config
from .files import code_dir

TOKEN_RE = re.compile(r"(?<![0-9A-Za-z_])(\d{8,11}:[A-Za-z0-9_-]{35})(?![A-Za-z0-9_-])")


def find_tokens(bot_id: str) -> list[str]:
    found: list[str] = []
    base = code_dir(bot_id)
    cands = [base / ".env", base / "main.py", base / "config.py", base / "settings.py"]
    cands += [p for p in sorted(base.glob("*.py")) if p not in cands][:15]
    for p in cands:
        try:
            if p.is_file() and p.stat().st_size < 3_000_000:
                for m in TOKEN_RE.findall(p.read_text(encoding="utf-8", errors="ignore")):
                    if m not in found:
                        found.append(m)
        except OSError:
            pass
    return found


def check(token: str) -> dict:
    """يعيد {ok, username, name, latency_ms, error}"""
    t0 = time.time()
    try:
        opener = urllib.request.build_opener(urllib.request.ProxyHandler({"https": config.PROXY, "http": config.PROXY}) if config.PROXY else urllib.request.ProxyHandler())
        with opener.open(f"https://api.telegram.org/bot{token}/getMe", timeout=15) as r:
            d = json.load(r)
        if d.get("ok"):
            return {"ok": True, "username": d["result"].get("username"), "name": d["result"].get("first_name"), "latency_ms": int((time.time() - t0) * 1000)}
        return {"ok": False, "error": d.get("description", "رفض تيليجرام التوكن")}
    except urllib.error.HTTPError as e:
        return {"ok": False, "error": "التوكن غير صالح أو ملغى" if e.code in (401, 404) else f"خطأ HTTP {e.code}"}
    except Exception as e:  # noqa: BLE001
        return {"ok": False, "error": f"تعذّر الاتصال بتيليجرام: {e}", "network": True}
