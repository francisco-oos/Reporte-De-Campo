# Cifrado RCF - Reporte de Campo

La app exporta el reporte operativo en `.rcf`, no en `.json` abierto.

## Qué protege

- Evita que el archivo se lea fácilmente al enviarlo por WhatsApp/correo.
- Evita ediciones manuales simples antes de procesarlo en tu programa.
- Obliga a usar tu lector de escritorio o la app con la misma clave.

## Qué no protege al 100%

Si alguien descompila la APK con conocimientos técnicos, podría encontrar la clave embebida. Para operación de campo y control interno es suficiente como primera barrera, pero para seguridad fuerte se necesitaría servidor, usuarios y claves por dispositivo.

## Dónde cambiar la clave

Android:

`app/src/main/java/com/reportecampo/storage/CryptoManager.kt`

Python:

`tools/leer_reporte_rcf.py`
`tools/generar_lineas_rcf.py`

La constante debe coincidir en todos:

```text
APP_SECRET = "REPORTE_CAMPO_ALACTE_2026_CAMBIAR_ANTES_DE_PRODUCCION"
```

## Archivos

- Reporte generado por la app: `.rcf`
- PDF visible para revisión: `.pdf`
- JSON de depuración: desactivado por defecto

## Lector de escritorio

```bash
pip install cryptography
python tools/leer_reporte_rcf.py archivo.rcf
```

## Líneas receptoras cifradas para WhatsApp

Puedes seguir usando JSON simple para pruebas, o generar `.rcf`:

```bash
python tools/generar_lineas_rcf.py samples/lineas_receptoras_ALACTE.json lineas_receptoras_ALACTE.rcf
```

La app puede importar JSON abierto o `.rcf` cifrado.
