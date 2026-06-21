# V0.4.8 - PDF por secciones y datos extra

Cambios aplicados:

- PDF ahora muestra secciones tipo tabla para TENDIDO, LEVANTADO, ROTACIÓN/CHEQUEO, CAMBIO DE TECNOLOGÍA y RECUPERADO.
- Cada sección usa columnas: CABO, LINEA, INICIAL, FINAL, INOVA, AFU, DFU, GEOFONOS, BOTELLAS, DISPOSITIVO.
- Se agregó estatus RECUPERADO por estaca, con número de serie del nodo recuperado.
- Se agregó Dato extra opcional por estaca: Robado, Extraviado o Dañado.
- La opción “No había / sin acción” pide el comentario dentro de la misma ventana.
- Se quitó el campo Celular de la pantalla del responsable.
- El botón Atrás ya no aparece en la primera pantalla.
- El JSON conserva el detalle por estaca, incluyendo no tendido/no había, recuperado, robado, extraviado y dañado.

Pendiente recomendado para siguiente vuelta:

- Afinar reglas automáticas de geófonos/arneses por combinación exacta AFU/DFU/INOVA después de probarlo en teléfono.
- Validar visualmente el PDF generado con capturas reales.
