#!/usr/bin/env bash
# Enciende el proyecto y espera a que responda. Lo ejecuta el servidor al iniciar (instalar.sh lo programa).
#
#   sudo bash scripts/produccion/arrancar.sh
#
# Docker ya vuelve a encender los contenedores, pero sin respetar el orden, y no los que se borraron o se detuvieron.
set -euo pipefail
# shellcheck source=../comun.sh
. "$(dirname "${BASH_SOURCE[0]}")/../comun.sh"

for i in $(seq 1 30); do
  ! docker info >/dev/null 2>&1 || break
  [ "$i" -lt 30 ] || falla "Docker no responde"
  sleep 2
done
proyecto
"${C[@]}" up -d --wait postgres redis
"${C[@]}" up -d
# Con muchos proyectos encendiendo a la vez, la aplicación tarda más de lo normal
ESPERA=${ESPERA:-300} app_sana || falla "$P no respondió. Mira por qué: ${C[*]} logs --tail 100 app"
echo "$P encendido"
