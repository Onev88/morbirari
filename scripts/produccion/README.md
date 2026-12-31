# Producción

Solo para el servidor Linux (con systemd). En tu equipo no hace falta nada de esta carpeta.

Con el proyecto ya copiado y `docker/.env` completo, una sola vez:

```bash
sudo bash scripts/produccion/instalar.sh
```

| Archivo | Qué hace | Cuándo |
|---|---|---|
| `instalar.sh` | Programa todo lo de abajo y activa Docker al inicio. `quitar` lo desinstala | Una vez |
| `arrancar.sh` | Enciende el proyecto en orden y espera a que responda | Al iniciar el servidor |
| `vigilar.sh` | Reinicia lo que dejó de responder y avisa | Cada 5 minutos |
| `../respaldar.sh` | Respalda base, archivos, módulos y claves, y prueba que se puedan restaurar | Cada noche |
| `estado.sh` | Muestra contenedores, tareas, último respaldo y consumo de disco, memoria y procesador | Cuando quieras |

- **Avisos:** en `docker/.env`, `VIGILAR_AVISO_URL` y `RESPALDO_AVISO_URL`, cada uno con su dirección. Un servicio externo
  como healthchecks.io avisa también si deja de recibir noticias, es decir, si se cae el servidor entero.
- **Recursos:** los límites de memoria y procesador están en `docker/.env`. El disco es común a todo el servidor: Docker
  no lo reparte. `vigilar.sh` avisa si datos, módulos y respaldos pasan de `DISCO_MB_MAXIMO` o si quedan menos de 3 GB libres; no borra nada.
- **Detener el proyecto a propósito:** al reiniciar el servidor volverá a encender. Para evitarlo,
  `sudo bash scripts/produccion/instalar.sh quitar`.
- **Ver qué pasó:** `journalctl -u arranque-<proyecto>`, `vigilar-<proyecto>` o `respaldo-<proyecto>`.
