package com.reportecampo.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.reportecampo.data.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SimplePdfGenerator {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val LEFT = 30f
    private const val RIGHT = 565f
    private const val BOTTOM = 805f
    private const val EVIDENCE_QUALITY = 72

    private data class PdfRow(
        val cabo: String,
        val line: Int,
        val initial: Int,
        val final: Int,
        val inova: Int = 0,
        val afu: Int = 0,
        val dfu: Int = 0,
        val geofonos: Int = 0,
        val botellas: Int = 0,
        val dispositivos: Int = 0,
        val note: String = ""
    )

    fun generate(context: Context, capture: FieldCapture, encryptedPayload: String? = null): File {
        val dir = File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
        val name = capture.cabo.trim().ifBlank { "reporte" }.replace(Regex("[^A-Za-z0-9_-]+"), "_").take(28)
        val file = File(dir, "${name}_${stamp}.pdf")
        val pdf = PdfDocument()
        val writer = PdfWriter(pdf)

        val title = Paint().apply { textSize = 18f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(25, 55, 90) }
        val head = Paint().apply { textSize = 10.5f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(30, 42, 58) }
        val text = Paint().apply { textSize = 8.5f; color = Color.rgb(35, 35, 35) }
        val small = Paint().apply { textSize = 7.5f; color = Color.rgb(65, 65, 65) }

        writer.startPage()
        writer.canvas.drawText("REPORTE DE CAMPO", LEFT, writer.y, title); writer.y += 22f
        writer.canvas.drawText("Proyecto: ${capture.projectName}    Fecha: ${capture.date}    Versión: ${capture.appVersion}", LEFT, writer.y, text); writer.y += 12f
        writer.canvas.drawText("Responsable: ${capture.personCategory.label} | No. empleado: ${capture.employeeNumber} | ${capture.cabo}", LEFT, writer.y, text); writer.y += 12f
        writer.canvas.drawText("Salto de estaca: ${capture.stakeStep}    Tramos capturados: ${capture.segments.size}    Estacas calculadas: ${capture.calculatedStakeCount}", LEFT, writer.y, text); writer.y += 18f

        drawSection(writer, head, text, "TENDIDO", rowsFor(capture, OperationType.TENDIO))
        drawSection(writer, head, text, "LEVANTADO", rowsFor(capture, OperationType.LEVANTO))
        drawSection(writer, head, text, "ROTACIÓN / CHEQUEO", rowsFor(capture, OperationType.ROTO))
        drawSection(writer, head, text, "CAMBIO DE TECNOLOGÍA", changeRows(capture))
        drawSection(writer, head, text, "RECUPERADO", rowsFor(capture, OperationType.RECUPERADO))
        drawNoAction(writer, head, text, capture)
        drawIncidents(writer, head, text, capture)

        writer.ensure(120f)
        drawBoxTitle(writer, "EQUIPO ASIGNADO", head)
        writer.canvas.drawText("Radio: ${capture.equipmentAssigned.radioSerial.ifBlank { "N/A" }}", LEFT + 10f, writer.y, text); writer.y += 10f
        writer.canvas.drawText("No. económico tableta: ${capture.equipmentAssigned.tabletEconomicNumber.ifBlank { "N/A" }}", LEFT + 10f, writer.y, text); writer.y += 10f
        writer.canvas.drawText("Tableta Sercel: ${capture.equipmentAssigned.sercelTabletSerial.ifBlank { "N/A" }}", LEFT + 10f, writer.y, text); writer.y += 10f
        writer.canvas.drawText("Field Monitor: ${capture.equipmentAssigned.fieldMonitorSerial.ifBlank { "N/A" }}", LEFT + 10f, writer.y, text); writer.y += 14f

        writer.canvas.drawText("Firma digital:", LEFT + 10f, writer.y, head); writer.y += 6f
        if (capture.equipmentAssigned.digitalSignature.isNotBlank()) {
            runCatching {
                val sign = BitmapFactory.decodeFile(capture.equipmentAssigned.digitalSignature)
                if (sign != null) {
                    val scaled = scaleInside(sign, 185, 55)
                    writer.canvas.drawBitmap(scaled, LEFT + 10f, writer.y, null)
                    writer.y += scaled.height + 8f
                }
            }
        } else {
            writer.canvas.drawText("Sin firma", LEFT + 10f, writer.y, text); writer.y += 12f
        }

        if (capture.observations.isNotBlank()) {
            writer.ensure(55f)
            drawBoxTitle(writer, "OBSERVACIONES", head)
            wrap(capture.observations, 110).take(4).forEach { line -> writer.canvas.drawText(line, LEFT + 10f, writer.y, text); writer.y += 10f }
        }

        writer.ensure(35f)
        drawBoxTitle(writer, "EVIDENCIAS", head)
        writer.canvas.drawText("Fotos del reporte físico anexadas: ${capture.physicalReportPhotos.size}", LEFT + 10f, writer.y, text); writer.y += 12f
        writer.canvas.drawText("Las evidencias se muestran en hoja(s) aparte para mayor visibilidad.", LEFT + 10f, writer.y, small); writer.y += 12f

        capture.physicalReportPhotos.forEachIndexed { index, path ->
            drawEvidencePage(writer, path, index + 1, capture.physicalReportPhotos.size, title, text)
        }

        writer.finish()
        file.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        if (!encryptedPayload.isNullOrBlank()) appendEncryptedPayload(file, encryptedPayload)
        return file
    }

    private class PdfWriter(private val pdf: PdfDocument) {
        lateinit var page: PdfDocument.Page
        lateinit var canvas: Canvas
        var pageNumber = 0
        var y = 36f

        fun startPage() {
            pageNumber += 1
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
            canvas = page.canvas
            y = 36f
        }

        fun ensure(height: Float) {
            if (y + height > BOTTOM) newPage()
        }

        fun newPage() {
            pdf.finishPage(page)
            startPage()
        }

        fun finish() {
            pdf.finishPage(page)
        }
    }

    private fun drawSection(writer: PdfWriter, head: Paint, text: Paint, title: String, rows: List<PdfRow>) {
        if (rows.isEmpty()) return
        val rowHeight = 13f
        val notesExtra = rows.count { it.note.isNotBlank() } * 9f
        val estimated = 34f + (rows.size.coerceAtMost(24).toFloat() * rowHeight) + notesExtra
        writer.ensure(estimated)

        val startY = writer.y
        drawBoxTitle(writer, title, head)
        val headerY = writer.y
        val fill = Paint().apply { style = Paint.Style.FILL; color = Color.rgb(236, 242, 248) }
        writer.canvas.drawRect(LEFT + 2f, headerY - 9f, RIGHT - 2f, headerY + 3f, fill)
        writer.canvas.drawText("CABO", LEFT + 6f, headerY, head)
        writer.canvas.drawText("LINEA", 166f, headerY, head)
        writer.canvas.drawText("INICIAL", 214f, headerY, head)
        writer.canvas.drawText("FINAL", 262f, headerY, head)
        writer.canvas.drawText("INOVA", 306f, headerY, head)
        writer.canvas.drawText("AFU", 348f, headerY, head)
        writer.canvas.drawText("DFU", 386f, headerY, head)
        writer.canvas.drawText("GEOF.", 423f, headerY, head)
        writer.canvas.drawText("BOT.", 467f, headerY, head)
        writer.canvas.drawText("DISP.", 508f, headerY, head)
        writer.y += 13f

        rows.forEach { r ->
            writer.ensure(25f)
            writer.canvas.drawText(r.cabo.take(22), LEFT + 6f, writer.y, text)
            writer.canvas.drawText(r.line.toString(), 168f, writer.y, text)
            writer.canvas.drawText(r.initial.toString(), 216f, writer.y, text)
            writer.canvas.drawText(r.final.toString(), 264f, writer.y, text)
            writer.canvas.drawText(blankZero(r.inova), 312f, writer.y, text)
            writer.canvas.drawText(blankZero(r.afu), 352f, writer.y, text)
            writer.canvas.drawText(blankZero(r.dfu), 390f, writer.y, text)
            writer.canvas.drawText(blankZero(r.geofonos), 430f, writer.y, text)
            writer.canvas.drawText(blankZero(r.botellas), 472f, writer.y, text)
            writer.canvas.drawText(blankZero(r.dispositivos), 514f, writer.y, text)
            writer.y += rowHeight
            if (r.note.isNotBlank()) {
                writer.canvas.drawText("Nota: ${r.note}".take(120), LEFT + 16f, writer.y, text)
                writer.y += 9f
            }
        }
        writer.y += 6f
        drawFrame(writer.canvas, startY - 14f, writer.y - startY + 18f)
        writer.y += 8f
    }

    private fun drawNoAction(writer: PdfWriter, head: Paint, text: Paint, capture: FieldCapture) {
        val rows = capture.segments.flatMap { it.operations }.filter { it.operationType == OperationType.SIN_ACCION }
        if (rows.isEmpty()) return
        writer.ensure(42f + rows.take(10).size * 10f)
        val startY = writer.y
        drawBoxTitle(writer, "NO HABÍA / SIN ACCIÓN", head)
        writer.canvas.drawText("Total: ${rows.size} estaca(s)", LEFT + 10f, writer.y, text); writer.y += 12f
        rows.take(10).forEach { op ->
            writer.canvas.drawText("L${op.line} E${op.stake}: ${op.note.ifBlank { "Sin comentario" }}".take(115), LEFT + 10f, writer.y, text); writer.y += 10f
        }
        drawFrame(writer.canvas, startY - 14f, writer.y - startY + 16f)
        writer.y += 10f
    }

    private fun drawIncidents(writer: PdfWriter, head: Paint, text: Paint, capture: FieldCapture) {
        val rows = capture.segments.flatMap { it.operations }.filter { it.incidentType != IncidentType.NINGUNO }
        if (rows.isEmpty()) return
        writer.ensure(42f + rows.take(10).size * 10f)
        val startY = writer.y
        drawBoxTitle(writer, "DATOS EXTRA", head)
        rows.take(10).forEach { op ->
            writer.canvas.drawText("L${op.line} E${op.stake}: ${op.incidentType.label} ${op.note}".take(115), LEFT + 10f, writer.y, text); writer.y += 10f
        }
        drawFrame(writer.canvas, startY - 14f, writer.y - startY + 16f)
        writer.y += 10f
    }

    private fun drawEvidencePage(writer: PdfWriter, path: String, index: Int, total: Int, title: Paint, text: Paint) {
        writer.newPage()
        writer.canvas.drawText("EVIDENCIA FÍSICA $index DE $total", LEFT, writer.y, title); writer.y += 18f
        writer.canvas.drawText("Foto del reporte físico anexado por el personal", LEFT, writer.y, text); writer.y += 18f
        runCatching {
            val bmp = evidenceBitmap(path) ?: return@runCatching
            val scaled = scaleInside(bmp, 520, 690)
            val x = (PAGE_W - scaled.width) / 2f
            writer.canvas.drawBitmap(scaled, x, writer.y, null)
        }.onFailure {
            writer.canvas.drawText("No se pudo cargar la evidencia: $path", LEFT, writer.y, text)
        }
    }

    private fun drawBoxTitle(writer: PdfWriter, title: String, head: Paint) {
        writer.canvas.drawText(title, LEFT + 8f, writer.y, head)
        writer.y += 14f
    }

    private fun drawFrame(canvas: Canvas, y: Float, h: Float) {
        val stroke = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 1.1f; color = Color.rgb(170, 185, 200) }
        canvas.drawRect(LEFT, y, RIGHT, y + h, stroke)
    }

    private fun rowsFor(capture: FieldCapture, type: OperationType): List<PdfRow> {
        val rows = mutableListOf<PdfRow>()
        capture.segments.forEach { segment ->
            segment.operations.filter { it.operationType == type }.forEach { op ->
                rows.add(rowForOperation(capture.cabo, op, op.materialType))
            }
        }
        return collapse(rows)
    }

    private fun changeRows(capture: FieldCapture): List<PdfRow> {
        val rows = mutableListOf<PdfRow>()
        capture.segments.flatMap { it.operations }.filter { it.operationType == OperationType.CAMBIO_TECNOLOGIA }.forEach { op ->
            val from = op.fromMaterialType
            val to = op.toMaterialType
            if (from != null) rows.add(rowForOperation(capture.cabo, op, from, prefix = "Levantó por cambio"))
            if (to != null) rows.add(rowForOperation(capture.cabo, op, to, prefix = "Tendió por cambio"))
        }
        return collapse(rows)
    }

    private fun rowForOperation(cabo: String, op: StakeOperation, material: MaterialType, prefix: String = ""): PdfRow {
        val base = when (material) {
            MaterialType.INOVA -> PdfRow(cabo, op.line, op.stake, op.stake, inova = 1)
            MaterialType.AFU -> PdfRow(cabo, op.line, op.stake, op.stake, afu = 1)
            MaterialType.DFU -> PdfRow(cabo, op.line, op.stake, op.stake, dfu = 1)
            MaterialType.GEOFONO -> PdfRow(cabo, op.line, op.stake, op.stake, geofonos = 1)
            MaterialType.BOTELLA -> PdfRow(cabo, op.line, op.stake, op.stake, botellas = 1)
            MaterialType.DISPOSITIVO -> PdfRow(cabo, op.line, op.stake, op.stake, dispositivos = 1)
        }
        val noteParts = listOfNotNull(
            prefix.ifBlank { null },
            if (op.recoveredSerial.isNotBlank()) "Serie: ${op.recoveredSerial}" else null,
            if (op.incidentType != IncidentType.NINGUNO) op.incidentType.label else null,
            op.note.ifBlank { null }
        )
        return base.copy(
            geofonos = base.geofonos + op.liftedGeophoneCount + op.tendedGeophoneCount,
            dispositivos = base.dispositivos + op.liftedDeviceCount + op.tendedDeviceCount,
            note = noteParts.joinToString(" | ")
        )
    }

    private fun collapse(rows: List<PdfRow>): List<PdfRow> = rows
        .groupBy { listOf(it.cabo, it.line.toString(), it.note) }
        .map { (_, group) ->
            val sorted = group.sortedBy { it.initial }
            PdfRow(
                cabo = sorted.first().cabo,
                line = sorted.first().line,
                initial = sorted.minOf { it.initial },
                final = sorted.maxOf { it.final },
                inova = sorted.sumOf { it.inova },
                afu = sorted.sumOf { it.afu },
                dfu = sorted.sumOf { it.dfu },
                geofonos = sorted.sumOf { it.geofonos },
                botellas = sorted.sumOf { it.botellas },
                dispositivos = sorted.sumOf { it.dispositivos },
                note = sorted.first().note
            )
        }.sortedWith(compareBy<PdfRow> { it.line }.thenBy { it.initial })

    private fun appendEncryptedPayload(file: File, encryptedPayload: String) {
        file.appendText("\n%RCF_PAYLOAD_BEGIN\n")
        file.appendText(encryptedPayload.replace("\r", ""))
        file.appendText("\n%RCF_PAYLOAD_END\n")
    }

    private fun evidenceBitmap(path: String): Bitmap? {
        val original = BitmapFactory.decodeFile(path) ?: return null
        val scaled = scaleInside(original, 1600, 1600)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, EVIDENCE_QUALITY, out)
        val bytes = out.toByteArray()
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    private fun blankZero(value: Int): String = if (value == 0) "" else value.toString()
    private fun wrap(s: String, max: Int): List<String> = s.chunked(max)
    private fun scaleInside(src: Bitmap, maxW: Int, maxH: Int): Bitmap {
        val ratio = minOf(maxW.toFloat() / src.width, maxH.toFloat() / src.height, 1f)
        val w = (src.width * ratio).toInt().coerceAtLeast(1)
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }
}
