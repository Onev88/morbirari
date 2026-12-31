#!/usr/bin/env bash
# Comprueba que el proyecto responde. instalar.sh lo programa cada 5 minutos.
#
#   sudo bash scripts/produccion/vigilar.sh
#
# Docker reinicia un contenedor que se cierra, pero no uno que sigue abierto sin responder: ese se reinicia aquí.
# Lo que se detuvo a mano no se enciende; solo se avisa.
# Avisos: VIGILAR_AVISO_URL en docker/.env (formato healthchecks.io: normal si está bien, /fail si no).
set -euo pipefail
# shellcheck source=../comun.sh
. "$(dirname "${BASH_SOURCE[0]}")/../comun.sh"
GRACIA=${GRACIA:-600}   # segundos que se le dan a un contenedor recién encendido

proyecto
AVISO_URL=$(valor VIGILAR_AVISO_URL)
avisar() { [ -z "$AVISO_URL" ] || curl -fsS -m 20 --retry 3 "$AVISO_URL${1:-}" >/dev/null || echo "AVISO: no respondió VIGILAR_AVISO_URL" >&2; }

# Durante un respaldo, una restauración o un despliegue los contenedores se detienen a propósito
mkdir -p docker/backups
exec 9>docker/backups/.candado
flock -n 9 || { echo "Hay otra operación en marcha: no se comprueba"; exit 0; }

mal=()
for s in $("${C[@]}" config --services | tr -d '\r'); do
  id=$("${C[@]}" ps -aq "$s" | sed -n 1p)
  if [ -z "$id" ]; then mal+=("$s: no existe"); continue; fi
  read -r estado salud desde veces < <(docker inspect "$id" --format '{{.State.Status}} {{if .State.Health}}{{.State.Health.Status}}{{else}}-{{end}} {{.State.StartedAt}} {{.RestartCount}}')
  # Docker lo vuelve a encender y se vuelve a cerrar: cada vez parece recién encendido
  if [ "${veces:-0}" -ge 3 ] && [ "$estado/$salud" != running/healthy ] && [ "$(( $(date +%s) - $(date -d "$desde" +%s) ))" -lt "$GRACIA" ]; then
    mal+=("$s: se cierra al encender ($veces veces)"); continue
  fi
  case "$estado/$salud" in
    running/unhealthy)
      if [ $(( $(date +%s) - $(date -d "$desde" +%s) )) -lt "$GRACIA" ]; then echo "$s todavía está encendiendo"; continue; fi
      docker restart "$id" >/dev/null
      mal+=("$s: no respondía, se reinició") ;;
    running/*) ;;
    *) mal+=("$s: $estado") ;;
  esac
done
flock -u 9

libre=$(df -Pm . | awk 'NR==2{print $4}')
[ "$libre" -ge "${MB_MINIMOS:-3000}" ] || mal+=("disco: solo quedan $libre MB")
maximo=$(valor DISCO_MB_MAXIMO); maximo=${maximo:-10240}
if [[ ! "$maximo" =~ ^[0-9]+$ ]]; then mal+=("disco: DISCO_MB_MAXIMO debe ser un número de MB, no \"$maximo\"")
elif [ "$maximo" -gt 0 ]; then
  usado=$(ocupado | awk '{s+=$1} END{print s+0}')
  [ "$usado" -le "$maximo" ] || mal+=("disco: datos, módulos y respaldos ocupan $usado MB y su máximo es $maximo (detalle: estado.sh)")
fi

if [ ${#mal[@]} = 0 ]; then avisar; echo "$P bien"; exit 0; fi
printf 'PROBLEMA en %s: %s\n' "$P" "$(IFS=';'; echo "${mal[*]}")" >&2
avisar /fail
exit 1
