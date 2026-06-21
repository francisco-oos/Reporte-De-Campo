package com.reportecampo.storage

import android.content.Context
import com.reportecampo.data.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object ReportJsonExporter {
    private const val WRITE_DEBUG_JSON = false

    fun export(context: Context, capture: FieldCapture): File {
        val dir = File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
        val safeCabo = capture.cabo.replace(Regex("[^A-Za-z0-9_-]"), "_").take(24)
        val baseName = "reporte_campo_${capture.date}_${safeCabo}"
        val jsonText = toJson(capture).toString(2)

        if (WRITE_DEBUG_JSON) File(dir, "$baseName.debug.json").writeText(jsonText)

        val encrypted = File(dir, "$baseName.rcf")
        encrypted.writeText(CryptoManager.encryptJson(jsonText))
        return encrypted
    }

    fun toJson(c: FieldCapture): JSONObject = JSONObject().apply {
        put("schema", "reporte-campo-v4.8-pdf-secciones-json")
        put("app", "Reporte de Campo")
        put("projectName", c.projectName)
        put("appVersion", c.appVersion)
        put("date", c.date)
        put("personCategory", c.personCategory.name)
        put("personCategoryLabel", c.personCategory.label)
        put("employeeNumber", c.employeeNumber)
        put("cabo", c.cabo)
        put("stakeStep", c.stakeStep)
        put("calculatedStakeCount", c.calculatedStakeCount)
        put("segments", JSONArray(c.segments.map { segmentToJson(it) }))
        put("summary", JSONObject().apply {
            put("tended", countToJson(c.tended))
            put("lifted", countToJson(c.lifted))
            put("rotated", countToJson(c.rotated))
            put("technologyChanges", c.technologyChanges)
            put("noActionCount", c.noActionCount)
        })
        put("reportBuckets", buildReportBuckets(c))
        put("equipmentAssigned", equipmentToJson(c.equipmentAssigned))
        put("observations", c.observations)
        put("systemNotes", JSONArray(c.systemNotes))
        put("physicalReportPhotos", JSONArray(c.physicalReportPhotos))
    }

    private fun buildReportBuckets(c: FieldCapture): JSONObject {
        val buckets = JSONObject()
        fun add(bucket: String, op: StakeOperation, movement: String, material: MaterialType) {
            val arr = buckets.optJSONArray(bucket) ?: JSONArray().also { buckets.put(bucket, it) }
            arr.put(JSONObject().apply {
                put("line", op.line)
                put("stake", op.stake)
                put("movement", movement)
                put("material", material.name)
                put("geophonesLifted", op.liftedGeophoneCount)
                put("geophonesTended", op.tendedGeophoneCount)
                put("devicesLifted", op.liftedDeviceCount)
                put("devicesTended", op.tendedDeviceCount)
                put("recoveredSerial", op.recoveredSerial)
                put("incidentType", op.incidentType.name)
                put("incidentLabel", op.incidentType.label)
                put("note", op.note)
            })
        }
        fun techGroup(material: MaterialType): String = if (material == MaterialType.INOVA) "inova" else "sercel"
        c.segments.flatMap { it.operations }.forEach { op ->
            when (op.operationType) {
                OperationType.TENDIO -> add("tendido_" + techGroup(op.materialType), op, "TENDIO", op.materialType)
                OperationType.LEVANTO -> add("levantado_" + techGroup(op.materialType), op, "LEVANTO", op.materialType)
                OperationType.ROTO -> add("rotacion_" + techGroup(op.materialType), op, "ROTO", op.materialType)
                OperationType.RECUPERADO -> add("recuperado_" + techGroup(op.materialType), op, "RECUPERADO", op.materialType)
                OperationType.CAMBIO_TECNOLOGIA -> {
                    op.fromMaterialType?.let { add("levantado_" + techGroup(it), op, "LEVANTO_POR_CAMBIO", it) }
                    op.toMaterialType?.let { add("tendido_" + techGroup(it), op, "TENDIO_POR_CAMBIO", it) }
                }
                else -> Unit
            }
        }
        return buckets
    }

    private fun segmentToJson(s: WorkSegment): JSONObject = JSONObject().apply {
        put("activityType", s.activityType.name)
        put("materialType", s.materialType.name)
        put("lineOriginal", s.lineOriginal)
        put("line", s.line)
        put("initialStakeOriginal", s.initialStakeOriginal)
        put("finalStakeOriginal", s.finalStakeOriginal)
        put("initialStake", s.initialStake)
        put("finalStake", s.finalStake)
        put("wasStakeRangeCorrected", s.wasStakeRangeCorrected)
        put("stakeStep", s.stakeStep)
        put("calculatedQuantity", s.calculatedQuantity)
        put("operations", JSONArray(s.operations.map { operationToJson(it) }))
        put("systemNotes", JSONArray(s.systemNotes))
    }

    private fun operationToJson(op: StakeOperation): JSONObject = JSONObject().apply {
        put("line", op.line)
        put("stake", op.stake)
        put("operationType", op.operationType.name)
        put("materialType", op.materialType.name)
        put("fromMaterialType", op.fromMaterialType?.name ?: JSONObject.NULL)
        put("toMaterialType", op.toMaterialType?.name ?: JSONObject.NULL)
        put("liftedGeophoneCount", op.liftedGeophoneCount)
        put("tendedGeophoneCount", op.tendedGeophoneCount)
        put("liftedDeviceCount", op.liftedDeviceCount)
        put("tendedDeviceCount", op.tendedDeviceCount)
        put("recoveredSerial", op.recoveredSerial)
        put("incidentType", op.incidentType.name)
        put("incidentLabel", op.incidentType.label)
        put("isDefault", op.isDefault)
        put("note", op.note)
    }

    private fun equipmentToJson(e: EquipmentAssigned): JSONObject = JSONObject().apply {
        put("cellphone", e.cellphone)
        put("radioSerial", e.radioSerial)
        put("tabletEconomicNumber", e.tabletEconomicNumber)
        put("sercelTabletSerial", e.sercelTabletSerial)
        put("fieldMonitorSerial", e.fieldMonitorSerial)
        put("digitalSignature", e.digitalSignature)
        put("hasSercelTablet", e.sercelTabletSerial.isNotBlank())
        put("hasFieldMonitor", e.fieldMonitorSerial.isNotBlank())
    }

    private fun countToJson(e: EquipmentCount): JSONObject = JSONObject().apply {
        put("inova", e.inova)
        put("afu", e.afu)
        put("dfu", e.dfu)
        put("geofono", e.geofono)
        put("botella", e.botella)
        put("dispositivo", e.dispositivo)
        put("estaca", e.estaca)
    }
}
