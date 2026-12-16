#!/usr/bin/env bash
# تثبيت PyHost على Ubuntu/Debian (مثل Oracle Cloud المجاني). شغّله بـ: sudo bash install.sh
set -euo pipefail
[ "$(id -u)" = 0 ] || { echo "شغّله بصلاحية root: sudo bash install.sh"; exit 1; }
SRC="$(cd "$(dirname "$0")" && pwd)"
APP=/opt/pyhost
echo "▶ تثبيت الحزم..."
apt-get update -qq && apt-get install -y -qq python3 python3-venv python3-pip git ca-certificates >/dev/null
id pyhost &>/dev/null || useradd --system --create-home --home-dir /var/lib/pyhost --shell /usr/sbin/nologin pyhost
mkdir -p "$APP" && cp -r "$SRC/pyhost" "$SRC/requirements.txt" "$APP/"
python3 -m venv "$APP/venv"
"$APP/venv/bin/pip" install -q --upgrade pip && "$APP/venv/bin/pip" install -q -r "$APP/requirements.txt"
chown -R pyhost:pyhost "$APP"
read -rp "اسم المستخدم: " PUSER
read -rsp "كلمة السر (6 أحرف على الأقل): " PPASS; echo
sudo -u pyhost env PYHOST_HOME=/var/lib/pyhost/data PYHOST_USER="$PUSER" PYHOST_PASS="$PPASS" "$APP/venv/bin/python" -m pyhost setup
cat >/etc/systemd/system/pyhost.service <<UNIT
[Unit]
Description=PyHost - Telegram bots hosting
After=network-online.target
Wants=network-online.target
[Service]
User=pyhost
WorkingDirectory=$APP
Environment=PYHOST_HOME=/var/lib/pyhost/data
Environment=PYHOST_PORT=8787
ExecStart=$APP/venv/bin/python -m pyhost serve
Restart=always
RestartSec=2
KillMode=mixed
TimeoutStopSec=20
[Install]
WantedBy=multi-user.target
UNIT
systemctl daemon-reload && systemctl enable --now pyhost
sleep 2; curl -fs http://127.0.0.1:8787/api/ping && echo && echo "✅ PyHost يعمل على المنفذ 8787 ويعود تلقائياً بعد أي انطفاء."
echo "⚠ افتح المنفذ 8787 في جدار الحماية/Security List، وللحماية الكاملة استخدم HTTPS (Cloudflare Tunnel أو Caddy) — انظر README."
