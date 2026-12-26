---
name: desarrollador
description: Cómo se desarrolla en Morbi Rari — stack, arranque, tests, flujo de git y las invariantes de diseño. Úsala al empezar cualquier tarea de código en este proyecto para trabajar según sus convenciones.
---

# Desarrollar en Morbi Rari

Antes de tocar nada, ten presentes las **reglas de diseño** de [CLAUDE.md](CLAUDE.md): son
la fuente de verdad. Esto es el resumen operativo para trabajar.

## Puesta en marcha

```bash
docker compose -f docker/docker-compose.yml up -d   # web en http://localhost:8088/mr/es
cd src/sidecars/etl && python -m venv .venv
./.venv/Scripts/python.exe -m pip install -e ".[dev]"
./.venv/Scripts/python.exe -m alembic upgrade head
./.venv/Scripts/python.exe -m morbirari_etl ingest orphanet --lang en,es
./.venv/Scripts/python.exe -m morbirari_etl index rebuild --lang en,es
cd ../../../plugins && ./gradlew test deployPlugins   # compila e instala los módulos web
```

El ETL necesita `DATABASE_URL`, `MEILI_MASTER_KEY` y `MORBIRARI_DATA_DIR` en el entorno: ver
«Puesta en marcha» del [README](README.md).

## Dónde vive cada cosa

- `src/sidecars/etl/` — pipeline Python (fuentes, loaders, indexadores, migraciones Alembic).
- `plugins/` — módulos de BlockTics (Java 25). La web pública está en `morbirari-explorer-web`
  y la lectura de datos, con SQL a mano, en `morbirari-service`.
- `docker/` y `deploy/` — contenedores, initializer y módulos compilados.
- `docs/adr/` — decisiones de fondo. `DATA_LICENSES.md` — licencias por fuente.

## Invariantes que no se negocian (detalle en CLAUDE.md)

- **Postgres = fuente de verdad; Meilisearch = proyección reconstruible.** Sin escritura dual.
- **Alembic es el único dueño del DDL.** La web es solo lectura, tipos a mano en
  `MorbiRariRepository`.
- **Borrado lógico, idempotencia por checksum, procedencia y frescura por fila.**
- **Un índice por idioma; el multiidioma se ingiere, no se construye.**
- **Licencias**: leer `DATA_LICENSES.md` antes de tocar fuentes; guarda de OMIM.
- **No es consejo médico; la búsqueda por fenotipo no puntúa** (ADR 0002).

## Tests y verificación

```bash
(cd src/sidecars/etl && ./.venv/Scripts/python.exe -m pytest)
(cd plugins && ./gradlew test)
```

No des algo por hecho sin verificarlo end-to-end. Si un test falla, dilo con la salida.

## Git

- `main` es la principal. El trabajo nuevo va en **`develop`** y se lleva a `main` por
  **fast-forward**. No commitees a `main` directo.
- Commits **en español**, descriptivos. No commitees ni hagas push salvo que se pida.
- Decisión con trade-offs → **ADR** (skill `escribir-adr`). Pendiente puntual → `TODO.md`.

## Agentes y skills a mano

`adaptador-etl`, `esquema-migraciones`, `calidad-de-busqueda`, `traductor-de-idiomas`,
`revisor-de-fuentes-licencias`; skills `anadir-fuente`, `escribir-adr`, `reindexar-y-verificar`.
Úsalos cuando la tarea encaje en su especialidad.
