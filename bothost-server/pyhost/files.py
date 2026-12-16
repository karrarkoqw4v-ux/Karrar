"""إدارة ملفات البوت بأمان: منع الخروج من مجلد البوت، وفك ZIP بدون ثغرات (zip-slip)"""
import io
import os
import shutil
import stat
import zipfile
from pathlib import Path

from . import config


class FileError(Exception):
    pass


def bot_dir(bot_id: str) -> Path:
    return config.BOTS / bot_id


def code_dir(bot_id: str) -> Path:
    return bot_dir(bot_id) / "code"


def safe(bot_id: str, rel: str) -> Path:
    base = code_dir(bot_id).resolve()
    p = (base / (rel or "").lstrip("/")).resolve()
    if p != base and base not in p.parents:
        raise FileError("مسار غير مسموح")
    return p


def listing(bot_id: str, rel: str = "") -> list[dict]:
    d = safe(bot_id, rel)
    if not d.is_dir():
        raise FileError("المجلد غير موجود")
    out = []
    for e in sorted(d.iterdir(), key=lambda x: (not x.is_dir(), x.name.lower())):
        if e.name in ("__pycache__",):
            continue
        st = e.stat()
        out.append({"name": e.name, "dir": e.is_dir(), "size": 0 if e.is_dir() else st.st_size, "mtime": int(st.st_mtime),
                    "children": len(list(e.iterdir())) if e.is_dir() else 0,
                    "secret": e.name == ".env", "main": e.name == "main.py" and not rel.strip("/")})
    return out


def read_text(bot_id: str, rel: str) -> str:
    p = safe(bot_id, rel)
    if not p.is_file():
        raise FileError("الملف غير موجود")
    if p.stat().st_size > config.TEXT_LIMIT:
        raise FileError("الملف كبير جداً للتحرير")
    return p.read_text(encoding="utf-8", errors="replace")


def write_text(bot_id: str, rel: str, content: str) -> None:
    p = safe(bot_id, rel)
    if p.is_dir():
        raise FileError("هذا مجلد")
    p.parent.mkdir(parents=True, exist_ok=True)
    tmp = p.with_name(p.name + ".tmp~")
    tmp.write_text(content, encoding="utf-8")
    os.replace(tmp, p)            # كتابة ذرّية: لا يتلف الملف إذا انقطع الاتصال


def mkdir(bot_id: str, rel: str) -> None:
    safe(bot_id, rel).mkdir(parents=True, exist_ok=True)


def delete(bot_id: str, rel: str) -> None:
    p = safe(bot_id, rel)
    if p == code_dir(bot_id).resolve():
        raise FileError("لا يمكن حذف المجلد الرئيسي")
    if p.is_dir():
        shutil.rmtree(p)
    elif p.exists():
        p.unlink()


def rename(bot_id: str, rel: str, new_rel: str) -> None:
    a, b = safe(bot_id, rel), safe(bot_id, new_rel)
    b.parent.mkdir(parents=True, exist_ok=True)
    a.rename(b)


def save_upload(bot_id: str, rel_dir: str, name: str, data: bytes, extract: bool) -> dict:
    name = os.path.basename(name.replace("\\", "/"))
    if not name:
        raise FileError("اسم الملف فارغ")
    if extract:
        return extract_zip(bot_id, rel_dir, data)
    p = safe(bot_id, (rel_dir.strip("/") + "/" + name).strip("/"))
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_bytes(data)
    return {"files": 1}


def extract_zip(bot_id: str, rel_dir: str, data: bytes) -> dict:
    """يفك الـZIP ويسحب كل المحتوى إلى المجلد الرئيسي؛ إن كان كل شيء داخل مجلد واحد يُرفع للأعلى"""
    base = safe(bot_id, rel_dir)
    base.mkdir(parents=True, exist_ok=True)
    try:
        z = zipfile.ZipFile(io.BytesIO(data))
    except zipfile.BadZipFile:
        raise FileError("الملف المضغوط تالف أو ليس ZIP")
    infos = [i for i in z.infolist() if not i.filename.startswith("__MACOSX/") and not i.filename.endswith(".DS_Store")]
    if len(infos) > config.MAX_FILES:
        raise FileError("عدد الملفات كبير جداً")
    if sum(i.file_size for i in infos) > config.MAX_UNZIPPED:
        raise FileError("حجم الملفات بعد الفك كبير جداً")
    tops = {i.filename.split("/")[0] for i in infos if i.filename.strip("/")}
    strip = ""
    if len(tops) == 1:
        only = next(iter(tops))
        if all(i.filename.startswith(only + "/") for i in infos):
            strip = only + "/"
    n = 0
    for i in infos:
        name = i.filename[len(strip):] if strip and i.filename.startswith(strip) else i.filename
        if not name:
            continue
        if name.endswith("/"):
            d = (base / name).resolve()
            if base.resolve() in d.parents:
                d.mkdir(parents=True, exist_ok=True)
            continue
        if stat.S_ISLNK(i.external_attr >> 16):
            continue                                  # تجاهل الروابط الرمزية
        dest = (base / name).resolve()
        if base.resolve() != dest and base.resolve() not in dest.parents:
            raise FileError("الملف المضغوط يحتوي مساراً غير آمن")
        dest.parent.mkdir(parents=True, exist_ok=True)
        with z.open(i) as src, open(dest, "wb") as out:
            shutil.copyfileobj(src, out)
        n += 1
    return {"files": n, "stripped": strip.rstrip("/")}
