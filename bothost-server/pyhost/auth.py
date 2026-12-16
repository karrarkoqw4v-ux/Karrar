"""الحساب: كلمة السر مشفّرة (PBKDF2) والجلسات رموز موقّعة HMAC — لا تُخزَّن كلمة السر نصاً أبداً"""
import base64
import hashlib
import hmac
import json
import os
import secrets
import time

from . import config, store

_fails: dict[str, list[float]] = {}


def _secret() -> bytes:
    config.ensure_dirs()
    if not config.SECRET_FILE.exists():
        config.SECRET_FILE.write_bytes(secrets.token_bytes(32))
        os.chmod(config.SECRET_FILE, 0o600)
    return config.SECRET_FILE.read_bytes()


def _hash(pw: str, salt: bytes) -> bytes:
    return hashlib.pbkdf2_hmac("sha256", pw.encode(), salt, 240_000)


def set_account(username: str, password: str) -> None:
    salt = secrets.token_bytes(16)
    store.q("INSERT INTO account(id,username,salt,hash) VALUES(1,?,?,?) ON CONFLICT(id) DO UPDATE SET username=excluded.username,salt=excluded.salt,hash=excluded.hash",
            (username, salt, _hash(password, salt)))


def has_account() -> bool:
    return store.one("SELECT 1 FROM account WHERE id=1") is not None


def login(username: str, password: str, ip: str = "") -> str | None:
    now = time.time()
    f = [t for t in _fails.get(ip, []) if now - t < 60]
    if len(f) >= 5:
        return None
    r = store.one("SELECT * FROM account WHERE id=1")
    ok = bool(r) and hmac.compare_digest(r["username"], username) and hmac.compare_digest(r["hash"], _hash(password, r["salt"]))
    if not ok:
        f.append(now); _fails[ip] = f
        return None
    return make_token(username)


def make_token(user: str) -> str:
    body = base64.urlsafe_b64encode(json.dumps({"u": user, "exp": int(time.time()) + config.TOKEN_TTL}).encode()).decode().rstrip("=")
    sig = hmac.new(_secret(), body.encode(), hashlib.sha256).hexdigest()
    return f"{body}.{sig}"


def verify(token: str) -> str | None:
    try:
        body, sig = token.split(".", 1)
        if not hmac.compare_digest(sig, hmac.new(_secret(), body.encode(), hashlib.sha256).hexdigest()):
            return None
        d = json.loads(base64.urlsafe_b64decode(body + "=" * (-len(body) % 4)))
        return d["u"] if d["exp"] > time.time() else None
    except Exception:  # noqa: BLE001
        return None
