#!/usr/bin/env bash
# Muestra de un vistazo cómo está el proyecto en el servidor. No cambia nada.
#
#   sudo bash scripts/produccion/estado.sh
set -euo pipefail
# shellcheck source=../comun.sh
. "$(dirname "${BASH_SOURCE[0]}")/../comun.sh"
proyecto

paso "$P: contenedores"
"${C[@]}" ps -a --format 'table {{.Service}}\t{{.Status}}'

if command -v systemctl >/dev/null; then
  paso "Automático"
  for u in docker.service "arranque-$P.service" "vigilar-$P.timer" "respaldo-$P.timer"; do
    printf '%-40s %s\n' "$u" "$(systemctl is-enabled "$u" 2>/dev/null || true)"
  done
  for u in "arranque-$P" "vigilar-$P" "respaldo-$P"; do
    ! systemctl is-failed --quiet "$u.service" || echo "FALLÓ la última vez: journalctl -u $u -n 50"
  done
fi

paso "Último respaldo"
u=''
for d in docker/backups/20*; do if [ -f "$d/SUMAS.sha256" ]; then u=$d; fi; done
if [ -n "$u" ]; then echo "$u ($(cat "$u/contenido.txt"), hace $(( ($(date +%s) - $(stat -c %Y "$u")) / 3600 )) horas)"
else echo "NINGUNO: bash scripts/respaldar.sh"; fi

paso "Disco"
df -h . | awk 'NR==2{print "Servidor: " $4 " libres de " $2 " (" $5 " usado)"}'
ocupado | awk '{s+=$1; d=d "  " $2 ": " $1 " MB\n"} END{printf "Datos, módulos y respaldos: %d MB\n%s", s, d}'

paso "Memoria y procesador"
docker stats --no-stream --format 'table {{.Name}}\t{{.CPUPerc}}\t{{.MemUsage}}' $("${C[@]}" ps -q)
