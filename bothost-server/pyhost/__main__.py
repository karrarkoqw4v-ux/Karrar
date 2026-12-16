import getpass
import os
import sys

from . import auth, config, store


def main() -> None:
    cmd = sys.argv[1] if len(sys.argv) > 1 else "serve"
    config.ensure_dirs()
    if cmd == "setup":
        user = os.getenv("PYHOST_USER") or input("اسم المستخدم: ").strip()
        pw = os.getenv("PYHOST_PASS") or getpass.getpass("كلمة السر: ")
        if len(pw) < 6:
            sys.exit("كلمة السر قصيرة جداً (6 أحرف على الأقل)")
        auth.set_account(user, pw)
        print("تم إنشاء الحساب:", user)
    elif cmd == "serve":
        import uvicorn
        if not auth.has_account():
            sys.exit("لا يوجد حساب. شغّل أولاً: python -m pyhost setup")
        uvicorn.run("pyhost.app:app", host=os.getenv("PYHOST_HOST", "0.0.0.0"), port=int(os.getenv("PYHOST_PORT", "8787")), log_level="info")
    else:
        sys.exit("الأوامر: setup | serve")


main()
