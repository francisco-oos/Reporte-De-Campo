package com.reportecampo.config

/**
 * Configuración que sí depende del proyecto sísmico.
 * Cuando cambie el proyecto y cambien las reglas fuertes, recompilas la APK.
 * Para líneas receptoras NO se recompila: se importan por JSON desde WhatsApp/correo/archivo.
 */
object ProjectConfig {
    const val PROJECT_NAME = "ALACTE"
    const val APP_VERSION = "0.4.10-debug-fotos-caducidad"

    // Cambiar solo esta línea si el proyecto calcula estacas de 1 en 1, 2 en 2, 3 en 3, etc.
    const val STAKE_STEP = 2

    // Caducidad local de la APK. Formato yyyy-MM-dd.
    // Para nueva prueba/piloto, cambia esta fecha y recompila.
    const val EXPIRATION_DATE = "2026-07-31"

    // Modo pruebas: muestra botón para rellenar datos y generar evidencias de prueba.
    const val DEBUG_PREFILL_ENABLED = true

    // Tecnologías actuales. Preparado para crecer después.
    val TECHNOLOGIES = listOf(
        Technology("INOVA", "Inova Pantano"),
        Technology("AFU", "Sercel AFU"),
        Technology("DFU", "Sercel DFU"),
        Technology("GEOFONO", "Geófono"),
        Technology("BOTELLA", "Botella"),
        Technology("DISPOSITIVO", "Dispositivo")
    )
}

data class Technology(val code: String, val label: String)
