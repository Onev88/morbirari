#!/usr/bin/env bash
# Deja el proyecto listo en un servidor Linux: enciende solo al reiniciar, se vigila y se respalda cada noche.
#
#   sudo bash scripts/produccion/instalar.sh            instala o actualiza
#   sudo bash scripts/produccion/instalar.sh quitar     lo desinstala; no apaga el proyecto ni borra datos
#
# Se puede repetir. Antes, el proyecto debe tener docker/.env completo.
set -euo pipefail
# shellcheck source=../comun.sh
. "$(dirname "${BASH_SOURCE[0]}")/../comun.sh"
U=/etc/systemd/system

unidad() { cat > "$U/$1"; chmod 644 "$U/$1"; }   # <archivo> < contenido

instalar() {
  local c
  for c in docker flock curl openssl; do command -v "$c" >/dev/null || falla "falta $c"; done
  [ -f docker/.env ] || falla "falta docker/.env"
  proyecto

  # Sin esto Docker no arranca con el servidor, y nada más importa
  systemctl enable --now docker >/dev/null 2>&1 || falla "no se pudo activar Docker al inicio"
  # Crea las claves que falten; las que existan se conservan
  "${C[@]}" --profile setup run --rm secrets >/dev/null || falla "no se pudieron crear las claves"

  unidad "arranque-$P.service" <<S
[Unit]
Description=Encender $P al iniciar el servidor
After=docker.service network-online.target
Requires=docker.service
Wants=network-online.target

[Service]
Type=oneshot
Environment="COMPOSE_EXTRA=${COMPOSE_EXTRA:-}"
ExecStart=/usr/bin/env bash "$RAIZ/scripts/produccion/arrancar.sh"
TimeoutStartSec=30min

[Install]
WantedBy=multi-user.target
S
  unidad "vigilar-$P.service" <<S
[Unit]
Description=Comprobar que $P responde
After=docker.service

[Service]
Type=oneshot
Environment="COMPOSE_EXTRA=${COMPOSE_EXTRA:-}"
ExecStart=/usr/bin/env bash "$RAIZ/scripts/produccion/vigilar.sh"
TimeoutStartSec=15min
S
  unidad "vigilar-$P.timer" <<S
[Unit]
Description=Comprobar $P cada 5 minutos

[Timer]
OnBootSec=15min
OnUnitInactiveSec=5min
RandomizedDelaySec=30s

[Install]
WantedBy=timers.target
S
  systemctl daemon-reload
  systemctl enable "arranque-$P.service" >/dev/null 2>&1
  systemctl enable --now "vigilar-$P.timer" >/dev/null 2>&1
  bash scripts/respaldar.sh programar
  paso "Encender ahora, igual que lo hará al reiniciar"
  systemctl start "arranque-$P.service" || falla "no encendió. Mira por qué: journalctl -u arranque-$P -n 50"
  bash scripts/produccion/estado.sh
}

quitar() {
  local u
  proyecto
  for u in "arranque-$P.service" "vigilar-$P.timer" "respaldo-$P.timer"; do systemctl disable --now "$u" >/dev/null 2>&1 || true; done
  rm -f "${U:?}/arranque-${P:?}.service" "${U:?}/vigilar-${P:?}.service" "${U:?}/vigilar-${P:?}.timer" \
    "${U:?}/respaldo-${P:?}.service" "${U:?}/respaldo-${P:?}.timer"
  systemctl daemon-reload
  echo "Quitado. $P sigue como estaba, pero ya no se vigila ni se respalda solo."
}

case "${1:-instalar}" in
  instalar|quitar)
    [ "$(id -u)" = 0 ] || falla "ejecútalo con sudo"
    command -v systemctl >/dev/null || falla "este equipo no usa systemd"
    "${1:-instalar}" ;;
  *) sed -n '2,7p' "${BASH_SOURCE[0]}"; exit 1 ;;
esac
