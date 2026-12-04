#!/usr/bin/env bash
set -euo pipefail
umask 077

app_root="$HOME/twinstudy"
release_name="$1"
archive_path="$2"
release_dir="$app_root/releases/$release_name"
if [ -L "$app_root/current" ] && [ ! -e "$app_root/current" ]; then
  rm -f "$app_root/current"
fi
previous_release=""
if [ -e "$app_root/current" ]; then
  resolved="$(readlink -f "$app_root/current" 2>/dev/null || true)"
  if [ -n "$resolved" ] && [ "$resolved" != "$app_root/current" ] && [ -d "$resolved" ]; then
    previous_release="$resolved"
  fi
fi
damo_vhost="/etc/nginx/sites-available/damo"
snippet_dest="/etc/nginx/snippets/twinstudy-location.conf"

deploy_committed=0
nginx_changed=0
snippet_existed=0

rollback() {
  code=$?
  rm -f "$archive_path"
  if [ "$code" -ne 0 ] && [ "$deploy_committed" -eq 0 ]; then
    echo "Release checks failed (exit=$code); rolling back TwinStudy changes." >&2
    if [ "$nginx_changed" -eq 1 ]; then
      if [ -f "$release_dir/.previous-damo-nginx" ]; then
        sudo -n cp "$release_dir/.previous-damo-nginx" "$damo_vhost" || true
      fi
      if [ "$snippet_existed" -eq 1 ] && [ -f "$release_dir/.previous-twinstudy-snippet" ]; then
        sudo -n cp "$release_dir/.previous-twinstudy-snippet" "$snippet_dest" || true
      elif [ "$snippet_existed" -eq 0 ]; then
        sudo -n rm -f "$snippet_dest" || true
      fi
      sudo -n nginx -t && sudo -n systemctl reload nginx || true
    fi
    if [ -n "$previous_release" ] && [ -d "$previous_release" ]; then
      ln -sfn "$previous_release" "$app_root/current"
      cp "$previous_release/tools/twinstudy.service" "$HOME/.config/systemd/user/twinstudy.service"
      cp "$previous_release/tools/twinstudy-backup.service" "$HOME/.config/systemd/user/twinstudy-backup.service"
      cp "$previous_release/tools/twinstudy-backup.timer" "$HOME/.config/systemd/user/twinstudy-backup.timer"
      systemctl --user daemon-reload || true
      systemctl --user restart twinstudy.service || true
    else
      systemctl --user disable --now twinstudy.service twinstudy-backup.timer >/dev/null 2>&1 || true
    fi
  fi
  exit "$code"
}
trap rollback EXIT

mkdir -p "$release_dir" "$app_root/data" "$app_root/backups" "$HOME/.config/systemd/user"
chmod 700 "$app_root/data" "$app_root/backups"

tar -xzf "$archive_path" -C "$release_dir"
rm -f "$archive_path"

# Ensure Python 3.11 venv (preferring uv's cpython-3.11 over system Python 3.14)
need_venv=0
if ! "$app_root/.venv/bin/python" -m pip --version >/dev/null 2>&1; then
  need_venv=1
elif ! "$app_root/.venv/bin/python" -c 'import sys; assert sys.version_info[:2] == (3, 11)' >/dev/null 2>&1; then
  need_venv=1
fi

if [ "$need_venv" -eq 1 ]; then
  if [ -d "$app_root/.venv" ]; then
    mv "$app_root/.venv" "$app_root/.venv-incomplete-$release_name"
  fi
  python_runtime=""
  if [ -x "$HOME/.local/share/uv/python/cpython-3.11.15-linux-x86_64-gnu/bin/python3.11" ]; then
    python_runtime="$HOME/.local/share/uv/python/cpython-3.11.15-linux-x86_64-gnu/bin/python3.11"
  else
    for candidate in "$HOME"/.local/share/uv/python/cpython-3.11*/bin/python3.11; do
      if [ -x "$candidate" ]; then
        python_runtime="$candidate"
        break
      fi
    done
  fi
  if [ -z "$python_runtime" ] && command -v python3.11 >/dev/null 2>&1; then
    python_runtime="$(command -v python3.11)"
  fi
  if [ -z "$python_runtime" ]; then
    python_runtime="$(command -v python3)"
  fi
  echo "Creating virtualenv with $python_runtime"
  "$python_runtime" -m venv "$app_root/.venv"
fi

if ! env -u http_proxy -u https_proxy -u HTTP_PROXY -u HTTPS_PROXY -u all_proxy -u ALL_PROXY \
    "$app_root/.venv/bin/python" -m pip install --disable-pip-version-check --retries 2 --timeout 30 -q -r "$release_dir/requirements.txt"; then
  "$app_root/.venv/bin/python" -m pip install --disable-pip-version-check --retries 2 --timeout 30 -q -r "$release_dir/requirements.txt"
fi

# Preserve a verified SQLite backup before touching the database or starting new code
if [ -f "$app_root/data/twinstudy.db" ]; then
  "$app_root/.venv/bin/python" "$release_dir/tools/backup.py" --source "$app_root/data/twinstudy.db" --directory "$app_root/backups" --keep 14
fi

# Initialize / migrate SQLite schema idempotently
(cd "$release_dir" && TWINSTUDY_DB="$app_root/data/twinstudy.db" TWINSTUDY_TZ="Asia/Shanghai" "$app_root/.venv/bin/python" -m server.manage init-db)
if [ ! -f "$app_root/data/twinstudy.db" ]; then
  echo "TwinStudy database initialization failed." >&2
  exit 1
fi

# Atomic release switch & systemd user units
ln -sfn "$release_dir" "$app_root/current"
cp "$app_root/current/tools/twinstudy.service" "$HOME/.config/systemd/user/twinstudy.service"
cp "$app_root/current/tools/twinstudy-backup.service" "$HOME/.config/systemd/user/twinstudy-backup.service"
cp "$app_root/current/tools/twinstudy-backup.timer" "$HOME/.config/systemd/user/twinstudy-backup.timer"

systemctl --user daemon-reload
systemctl --user enable --now twinstudy.service
systemctl --user restart twinstudy.service

# Wait for local uvicorn health check
health_ok=0
for attempt in $(seq 1 20); do
  if curl --noproxy '*' -fsS http://127.0.0.1:47870/healthz >/dev/null 2>&1; then
    health_ok=1
    break
  fi
  sleep 1
done
if [ "$health_ok" -ne 1 ]; then
  echo "TwinStudy local health check failed to respond on 127.0.0.1:47870." >&2
  exit 1
fi

curl --noproxy '*' -fsS http://127.0.0.1:47870/healthz | PYTHONPATH="$app_root/current" "$app_root/.venv/bin/python" -c '
import json, sys
from server import config
d = json.load(sys.stdin)
assert d.get("ok") is True, d
assert d.get("service") == "twinstudy", d
assert d.get("db_ok") is True, d
assert d.get("version") == config.VERSION, d
print("Local TwinStudy healthz verified:", d)
'

# Check systemd linger status
linger_state="$(loginctl show-user "$USER" --property=Linger --value 2>/dev/null || true)"
echo "User linger status: ${linger_state:-unknown}"
if [ "$linger_state" != "yes" ]; then
  loginctl enable-linger "$USER" 2>/dev/null || echo "Warning: could not enable linger automatically" >&2
fi

# Surgical Nginx update (never touch unrelated sites or :80 block)
if sudo -n test -f "$snippet_dest"; then
  snippet_existed=1
  sudo -n cat "$snippet_dest" > "$release_dir/.previous-twinstudy-snippet"
  chmod 600 "$release_dir/.previous-twinstudy-snippet"
fi

if ! sudo -n test -f "$damo_vhost"; then
  echo "Missing expected Nginx config: $damo_vhost" >&2
  exit 1
fi
sudo -n cat "$damo_vhost" > "$release_dir/.previous-damo-nginx"
chmod 600 "$release_dir/.previous-damo-nginx"

nginx_changed=1
sudo -n cp "$app_root/current/tools/twinstudy-location.conf" "$snippet_dest"
sudo -n chmod 644 "$snippet_dest"

updated_conf="$release_dir/.updated-damo-nginx"
"$app_root/.venv/bin/python" - "$release_dir/.previous-damo-nginx" "$updated_conf" <<'PY'
import sys
from pathlib import Path

src = Path(sys.argv[1]).read_text(encoding="utf-8")
dst_path = Path(sys.argv[2])

anchor = "    include /etc/nginx/snippets/fs-blog-location.conf;"
include_line = "    include /etc/nginx/snippets/twinstudy-location.conf;"

anchor_count = src.count(anchor)
if anchor_count != 1:
    raise SystemExit(f"Expected anchor line exactly once in damo nginx config, found {anchor_count}")

# Confirm the anchor sits inside the 443 ssl server block
ssl_idx = src.find("listen 443 ssl")
anchor_idx = src.find(anchor)
if ssl_idx == -1 or anchor_idx < ssl_idx:
    raise SystemExit("Anchor line is not located inside the :443 ssl server block")

if include_line in src:
    print("Nginx include already present in damo config.")
    sys.exit(0)

new_text = src.replace(anchor, f"{anchor}\n{include_line}", 1)
dst_path.write_text(new_text, encoding="utf-8")
print("Prepared surgical Nginx include insertion.")
PY

if [ -f "$updated_conf" ]; then
  sudo -n tee "$damo_vhost" >/dev/null < "$updated_conf"
  rm -f "$updated_conf"
fi

sudo -n nginx -t
sudo -n systemctl reload nginx

# Verify public Nginx proxy route locally and externally
nginx_health_body=""
for attempt in $(seq 1 10); do
  nginx_health_body="$(curl --noproxy '*' -sS -D "$release_dir/.nginx-healthz-headers" --resolve tiantaishiju.top:443:127.0.0.1 https://tiantaishiju.top/twinstudy/healthz || true)"
  if echo "$nginx_health_body" | grep -q '"twinstudy"'; then
    break
  fi
  sleep 1
done
if ! echo "$nginx_health_body" | "$app_root/.venv/bin/python" -c '
import json, sys
raw = sys.stdin.read().strip()
if not raw:
    raise SystemExit("Empty response body from Nginx /twinstudy/healthz")
d = json.loads(raw)
assert d.get("ok") is True and d.get("service") == "twinstudy" and d.get("db_ok") is True, d
print("Nginx HTTPS /twinstudy/healthz verified:", d)
'; then
  echo "Headers from Nginx /twinstudy/healthz:" >&2
  cat "$release_dir/.nginx-healthz-headers" >&2 || true
  echo "Body from Nginx /twinstudy/healthz: [$nginx_health_body]" >&2
  exit 1
fi

# Enable and verify backup timer
systemctl --user enable --now twinstudy-backup.timer
systemctl --user start twinstudy-backup.service

systemctl --user is-active twinstudy.service
systemctl --user is-active twinstudy-backup.timer
systemctl --user show twinstudy.service -p MemoryCurrent -p CPUUsageNSec

deploy_committed=1
echo "TwinStudy deployment complete."
