# Reporte de Campo — Base V0.3.1

Flujo pensado para campo:

1. Proyecto y líneas.
2. Cabo / responsable.
3. Tramos trabajados.
4. Estacas especiales.
5. Equipo asignado y foto del reporte físico.
6. Resumen / Finish.

## Lógica principal

El cabo captura primero dónde trabajó:

- Línea receptora.
- Estaca inicial.
- Estaca final.
- Acción principal: tendido, levantado, rotación o chequeo.
- Tecnología principal: INOVA, AFU, DFU, geófono, botella o dispositivo.

La app genera automáticamente todas las estacas del tramo según `ProjectConfig.STAKE_STEP`.

Si el cabo escribió la final en la inicial y la inicial en la final, la app lo corrige en silencio para calcular y guardar correctamente.

## Estacas especiales

Después de agregar los tramos, el cabo solo marca las estacas que fueron diferentes:

- Tendí.
- Levanté.
- Roté.
- Cambié tecnología.
- No había / sin acción.

Para cambio de tecnología se guarda qué quitó y qué puso, por ejemplo:

- INOVA x AFU.
- AFU x DFU.
- DFU x INOVA.

## Totales

El resumen final calcula:

- Usted tendió.
- Usted levantó.
- Usted rotó.
- Cambios de tecnología.
- Estacas sin acción / no había.

Esto debe coincidir con el reporte físico, taller y después con TX.

## Archivo externo de líneas

El archivo externo solo valida líneas receptoras. No valida estacas porque en campo puede haber puntos no medidos todavía.

Ejemplo:

```json
{
  "proyecto": "ALACTE",
  "version": "2026-06-19",
  "lineas_receptoras": [1328, 1335, 1650, 1713, 1716]
}
```

## Parámetro por proyecto

El salto de estaca se cambia en:

`app/src/main/java/com/reportecampo/config/ProjectConfig.kt`

```kotlin
const val STAKE_STEP = 2
```

Si otro proyecto trabaja de 1 en 1 o 3 en 3, se cambia esa línea y se recompila.

## Salida

- PDF visible para revisión rápida.
- `.rcf` cifrado para lectura posterior por tu programa.

## V0.4.5
- Categoría + número de empleado.
- Resumen muestra solo movimientos con valores.
- Foto de reporte físico obligatoria.
- Firma con bloqueo de scroll durante trazo.
- Etiquetas claras en conteos de geófono/dispositivo.
- JSON agrega reportBuckets para separar tendido/levantado/rotación por INOVA/SERCEL.
- Caducidad local configurable en ProjectConfig.EXPIRATION_DATE con control básico contra cambio de hora.
