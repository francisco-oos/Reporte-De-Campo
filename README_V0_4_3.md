# Reporte de Campo V0.4.3 - Mapa de estacas

Cambios principales:

- Flujo por pantallas: proyecto, cabo, tramos, mapa de estacas, equipo/evidencia y resumen.
- Líneas permitidas base: `1825, 1925, 1927, 1930, 10030, 10035, 10038`.
- El archivo externo de líneas sigue siendo JSON y se puede generar desde `tools/generar_lineas_json.py`.
- En captura de tramos, si el usuario presiona **Siguiente** sin presionar **Agregar tramo**, la app toma lo que está escrito como tramo válido.
- Cada tramo genera su mapa de estacas automáticamente usando `ProjectConfig.STAKE_STEP`.
- Las estacas toman la acción principal por default.
- Al tocar una estaca sin selección múltiple, se abre el menú para cambiar solo esa estaca.
- Al activar **Seleccionar varias estacas**, se pueden marcar varias y aplicarles la misma acción.
- Colores:
  - Azul = Rotó
  - Verde = Tendió
  - Rojo = Levantó
  - Amarillo = Cambio tecnología
  - Gris = No había / sin acción
- En cambio de tecnología se captura:
  - qué quitó
  - qué puso
  - si además levantó geófono
  - si además tendió geófono
  - comentario opcional
- Se agregan radio, tableta, tableta Sercel, Field Monitor, firma digital, fotos y observaciones.
- El resumen final calcula automáticamente tendido, levantado, rotado, cambios y sin acción.

Nota: no pude compilar dentro del sandbox porque Gradle intentó descargar la distribución desde internet, pero el entorno no tiene salida. El proyecto queda preparado para abrirse en Android Studio.
