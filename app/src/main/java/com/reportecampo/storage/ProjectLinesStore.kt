package com.reportecampo.storage

import android.content.Context
import android.net.Uri
import com.reportecampo.data.ProjectLines
import org.json.JSONObject

object ProjectLinesStore {
    private const val PREF = "project_lines"
    private const val KEY_JSON = "lines_json"

    fun defaultLines(): ProjectLines = ProjectLines(
        project = "ALACTE",
        brigade = "371",
        version = "base-local",
        updatedAt = "2026-06-19",
        validLines = listOf(1825, 1925, 1927, 1930, 10030, 10035, 10038)
    )

    fun load(context: Context): ProjectLines {
        val raw = context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_JSON, null)
        return if (raw.isNullOrBlank()) defaultLines() else parse(raw)
    }

    fun importFromUri(context: Context, uri: Uri): ProjectLines {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: error("No se pudo leer el archivo")
        val plainText = if (text.trim().contains("\"format\"")) {
            runCatching { CryptoManager.decryptToJsonText(text) }.getOrElse { text }
        } else text
        val parsed = parse(plainText)
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY_JSON, plainText).apply()
        return parsed
    }

    fun parse(raw: String): ProjectLines {
        val obj = JSONObject(raw)
        val arr = obj.getJSONArray("lineas_receptoras")
        val lines = (0 until arr.length()).map { arr.getInt(it) }.distinct().sorted()
        return ProjectLines(
            project = obj.optString("proyecto", "SIN_PROYECTO"),
            brigade = obj.optString("brigada", obj.optString("brigade", "")),
            version = obj.optString("version", "sin-version"),
            updatedAt = obj.optString("fecha_actualizacion", obj.optString("updatedAt", "")),
            validLines = lines
        )
    }
}
