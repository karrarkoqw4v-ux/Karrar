import os
from pathlib import Path

HOME = Path(os.getenv("PYHOST_HOME", str(Path.home() / ".pyhost")))
BOTS = HOME / "bots"
DB_PATH = HOME / "pyhost.db"
SECRET_FILE = HOME / "secret.key"
UPDATE_URL = os.getenv("PYHOST_UPDATE_URL", "").strip()      # رابط manifest.json للتحديثات عن بعد
PROXY = os.getenv("PYHOST_PROXY", "").strip() or None         # وسيط اختياري للاتصال بتيليجرام
MAX_UPLOAD = 300 * 1024 * 1024
MAX_UNZIPPED = 800 * 1024 * 1024
MAX_FILES = 20000
TEXT_LIMIT = 2 * 1024 * 1024
TOKEN_TTL = 30 * 24 * 3600


def ensure_dirs() -> None:
    HOME.mkdir(parents=True, exist_ok=True)
    BOTS.mkdir(parents=True, exist_ok=True)
    try:
        os.chmod(HOME, 0o700)
    except OSError:
        pass
