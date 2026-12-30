#!/usr/bin/env bash
# Prepara y aplica los cambios del proyecto. En Windows, desde Git Bash.
#
# En tu equipo, después de compilar:
#   bash scripts/desplegar.sh empaquetar        crea build/<proyecto>-<fecha>.tgz, sin claves ni datos
# En el servidor (respalda antes, y vuelve atrás solo si la aplicación no arranca):
#   bash scripts/desplegar.sh <paquete.tgz>     aplica un paquete
#   bash scripts/desplegar.sh 2.0.1             cambia la versión de BlockTics
#   bash scripts/desplegar.sh                   aplica cambios de docker/.env o de src/
set -euo pipefail
# shellcheck source=comun.sh
. "$(dirname "${BASH_SOURCE[0]}")/comun.sh"
LISTA=deploy/.paquete   # archivos que trajo el último paquete
# Otras rutas que necesita el servidor, una por línea, por ejemplo el código de un servicio propio que se compila allí
EXTRA=()
if [ -f docker/paquete.txt ]; then
  while IFS= read -r x; do
    case "$x" in ''|'#'*) ;; /*|*..*) falla "ruta no válida en docker/paquete.txt: $x" ;; *) EXTRA+=("$x") ;; esac
  done < <(tr -d '\r' < docker/paquete.txt)
fi
# Solo se borra lo que puede traer un paquete; nunca claves ni respaldos
borrable() {
  case "$1" in ''|/*|*..*|docker/.env|docker/secrets/*|docker/backups/*|docker/respaldo/*) return 1 ;; */*|*.*) return 0 ;; *) return 1 ;; esac
}

empaquetar() {
  local destino lista
  mkdir -p build deploy; destino="build/$P-$(date +%Y%m%d-%H%M%S).tgz"; lista=$(mktemp)
  {
    if git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
      git -c core.quotepath=off ls-files -co --exclude-standard -- src docker scripts ${EXTRA[@]+"${EXTRA[@]}"}
    else
      find src docker scripts ${EXTRA[@]+"${EXTRA[@]}"} -type f -not -path '*/node_modules/*' -not -path '*/build/*' -not -path '*/.gradle/*'
    fi
    find deploy/plugins deploy/extensions deploy/static -type f 2>/dev/null || true
  } | grep -vE '^docker/(secrets|backups|respaldo)/|(^|/)\.env$' | sort -u | while IFS= read -r f; do [ ! -f "$f" ] || printf '%s\n' "$f"; done > "$lista"
  cp "$lista" "$LISTA"; echo "$LISTA" >> "$lista"
  tar czf "$destino" --mode='u+rwX,go+rX,go-w' -T "$lista"; rm -f "$lista"
  echo "Paquete: $destino ($(wc -l < "$LISTA" | tr -d ' ') archivos, $(du -m "$destino" | cut -f1) MB)"
}

poner_imagen() {
  if grep -q '^BLOCKTICS_CORE_IMAGE=' docker/.env; then sed -i "s|^BLOCKTICS_CORE_IMAGE=.*|BLOCKTICS_CORE_IMAGE=$1|" docker/.env
  else printf '\nBLOCKTICS_CORE_IMAGE=%s\n' "$1" >> docker/.env; fi
}

aplicar_paquete() { # quita lo que trajo el paquete anterior y ya no está; lo instalado desde el panel se conserva
  local paquete=$1 antes; antes=$(mktemp)
  [ ! -f "$LISTA" ] || cp "$LISTA" "$antes"
  (umask 022; tar xzpf "$paquete")   # la aplicación, con otro usuario, debe poder leer estos archivos
  sort "$antes" | comm -23 - <(sort "$LISTA") | while IFS= read -r f; do
    if borrable "$f"; then rm -f -- "$f"; fi
  done
  rm -f "$antes"
}

encender() {
  "${C[@]}" --profile setup run --rm secrets >/dev/null && "${C[@]}" up -d --build && "${C[@]}" up -d --no-deps --force-recreate app && app_sana
}

main() {
  local que=${1:-} imagen anterior nueva='' previo=''
  case "$que" in -h|--help|ayuda) sed -n '2,11p' "${BASH_SOURCE[0]}"; return ;; esac
  if [ "$que" = empaquetar ]; then   # no necesita docker/.env ni Docker
    P=$(valor PROJECT_NAME); P=${P:-$(basename "$RAIZ" | tr -c 'A-Za-z0-9\n' '-')}
    empaquetar; return
  fi
  [ -f docker/.env ] || falla "falta docker/.env"
  proyecto
  candado
  imagen=$(imagen_app); anterior=$imagen
  if [ -f "$que" ]; then
    tar tzf "$que" > /dev/null || falla "el paquete está dañado"
    ! tar tzf "$que" | grep -E '^/|(^|/)\.\.(/|$)|^(\./)?docker/(secrets|backups|respaldo)/|^(\./)?docker/\.env$' >/dev/null || falla "el paquete trae rutas que no debe"
    tar tzf "$que" | grep -x "$LISTA" >/dev/null || falla "no es un paquete de desplegar.sh"
  elif [[ "$que" =~ ^[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z.-]+)?$ ]]; then
    nueva="${imagen%:*}:$que"
  elif [[ "$que" == */*:* ]]; then nueva=$que
  elif [ -n "$que" ]; then falla "no existe el archivo ni es una versión: $que"
  fi

  paso "Imagen ${nueva:-$imagen}"
  docker image inspect "${nueva:-$imagen}" >/dev/null 2>&1 || docker pull -q "${nueva:-$imagen}" || falla "no se pudo descargar. No se cambió nada"

  if [ -n "$("${C[@]}" ps -q postgres)" ]; then
    paso "Respaldar antes de cambiar"
    SOLO_CREAR=1 bash scripts/respaldar.sh
  fi

  paso "Aplicar"
  if [ -f "$que" ]; then
    "${C[@]}" stop app >/dev/null 2>&1
    previo="docker/backups/.previo.tgz"
    local x previos=(src docker scripts deploy)
    for x in ${EXTRA[@]+"${EXTRA[@]}"}; do [ ! -e "$x" ] || previos+=("$x"); done
    tar czf "$previo" --exclude=docker/secrets --exclude=docker/backups --exclude=docker/respaldo --exclude=docker/.env --exclude=node_modules "${previos[@]}"
    aplicar_paquete "$que"
  fi
  [ -z "$nueva" ] || poner_imagen "$nueva"
  if encender; then
    [ -z "$previo" ] || rm -f "$previo"
    echo "Desplegado: $P con ${nueva:-$imagen}"
    return
  fi

  echo "La aplicación no arrancó con los cambios. Últimos errores:" >&2
  "${C[@]}" logs --tail 200 app 2>&1 | grep -E 'ERROR|Caused by|APPLICATION FAILED' | tail -8 >&2 || true
  [ -n "$nueva$previo" ] || falla "no hay cambio que deshacer: revisa docker/.env y src/"
  paso "Volver a lo anterior"
  if [ -n "$previo" ]; then
    "${C[@]}" stop app >/dev/null 2>&1
    # Lo que añadió el paquete se quita con la misma lista
    while IFS= read -r f; do if borrable "$f"; then rm -f -- "$f"; fi; done < "$LISTA"
    rm -f "$LISTA"; tar xzpf "$previo"; rm -f "$previo"
  fi
  [ -z "$nueva" ] || poner_imagen "$anterior"
  encender || falla "tampoco arrancó la versión anterior. Usa scripts/restaurar.sh con el último respaldo"
  falla "el despliegue falló y el proyecto volvió a como estaba"
}
main "$@"; exit   # en una línea: un paquete puede reemplazar este archivo mientras se ejecuta
