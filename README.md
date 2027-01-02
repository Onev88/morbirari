# Morbi Rari

Búsqueda centralizada de información sobre enfermedades raras.

La información sobre enfermedades raras existe, pero está dispersa entre Orphanet,
NIH/GARD, ontologías (MONDO, HPO), registros de ensayos clínicos y literatura — cada
una con su vocabulario, sus identificadores y su idioma. Un paciente que busca el
nombre de su enfermedad mal escrito y en español no encuentra nada; un clínico que
busca por código OMIM va a otra fuente distinta. Morbi Rari es el punto de entrada
único.

> **Morbi Rari no proporciona consejo médico y no diagnostica.** Es una obra de
> referencia. Ver [DISCLAIMER.md](DISCLAIMER.md).

## Estado

**Buscador y dashboard funcionando**, con Orphanet completo en EN + ES.

Búsqueda:

- Tolerante a erratas y sin acentos: «fibrosis quistika» encuentra *Fibrosis quística*
- Por identificador: «OMIM:219700» o «219700» encuentran *Cystic fibrosis*
- Por gen: «CFTR» lleva a la enfermedad que ese gen **causa**, no a una donde solo se
  probó como candidato

Dashboard por enfermedad, organizado en pestañas (una sección a la vez, con todo el
contenido en el HTML para que siga siendo indexable y funcione sin JavaScript):

- **Datos clave**: herencia, edad de inicio y prevalencia, siempre con su ámbito
- **Dónde se documenta**: prevalencia por país, agrupada por tipo de medida
- **Signos clínicos**: 116.626 anotaciones HPO con frecuencia, traducidas al español
- **Genes**: distinguiendo causantes de modificadores, con enlaces a HGNC, Ensembl,
  UniProt y los PMID que respaldan cada asociación
- **Clasificación** navegable: dónde encaja, subtipos y enfermedades hermanas
- **Dónde acudir**: centros que investigan la enfermedad *ahora mismo*, con su
  promotor, su ciudad y si están reclutando — desde ClinicalTrials.gov
- **Fármacos**: designaciones huérfanas de la EMA, con el aviso de que designación
  no es aprobación
- **Nombres en japonés** y designación oficial nipona, desde el registro NANDO

Datos cargados:

| | |
|---|---|
| Enfermedades | 11.645 (10.101 activas) |
| Etiquetas | 52.897 en dos idiomas |
| Definiciones | ~6.900 por idioma |
| Signos clínicos | 116.626 sobre 4.357 enfermedades |
| Términos HPO | 8.758, **100% traducidos** al español |
| Genes | 4.623 · 8.473 asociaciones |
| Prevalencias | 34.216, con más de 40 áreas geográficas |
| Herencia / edad de inicio | 40.522 atributos |
| Jerarquía | 33 clasificaciones · 76.646 aristas |
| Referencias cruzadas | 52.456 a 8 vocabularios (MONDO, UMLS, ICD-10/11, GARD, MeSH…) |
| Ensayos clínicos abiertos | con sus centros y promotores |
| Fármacos huérfanos | 3.236 designaciones de la EMA |
| Japonés | 3.434 etiquetas · 1.794 designaciones oficiales |

## Arquitectura

```
Orphanet (CC BY 4.0)  ──ETL(Python)──>  Postgres  ──proyección──>  Meilisearch
                                           │                            │
                                           └────────  BlockTics ────────┘
                                                  (plugins Java, HTML)
```

- **Postgres es la fuente de verdad.** Meilisearch es una proyección reconstruible en
  cualquier momento; nunca hay escritura dual. Si Meilisearch cae, la búsqueda degrada
  a trigramas de Postgres en vez de romperse.
- **Alembic es el dueño único del DDL.** Los plugins web son de solo lectura.
- **Un índice de búsqueda por idioma**: la tolerancia a erratas y los sinónimos son
  ajustes por índice, y mezclar idiomas envenena el ranking.

Decisiones de fondo en [docs/adr/](docs/adr/).

## Puesta en marcha

Requisitos: Docker, Python ≥3.12, JDK 25, la imagen `blocktics/core` que indica
`docker/docker-compose.yml` y `blocktics-sdk` en el repositorio local de Maven. Estos dos
últimos salen del repositorio de BlockTics.

```bash
# 1. Claves: copiar y completar
cp docker/.env.example docker/.env

# 2. Módulos web
(cd plugins && ./gradlew test deployPlugins)

# 3. Claves de los servicios, contenedores y, solo la primera vez, la base del catálogo
docker compose -f docker/docker-compose.yml --profile setup run --rm secrets
docker compose -f docker/docker-compose.yml up -d
docker compose -f docker/docker-compose.yml exec postgres createdb -U blocktics morbirari

# 4. ETL: usa las claves de docker/.env
cd src/sidecars/etl
export DATABASE_URL="postgresql+psycopg://blocktics:<POSTGRES_PASSWORD>@127.0.0.1:5436/morbirari"
export MEILI_MASTER_KEY="<MEILI_MASTER_KEY>"
python -m venv .venv
./.venv/Scripts/python.exe -m pip install -e ".[dev]"   # Linux/macOS: .venv/bin/python
./.venv/Scripts/python.exe -m alembic upgrade head

# 5. Ingerir e indexar (~6 min desde cero en total)
./.venv/Scripts/python.exe -m morbirari_etl ingest orphanet --lang en,es         # nomenclatura
./.venv/Scripts/python.exe -m morbirari_etl ingest science --lang en,es          # genes, HPO, epidemiología
./.venv/Scripts/python.exe -m morbirari_etl ingest classifications --lang en,es  # jerarquía
./.venv/Scripts/python.exe -m morbirari_etl index rebuild --lang en,es
./.venv/Scripts/python.exe -m morbirari_etl status
```

Abrir http://localhost:8088/mr/es y buscar `fibrosis quistica`.

## Respaldar, restaurar y desplegar

En Windows, desde Git Bash:

```bash
bash scripts/respaldar.sh                       # crea docker/backups/<fecha>/
bash scripts/restaurar.sh docker/backups/<fecha>
bash scripts/desplegar.sh empaquetar            # paquete para el servidor, sin claves ni datos
bash scripts/desplegar.sh <paquete.tgz>         # en el servidor
bash scripts/desplegar.sh 2.0.1                 # cambiar la versión de BlockTics
```

Lo que se respalda: volúmenes `postgres_data` (bases `morbirari_core` y `morbirari`), `media_s3_data` y
`meili_data`, `docker/.env`, `docker/secrets/` y `deploy/`. Los respaldos
contienen datos personales y claves: no se comparten ni se suben a git.

## Comandos

| Comando | Qué hace |
|---|---|
| `mr ingest orphanet --lang en,es` | Nomenclatura: nombres, sinónimos, definiciones, xrefs. |
| `mr ingest science --lang en,es` | Genes, signos clínicos (HPO), epidemiología, herencia y edad de inicio. Incluye las traducciones oficiales de HPO. |
| `mr ingest classifications --lang en,es` | Jerarquía por especialidad, desde el pack ya descargado. |
| `mr ingest trials` | Ensayos abiertos, centros y promotores (ClinicalTrials.gov). Reanudable: salta lo ya cargado. |
| `mr ingest drugs` | Designaciones de medicamento huérfano de la EMA. |
| `mr ingest nando` | Nombres en japonés y designación nipona (NANDO). |
| `mr index rebuild --lang es` | Reconstruye el índice desde Postgres. Seguro siempre. |
| `mr status` | Qué hay cargado, de qué versión y desde cuándo. |

Todos los `ingest` saltan el trabajo si el checksum del origen no ha cambiado. Añade
`--force` para reingerir de todos modos.

## Fuentes de datos

Todo lo de arriba sale de Orphanet (CC BY 4.0), salvo una excepción con motivo:

| Producto | Aporta | Idiomas |
|---|---|---|
| Nomenclature Pack | nombres, sinónimos, definiciones, ICD/OMIM | 9 |
| `product9_prev` | prevalencia por área geográfica | EN + ES |
| `product9_ages` | herencia, edad de inicio | EN + ES |
| `product4` | signos clínicos (HPO) con frecuencia | EN + ES |
| `product6` | genes y sus referencias externas | solo EN |
| Classifications | jerarquía por especialidad médica | 9 |
| `hpo-translations` | **traducción de los términos HPO** | varios |

La excepción es `hpo-translations`: Orphanet publica las anotaciones de fenotipo en
9 idiomas pero **no traduce los términos HPO** — en `es_product4` el síntoma sigue
siendo «Macrocephaly». Las traducciones oficiales vienen del proyecto HPO. Sin ellas,
el modo español mostraría los signos clínicos en inglés.

## Tests

```bash
(cd src/sidecars/etl && ./.venv/Scripts/python.exe -m pytest)
(cd plugins && ./gradlew test)
```

## Añadir un idioma

Orphanet publica en 9 idiomas (`cs, nl, en, fr, de, it, pl, pt, es`). Para activar uno:

1. Añadirlo a `supportedLocales` en [`MorbiRariProperties`](src/plugins/morbirari-service/src/main/java/io/blocktics/apps/morbirari/service/MorbiRariProperties.java) y a `MORBIRARI_LANGS` del ETL
2. Crear `src/plugins/morbirari-service/src/main/resources/messages/morbirari_{lang}.properties`
3. En `src/initializer/`, añadirlo a `supportedLocales` de `site.json` (así sale en el selector de la cabecera) y traducir `translations` en `pages.json` y `contents.json`
4. `mr ingest orphanet --lang {lang} && mr index rebuild --lang {lang}`

No hay que tocar el modelo de datos: el multiidioma no se construye, se ingiere.

## Licencias

El **código** es Apache-2.0 ([LICENSE](LICENSE)). Los **datos** no: cada fuente tiene
sus términos, y algunos son restrictivos. Ver **[DATA_LICENSES.md](DATA_LICENSES.md)**
antes de añadir cualquier fuente.

Lo esencial:

- Orphanet es CC BY 4.0: se puede redistribuir citando e indicando cambios.
- **OMIM no.** Sus términos prohíben crear bases de datos derivadas. Guardamos números
  MIM (hechos) y enlazamos; nunca su texto. Hay una aserción en el loader que lo impide.
- `data/raw/` está en `.gitignore`: los datasets se descargan, no se versionan.
  Reconstruir desde cero cuesta ~2 minutos, y Orphanet ya archiva sus versiones
  anteriores. El porqué, en [ADR 0004](docs/adr/0004-no-versionar-los-datos-en-el-repo.md).

Este proyecto usa datos de Orphanet:

> Orphanet: an online rare disease and orphan drug data base. © INSERM 1999.
> Available on http://www.orpha.net
