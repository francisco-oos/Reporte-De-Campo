package com.reportecampo.logic

import com.reportecampo.data.EquipmentAssigned
import com.reportecampo.data.WorkSegment

object CaptureValidator {
    fun notesForSegment(
        line: Int,
        validLines: List<Int>,
        initialOriginal: Int,
        finalOriginal: Int,
        corrected: Boolean
    ): List<String> {
        val notes = mutableListOf<String>()
        if (validLines.isNotEmpty() && !validLines.contains(line)) {
            notes.add("La línea $line no aparece en el listado de líneas receptoras cargado.")
        }
        if (corrected) {
            notes.add("El capturista escribió el rango invertido ($initialOriginal a $finalOriginal). El sistema lo guardó como ${minOf(initialOriginal, finalOriginal)} a ${maxOf(initialOriginal, finalOriginal)}.")
        }
        return notes
    }

    fun buildSystemNotes(
        assigned: EquipmentAssigned,
        segments: List<WorkSegment>,
        photosCount: Int
    ): List<String> {
        val notes = mutableListOf<String>()
        if (assigned.sercelTabletSerial.isNotBlank() && assigned.fieldMonitorSerial.isBlank()) {
            notes.add("Se capturó tableta Sercel, pero no se capturó Field Monitor.")
        }
        if (photosCount == 0) notes.add("No se anexó foto del reporte físico.")
        if (segments.isEmpty()) notes.add("No se agregaron tramos de trabajo.")
        notes.addAll(segments.flatMap { it.systemNotes }.distinct())
        return notes.distinct()
    }
}
