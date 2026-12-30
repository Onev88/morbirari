#!/usr/bin/env bash
# Respalda el proyecto completo: base de datos, archivos, módulos y claves. En Windows, desde Git Bash.
#
#   bash scripts/respaldar.sh                          crea un respaldo en docker/backups/
#   bash scripts/respaldar.sh programar                lo repite cada noche (servidor Linux, como root)
#   bash scripts/respaldar.sh descifrar <archivo> <carpeta>   abre una copia externa
#
# El respaldo contiene claves y datos personales: no lo compartas ni lo subas a git.
# Ajustes RESPALDO_* en docker/.env; clave y credenciales de la copia externa en docker/respaldo/.
set -euo pipefail
# shellcheck source=comun.sh
. "$(dirname "${BASH_SOURCE[0]}")/comun.sh"
CLAVE=docker/respaldo/clave
AVISO_URL=$(valor RESPALDO_AVISO_URL)

TMP=''; PRUEBA=''; PARADOS=()
limpiar() {
  local r=$? x
  trap - EXIT
  for x in ${PARADOS[@]+"${PARADOS[@]}"}; do docker start "$x" >/dev/null || true; done
  [ -z "$PRUEBA" ] || borrar_base "$PRUEBA" || true
  [ -z "$TMP" ] || rm -rf "$TMP"
  if [ "$r" != 0 ] && [ -n "$AVISO_URL" ]; then curl -fsS -m 20 --retry 3 "$AVISO_URL/fail" >/dev/null || true; fi
  exit "$r"
}

crear() {
  local nombre libre pg b v x f
  nombre=$(date +%Y%m%d-%H%M%S)${SUFIJO:-}
  libre=$(df -Pm docker/backups | awk 'NR==2{print $4}')
  [ "$libre" -ge "${MB_MINIMOS:-1000}" ] || falla "solo quedan $libre MB libres"
  [ -n "$("${C[@]}" ps -q postgres)" ] || falla "la base de datos está apagada"
  TMP="docker/backups/.incompleto-$nombre"; mkdir "$TMP"
  pg=$(imagen_postgres); b=$(base)

  "${C[@]}" exec -T postgres sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' < /dev/null > "$TMP/base.dump"
  for x in $(otras_bases); do
    "${C[@]}" exec -T postgres sh -c 'pg_dump -U "$POSTGRES_USER" -d "$1" -Fc' - "$x" < /dev/null > "$TMP/base-$x.dump"
  done
  for v in $(volumenes); do
    x=$(volumen "$v")
    docker volume inspect "$x" >/dev/null 2>&1 || falla "no existe el volumen $x"
    # Quien escribe en el volumen se detiene unos segundos, para copiar un estado completo
    for f in $(docker ps -q --filter "volume=$x" | tr -d '\r'); do PARADOS+=("$f"); docker stop "$f" >/dev/null; done
    docker run --rm --entrypoint tar -v "$x:/d:ro" "$pg" czf - -C /d . > "$TMP/volumen-$v.tgz"
    for f in ${PARADOS[@]+"${PARADOS[@]}"}; do docker start "$f" >/dev/null; done
    PARADOS=()
  done
  # Compilados y módulos instalados desde el panel
  mkdir -p deploy; tar czf "$TMP/deploy.tgz" deploy
  tar czf "$TMP/claves.tgz" docker/.env docker/secrets
  imagen_app > "$TMP/imagen.txt"

  # Un respaldo solo cuenta si se puede restaurar: se carga en una base temporal
  PRUEBA="${b}_verifica"
  crear_base "$PRUEBA"; cargar_base "$PRUEBA" < "$TMP/base.dump"
  contenido "$PRUEBA" > "$TMP/contenido.txt"
  borrar_base "$PRUEBA"; PRUEBA=''
  for f in "$TMP"/base-*.dump; do
    [ -f "$f" ] || continue
    x=$(basename "$f" .dump); x=${x#base-}; PRUEBA="${x}_verifica"
    crear_base "$PRUEBA"; cargar_base "$PRUEBA" < "$f"
    tablas "$PRUEBA" > "$TMP/contenido-$x.txt"
    borrar_base "$PRUEBA"; PRUEBA=''
    echo "Otra base: $x ($(cat "$TMP/contenido-$x.txt"))"
  done
  for f in "$TMP"/*.tgz; do gzip -t "$f"; done
  (cd "$TMP" && sha256sum -- * > SUMAS.sha256)
  mv "$TMP" "docker/backups/$nombre"; TMP=''
  CREADO="docker/backups/$nombre"
  echo "Respaldo: $CREADO ($(cat "$CREADO/contenido.txt"), $(du -sm "$CREADO" | cut -f1) MB)"
}

nube() { # credenciales en docker/respaldo/rclone.env (RCLONE_CONFIG_...), nunca en la línea de comandos
  if command -v rclone >/dev/null; then
    (set -a; [ ! -f docker/respaldo/rclone.env ] || . docker/respaldo/rclone.env; rclone "$@")
  else
    local extra=()
    [ ! -f docker/respaldo/rclone.env ] || extra+=(--env-file docker/respaldo/rclone.env)
    docker run --rm -i ${extra[@]+"${extra[@]}"} rclone/rclone:1 "$@"
  fi
}

externo() {
  local remoto nombre dias a b
  remoto=$(valor RESPALDO_REMOTO)
  if [ -z "$remoto" ]; then echo "AVISO: sin copia externa (RESPALDO_REMOTO vacío). Si se daña este equipo, se pierde todo." >&2; return; fi
  if [ ! -s "$CLAVE" ]; then
    mkdir -p docker/respaldo; openssl rand -base64 36 > "$CLAVE"
    echo "IMPORTANTE: guarda $CLAVE fuera de este equipo. Sin ella no se abren las copias externas." >&2
  fi
  nombre="$(basename "$CREADO").tar.enc"
  TMP="docker/backups/.incompleto-externo"; rm -rf "$TMP"; mkdir "$TMP"
  tar cf - -C docker/backups "$(basename "$CREADO")" \
    | openssl enc -aes-256-cbc -pbkdf2 -iter 600000 -salt -pass "file:$CLAVE" -out "$TMP/$nombre"
  nube rcat "$remoto/$nombre" < "$TMP/$nombre"
  a=$(wc -c < "$TMP/$nombre" | tr -d ' '); b=$(nube lsf --format s "$remoto/$nombre" < /dev/null | tr -d '\r')
  [ "$a" = "$b" ] || falla "la copia externa quedó incompleta ($b de $a bytes)"
  rm -rf "$TMP"; TMP=''
  echo "Copia externa cifrada: $remoto/$nombre"
  dias=$(valor RESPALDO_DIAS_EXTERNOS)
  nube delete --include '20*.tar.enc' --min-age "${dias:-60}d" "$remoto" < /dev/null
}

depurar() { # solo respaldos automáticos (AAAAMMDD-HHMMSS) y solo después de crear uno bueno; el del día 1 dura 190 días
  local dias d f edad max
  dias=$(valor RESPALDO_DIAS); dias=${dias:-14}
  [[ "$dias" =~ ^[0-9]+$ ]] || falla "RESPALDO_DIAS debe ser un número"
  for d in docker/backups/20*; do
    f=$(basename "$d")
    [[ -d "$d" && "$d" != "$CREADO" && "$f" =~ ^[0-9]{8}-[0-9]{6}$ ]] || continue
    edad=$(( ($(date +%s) - $(date -d "${f:0:8}" +%s)) / 86400 ))
    max=$dias; [ "${f:6:2}" != 01 ] || max=190
    [ "$edad" -le "$max" ] || { rm -rf -- "$d"; echo "Borrado por antigüedad: $f"; }
  done
}

programar() {
  [ "$(id -u)" = 0 ] || falla "ejecútalo como root"
  command -v systemctl >/dev/null || falla "este equipo no usa systemd"
  cat > "/etc/systemd/system/respaldo-$P.service" <<S
[Unit]
Description=Respaldo de $P
After=docker.service
Requires=docker.service

[Service]
Type=oneshot
ExecStart=/usr/bin/env bash "$RAIZ/scripts/respaldar.sh"
TimeoutStartSec=2h
S
  # La espera aleatoria reparte los respaldos de los proyectos de un mismo servidor
  cat > "/etc/systemd/system/respaldo-$P.timer" <<S
[Unit]
Description=Respaldo diario de $P

[Timer]
OnCalendar=*-*-* ${HORA:-03:00}:00
RandomizedDelaySec=90m
Persistent=true

[Install]
WantedBy=timers.target
S
  systemctl daemon-reload
  systemctl enable --now "respaldo-$P.timer"
  echo "Programado cada noche: systemctl list-timers respaldo-$P.timer"
}

main() {
  case "${1:-crear}" in
    crear)
      trap limpiar EXIT
      proyecto; candado; crear
      [ -z "${SOLO_CREAR:-}" ] || return 0
      externo; depurar
      if [ -n "$AVISO_URL" ]; then curl -fsS -m 20 --retry 3 "$AVISO_URL" >/dev/null || echo "AVISO: no respondió RESPALDO_AVISO_URL" >&2; fi ;;
    programar) proyecto; programar ;;
    descifrar)
      [ -f "${2:-}" ] && [ -d "${3:-}" ] || falla "uso: respaldar.sh descifrar <archivo> <carpeta>"
      openssl enc -d -aes-256-cbc -pbkdf2 -iter 600000 -pass "file:$CLAVE" -in "$2" | tar xf - -C "$3" ;;
    *) sed -n '2,10p' "${BASH_SOURCE[0]}"; exit 1 ;;
  esac
}
main "$@"
