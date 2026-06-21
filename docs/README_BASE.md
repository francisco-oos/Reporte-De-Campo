# Reporte de Campo - Base V0.1

Proyecto Android independiente de Formatos HSE Campo. Solo reutiliza aprendizajes: captura simple, foto de evidencia, PDF, JSON y estructura preparada para crecer.

## Objetivo

Capturar reportes operativos de campo:

- Tendido
- Levantado
- Rotación
- Chequeo
- Mixto / cambio de tecnología

El personal captura lo que viene en su reporte físico, adjunta foto y la app genera:

- Resumen entendible
- PDF preliminar
- JSON sustancioso para procesarlo después en PC/Excel

## Decisiones importantes

### 1. El JSON externo solo contiene líneas receptoras

No contiene estacas porque en campo pueden tender o levantar puntos que aún no estén medidos por topografía. La línea sí debe ser fija.

Archivo ejemplo:

```json
{
  "proyecto": "ALACTE",
  "version": "2026-06-19",
  "lineas_receptoras": [1328, 1335, 1650, 1713]
}
```

### 2. El salto de estaca se cambia en una sola línea

Archivo:

```text
app/src/main/java/com/reportecampo/config/ProjectConfig.kt
```

Línea:

```kotlin
const val STAKE_STEP = 2
```

Si otro proyecto es de 1 en 1, cambia a `1`. Si es de 3 en 3, cambia a `3`.

### 3. Estacas invertidas

Si el usuario captura:

```text
Inicial: 10860
Final: 10850
```

La app no lo bloquea. Calcula y guarda:

```text
Inicial: 10850
Final: 10860
```

En JSON queda trazabilidad del dato original y del dato corregido.

### 4. Equipo asignado

Se capturan campos opcionales:

- Serie de radio
- Número económico de tableta
- Serie de tableta Sercel
- Serie Field Monitor

Si hay tableta Sercel pero no Field Monitor, se genera nota automática.

## Estructura

```text
config/ProjectConfig.kt          Parámetros del proyecto
logic/CaptureCalculator.kt       Cálculo y normalización de estacas
logic/CaptureValidator.kt        Validaciones y notas automáticas
storage/ProjectLinesStore.kt     Importar líneas por JSON
storage/ReportJsonExporter.kt    Exportar JSON
pdf/SimplePdfGenerator.kt        PDF preliminar
MainActivity.kt                  Pantalla base programática
```

## Pendiente para V0.2

- Mejorar diseño visual con Jetpack Compose o XML.
- Agregar pantalla tipo asistente: Datos > Cantidades > Equipo > Evidencias > Resumen.
- Plantillas PDF más parecidas al formato final.
- Generador de Excel en PC desde los JSON.
- Catálogo de cabos.
- Compartir PDF/JSON por WhatsApp o correo.

## Seguridad de archivos

Desde V0.2 la salida principal del reporte es `.rcf` cifrado con AES-GCM.
El PDF sigue siendo visible porque sirve para revisión rápida contra la foto del reporte físico.

- `.rcf`: archivo sustancioso para tu programa de escritorio.
- `.pdf`: resumen visible para revisión humana.
- `.debug.json`: solo se genera si activas `WRITE_DEBUG_JSON = true` en `ReportJsonExporter.kt`.

Ver: `docs/CIFRADO_RCF.md`.
