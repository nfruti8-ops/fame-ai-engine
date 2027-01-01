#!/usr/bin/env bash
# Instala el servidor de FAME en una máquina Ubuntu 24.04 siempre encendida, por ejemplo la gratuita de Oracle Cloud (Ampere A1).
# Se pega al crear la máquina, en «Cloud-init script»; guía: docs/ORACLE.md. También sirve como root:  bash oracle.sh
set -euo pipefail
[ "$(id -u)" = 0 ] || { echo "Ejecútalo como root."; exit 1; }
rama=${RAMA:-claude/app-sin-configurar} casa=/opt/fame
export DEBIAN_FRONTEND=noninteractive
docker=(docker.io docker-compose-v2 docker-buildx); docker compose version >/dev/null 2>&1 && docker=() # si ya hay Docker, de donde venga, se usa ese
for i in 1 2 3 4 5; do apt-get update -q && apt-get install -y -q "${docker[@]}" git curl ca-certificates python3 && break; [ "$i" = 5 ] && exit 1; sleep 20; done
systemctl enable --now docker
id fame >/dev/null 2>&1 || useradd --system --create-home --home-dir "$casa" --shell /usr/sbin/nologin --groups docker fame
[ -d "$casa/app/.git" ] || runuser -u fame -- git clone -q --depth 1 --branch "$rama" https://github.com/nfruti8-ops/fame-ai-engine.git "$casa/app"
cat > /usr/local/bin/fame-encender <<'S'
#!/usr/bin/env bash
# Enciende el servidor. Con «si-cambio», solo si hay una versión nueva.
set -euo pipefail; cd /opt/fame/app
antes=$(git rev-parse HEAD); git pull -q --ff-only || true
[ "${1:-}" = si-cambio ] && [ "$antes" = "$(git rev-parse HEAD)" ] && exit 0
ABRIR=0.0.0.0 exec bash apps/nube/movil.sh
S
chmod 755 /usr/local/bin/fame-encender
cat > /etc/systemd/system/fame.service <<'S'
[Unit]
Description=Servidor de FAME
After=network-online.target docker.service
Wants=network-online.target
Requires=docker.service
[Service]
Type=oneshot
User=fame
ExecStart=/usr/local/bin/fame-encender
Restart=on-failure
RestartSec=60
TimeoutStartSec=2h
[Install]
WantedBy=multi-user.target
S
sed -e 's/^Description=.*/Description=Actualiza FAME si hay versión nueva/' -e 's/fame-encender$/fame-encender si-cambio/' -e '/^Restart/d' -e '/^\[Install\]/,$d' /etc/systemd/system/fame.service > /etc/systemd/system/fame-actualiza.service
cat > /etc/systemd/system/fame-actualiza.timer <<'S'
[Timer]
OnCalendar=*-*-* 10:20
RandomizedDelaySec=20m
Persistent=true
[Install]
WantedBy=timers.target
S
systemctl daemon-reload
systemctl enable --now fame-actualiza.timer
systemctl enable fame.service; systemctl start --no-block fame.service
echo "En unos 15 minutos quedará en el puerto 8085. Avance: journalctl -fu fame"
