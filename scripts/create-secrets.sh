#!/bin/sh
# Crea las claves del proyecto en docker/secrets/ sin mostrarlas. No reemplaza las que ya existan.
# Se ejecuta dentro de la imagen de BlockTics, así que solo hace falta Docker:
#   docker compose -f docker/docker-compose.yml --profile setup run --rm secrets
set -eu
umask 077
DIR=${SECRETS_DIR:-/secrets}
DEPLOY=${DEPLOY_DIR:-/deploy}
ACCESS_KEY=${MEDIA_ACCESS_KEY:-blocktics-media}

if [ -e "$DIR/jwt-private.pem" ]; then
  echo "jwt-private.pem ya existe: se conserva"
else
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out "$DIR/jwt-private.pem" 2>/dev/null
  echo "jwt-private.pem creada (firma de los accesos a la API)"
fi

if [ -e "$DIR/seaweedfs-s3.json" ] && [ -e "$DIR/media-s3-secret-key" ]; then
  echo "Credenciales de archivos ya existen: se conservan"
elif [ -e "$DIR/seaweedfs-s3.json" ] || [ -e "$DIR/media-s3-secret-key" ]; then
  echo "ERROR: falta uno de los dos archivos: seaweedfs-s3.json y media-s3-secret-key van juntos" >&2
  exit 1
else
  KEY=$(openssl rand -hex 32)
  printf '%s\n' "$KEY" > "$DIR/media-s3-secret-key"
  printf '{"identities":[{"name":"blocktics-app","credentials":[{"accessKey":"%s","secretKey":"%s"}],"actions":["Admin","Read","List","Write","Tagging"]}]}\n' \
    "$ACCESS_KEY" "$KEY" > "$DIR/seaweedfs-s3.json"
  echo "Credenciales de archivos creadas"
fi

# En Linux, Docker crearía esta carpeta como root y el core no podría instalar plugins
mkdir -p "$DEPLOY/plugins/enabled" "$DEPLOY/plugins/disabled" "$DEPLOY/plugins/pending" "$DEPLOY/extensions" "$DEPLOY/static"
chown -R blocktics:blocktics "$DEPLOY/plugins" 2>/dev/null || true
chmod -R a+rX "$DEPLOY" 2>/dev/null || true

# La carpeta se puede recorrer; cada clave solo la lee su usuario
chmod 755 "$DIR" 2>/dev/null || true
# La aplicación corre con un usuario sin privilegios y debe poder leerlas
chown blocktics:blocktics "$DIR"/jwt-private.pem "$DIR"/media-s3-secret-key 2>/dev/null || true
# SeaweedFS lee su configuración con su propio usuario (seaweed, 1000 en la imagen oficial)
chown 1000:1000 "$DIR"/seaweedfs-s3.json 2>/dev/null || true
