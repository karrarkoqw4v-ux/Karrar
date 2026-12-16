"""قاعدة بيانات SQLite: الحساب والبوتات وسجل الأحداث (الانقطاع/إعادة التشغيل)"""
import sqlite3
import threading
import time

from .config import DB_PATH

_lock = threading.Lock()
_db: sqlite3.Connection | None = None


def db() -> sqlite3.Connection:
    global _db
    if _db is None:
        _db = sqlite3.connect(str(DB_PATH), check_same_thread=False)
        _db.row_factory = sqlite3.Row
        _db.executescript("""
        CREATE TABLE IF NOT EXISTS account(id INTEGER PRIMARY KEY CHECK(id=1), username TEXT, salt BLOB, hash BLOB);
        CREATE TABLE IF NOT EXISTS bots(id TEXT PRIMARY KEY, name TEXT NOT NULL, desired INTEGER NOT NULL DEFAULT 0,
            autostart INTEGER NOT NULL DEFAULT 1, created INTEGER NOT NULL, restarts INTEGER NOT NULL DEFAULT 0);
        CREATE TABLE IF NOT EXISTS events(id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, kind TEXT NOT NULL,
            bot_id TEXT, detail TEXT, seconds REAL);
        CREATE TABLE IF NOT EXISTS kv(k TEXT PRIMARY KEY, v TEXT);
        """)
        _db.commit()
    return _db


def q(sql: str, args: tuple = ()):
    with _lock:
        cur = db().execute(sql, args)
        db().commit()
        return cur


def rows(sql: str, args: tuple = ()):
    with _lock:
        return db().execute(sql, args).fetchall()


def one(sql: str, args: tuple = ()):
    with _lock:
        return db().execute(sql, args).fetchone()


def event(kind: str, bot_id: str | None = None, detail: str = "", seconds: float | None = None) -> None:
    q("INSERT INTO events(ts,kind,bot_id,detail,seconds) VALUES(?,?,?,?,?)", (int(time.time()), kind, bot_id, detail, seconds))


def kv_get(k: str, default: str = "") -> str:
    r = one("SELECT v FROM kv WHERE k=?", (k,))
    return r["v"] if r else default


def kv_set(k: str, v: str) -> None:
    q("INSERT INTO kv(k,v) VALUES(?,?) ON CONFLICT(k) DO UPDATE SET v=excluded.v", (k, v))
