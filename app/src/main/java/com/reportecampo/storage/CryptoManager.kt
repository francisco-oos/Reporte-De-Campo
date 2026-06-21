package com.reportecampo.storage

import android.util.Base64
import org.json.JSONObject
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/**
 * Cifrado local para archivos de Reporte de Campo.
 *
 * Objetivo: que los archivos .rcf no sean legibles a simple vista ni editables fácilmente
 * cuando se envían por WhatsApp/correo. No sustituye un servidor con autenticación.
 *
 * IMPORTANTE: cambiar APP_SECRET para cada cliente/proyecto antes de compilar.
 */
object CryptoManager {
    private const val FORMAT = "RCF-AES-GCM-v1"

    // Cambiar esta línea si quieres separar lecturas por proyecto/cliente.
    // La app Android y el lector de escritorio deben usar el mismo secreto.
    private const val APP_SECRET = "REPORTE_CAMPO_ALACTE_2026_CAMBIAR_ANTES_DE_PRODUCCION"

    fun encryptJson(jsonText: String): String {
        val iv = Random.Default.nextBytes(12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(jsonText.toByteArray(Charsets.UTF_8))

        return JSONObject().apply {
            put("format", FORMAT)
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
        }.toString(2)
    }

    fun decryptToJsonText(encryptedText: String): String {
        val obj = JSONObject(encryptedText)
        require(obj.optString("format") == FORMAT) { "Formato cifrado no compatible" }
        val iv = Base64.decode(obj.getString("iv"), Base64.NO_WRAP)
        val data = Base64.decode(obj.getString("data"), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(data), Charsets.UTF_8)
    }

    private fun key(): SecretKeySpec {
        val digest = MessageDigest.getInstance("SHA-256").digest(APP_SECRET.toByteArray(Charsets.UTF_8))
        return SecretKeySpec(digest, "AES")
    }
}
