# Funciones compartidas por respaldar.sh, restaurar.sh y desplegar.sh. No se ejecuta sola.
export MSYS_NO_PATHCONV=1
umask 077
RAIZ=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
cd "$RAIZ"
C=(docker compose --progress quiet -f docker/docker-compose.yml)
# Archivo compose adicional, por ejemplo para un servidor
[ -z "${COMPOSE_EXTRA:-}" ] || C+=(-f "$COMPOSE_EXTRA")
# Volúmenes que no se copian como archivos: la base va con pg_dump y Redis solo guarda sesiones y caché
SIN_COPIAR=${SIN_COPIAR:-"postgres_data redis_data"}

# Con pipefail, un "head" o "grep -q" que termina antes corta al programa anterior y parece un error: se lee todo
falla() { echo "ERROR: $*" >&2; exit 1; }
paso() { printf '\n== %s\n' "$*"; }
valor() { [ ! -f docker/.env ] || sed -n "s/^$1=//p" docker/.env 2>/dev/null | tail -1 | tr -d '\r"'; }

# Docker no enciende un contenedor con más procesadores de los que hay: en un servidor más pequeño, el límite baja
ajustar_cpus() {
  local n par v x
  n=$(docker info --format '{{.NCPU}}' 2>/dev/null | tr -d '\r') || return 0
  [[ "$n" =~ ^[1-9][0-9]*$ ]] || return 0
  for par in APP_CPUS=2 POSTGRES_CPUS=1 MEDIA_CPUS=1 REDIS_CPUS=0.5; do
    v=${par%%=*}; x=${!v:-$(valor "$v")}
    if awk -v x="${x:-${par#*=}}" -v n="$n" 'BEGIN{exit !(x+0 > n+0)}'; then export "$v=$n"; fi
  done
}

proyecto() {
  ajustar_cpus
  "${C[@]}" config --quiet || falla "docker/docker-compose.yml o docker/.env tienen un error"
  P=$("${C[@]}" config | sed -n 's/^name: //p' | tr -d '\r"')
  [ -n "$P" ] || falla "el proyecto no tiene nombre en Docker"
}

# Un solo respaldo, restauración o despliegue a la vez
candado() {
  mkdir -p docker/backups
  if [ -z "${CON_CANDADO:-}" ] && command -v flock >/dev/null; then
    exec 9>docker/backups/.candado
    flock -n 9 || falla "ya hay otra operación en marcha en este proyecto"
  fi
  export CON_CANDADO=1
}

# Nombre real de un volumen del compose, también si el proyecto le puso otro
volumen() {
  "${C[@]}" config | tr -d '\r' | awk -v v="  $1:" '/^[^ ]/{s=$1} s=="volumes:" && $0==v {f=1; next} f && /^    name: /{print $2; f=0}'
}
volumenes() {
  local v
  for v in $("${C[@]}" config --volumes | tr -d '\r' | sort); do
    [[ " $SIN_COPIAR " == *" $v "* ]] || echo "$v"
  done
}

# Lo que ocupa el proyecto en MB, una línea por parte: respaldos, módulos instalados y cada volumen.
# El código no cuenta: no crece solo, y recorrer sus dependencias tarda minutos
ocupado() {
  local v x d m
  # du avisa como error si un archivo se borra mientras mide, aunque el total sirva
  m=$(du -sm docker/backups 2>/dev/null | cut -f1) || true
  echo "${m:-0} respaldos"
  m=$(du -sm deploy 2>/dev/null | cut -f1) || true
  echo "${m:-0} módulos"
  for v in $("${C[@]}" config --volumes | tr -d '\r' | sort); do
    x=$(volumen "$v")
    d=$(docker volume inspect "$x" --format '{{.Mountpoint}}' 2>/dev/null | tr -d '\r') || continue
    # En Docker Desktop, o sin ser root, la carpeta del volumen no se ve desde aquí
    if [ -r "$d" ]; then m=$(du -sm "$d" 2>/dev/null | cut -f1) || true
    else m=$(docker run --rm --network none --entrypoint du -v "$x:/d:ro" "$(imagen_postgres)" -sm /d < /dev/null 2>/dev/null | cut -f1) || true; fi
    if [ -n "$m" ]; then echo "$m $v"; else echo "AVISO: no se pudo medir $v" >&2; fi
  done
}

# Imagen de BlockTics según el compose (config --images mezcla las de sus dependencias)
imagen_app() { "${C[@]}" config | tr -d '\r' | awk '/^  [^ ]/{s=$1} s=="app:" && /^    image: / && !v {print $2; v=1}'; }
imagen_postgres() { docker inspect "$("${C[@]}" ps -aq postgres | sed -n 1p)" --format '{{.Config.Image}}' | tr -d '\r'; }
# sql <base>: ejecuta lo que llega por la entrada
sql() { "${C[@]}" exec -T postgres sh -c 'psql -U "$POSTGRES_USER" -d "$1" -v ON_ERROR_STOP=1 -Atq' - "$1" | tr -d '\r'; }
base() { "${C[@]}" exec -T postgres sh -c 'printf %s "$POSTGRES_DB"' < /dev/null; }
esperar_base() { # en una base recién creada, PostgreSQL se reinicia una vez antes de atender por la red
  local i
  for i in $(seq 1 60); do
    "${C[@]}" exec -T postgres sh -c 'pg_isready -q -h 127.0.0.1 -U "$POSTGRES_USER"' < /dev/null 2>/dev/null && return 0
    sleep 2
  done
  falla "la base de datos no respondió"
}
# Otras bases del mismo servidor, propias de algún módulo; no cuentan las temporales de estos comandos
otras_bases() {
  echo "SELECT datname FROM pg_database WHERE NOT datistemplate AND datname NOT IN ('postgres', current_database())
    AND datname !~ '(_antes_[0-9]{14}|_verifica|_nueva)\$' ORDER BY 1" | sql "$(base)"
}
tablas() { echo "SELECT count(*) || ' tablas' FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE'" | sql "$1"; }
crear_base() { printf 'DROP DATABASE IF EXISTS "%s";\nCREATE DATABASE "%s";\n' "$1" "$1" | sql postgres 2>/dev/null; }
borrar_base() { printf 'DROP DATABASE IF EXISTS "%s" WITH (FORCE);\n' "$1" | sql postgres 2>/dev/null; }
cargar_base() { # <base> < base.dump
  "${C[@]}" exec -T postgres sh -c 'pg_restore -U "$POSTGRES_USER" -d "$1" --no-owner --exit-on-error --single-transaction' - "$1"
}
contenido() {
  echo "SELECT (SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE') || ' tablas, '
    || (SELECT count(*) FROM users) || ' usuarios, ' || (SELECT count(*) FROM pages) || ' páginas'" | sql "$1"
}

app_sana() { # espera a que la aplicación responda
  local id estado i
  for i in $(seq 1 "${ESPERA:-100}"); do
    id=$("${C[@]}" ps -aq app | sed -n 1p)
    estado=$(docker inspect "$id" --format '{{.State.Status}} {{if .State.Health}}{{.State.Health.Status}}{{end}} {{.RestartCount}}' 2>/dev/null | tr -d '\r')
    case "$estado" in
      "running healthy"*) return 0 ;;
      exited*|dead*) return 1 ;;
    esac
    [ "${estado##* }" -lt 3 ] 2>/dev/null || [ -z "$estado" ] || return 1   # se reinicia sin llegar a arrancar
    sleep 3
  done
  return 1
}
