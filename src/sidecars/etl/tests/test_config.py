"""Los crudos deben caer en el `data/` de la raíz, el que ignora git (ADR 0004)."""

from morbirari_etl import config


def test_repo_root_es_la_raiz_del_repositorio():
    assert (config.REPO_ROOT / "DATA_LICENSES.md").is_file()
    assert (config.REPO_ROOT / "src" / "sidecars" / "etl" / "pyproject.toml").is_file()
