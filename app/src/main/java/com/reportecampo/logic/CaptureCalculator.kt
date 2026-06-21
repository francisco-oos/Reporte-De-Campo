package com.reportecampo.logic

import com.reportecampo.data.*

data class NormalizedStakeRange(
    val initial: Int,
    val final: Int,
    val corrected: Boolean
)

data class OperationTotals(
    val tended: EquipmentCount,
    val lifted: EquipmentCount,
    val rotated: EquipmentCount,
    val technologyChanges: Int,
    val noActionCount: Int
)

object CaptureCalculator {
    fun normalizeRange(initial: Int, final: Int): NormalizedStakeRange {
        return if (initial <= final) NormalizedStakeRange(initial, final, false)
        else NormalizedStakeRange(final, initial, true)
    }

    fun stakesInRange(initial: Int, final: Int, step: Int): List<Int> {
        if (step <= 0) return emptyList()
        val range = normalizeRange(initial, final)
        val out = mutableListOf<Int>()
        var current = range.initial
        while (current <= range.final) {
            out.add(current)
            current += step
        }
        return out
    }

    fun calculateStakeCount(initial: Int, final: Int, step: Int): Int = stakesInRange(initial, final, step).size

    fun countForMaterial(material: MaterialType, quantity: Int = 1): EquipmentCount {
        return when (material) {
            MaterialType.INOVA -> EquipmentCount(inova = quantity, estaca = quantity)
            MaterialType.AFU -> EquipmentCount(afu = quantity, estaca = quantity)
            MaterialType.DFU -> EquipmentCount(dfu = quantity, estaca = quantity)
            MaterialType.GEOFONO -> EquipmentCount(geofono = quantity, estaca = quantity)
            MaterialType.BOTELLA -> EquipmentCount(botella = quantity, estaca = quantity)
            MaterialType.DISPOSITIVO -> EquipmentCount(dispositivo = quantity, estaca = quantity)
        }
    }

    fun defaultOperationFor(activity: ActivityType): OperationType = when (activity) {
        ActivityType.TENDIDO -> OperationType.TENDIO
        ActivityType.LEVANTADO -> OperationType.LEVANTO
        ActivityType.ROTACION -> OperationType.ROTO
        ActivityType.CHEQUEO -> OperationType.ROTO
    }

    fun operationForStake(segment: WorkSegment, stake: Int): StakeOperation? =
        segment.operations.firstOrNull { it.line == segment.line && it.stake == stake }

    fun totals(segments: List<WorkSegment>): OperationTotals {
        var tended = EquipmentCount()
        var lifted = EquipmentCount()
        var rotated = EquipmentCount()
        var changes = 0
        var noAction = 0
        segments.flatMap { it.operations }.forEach { op ->
            when (op.operationType) {
                OperationType.TENDIO -> tended = tended.plus(countForMaterial(op.materialType))
                OperationType.LEVANTO -> lifted = lifted.plus(countForMaterial(op.materialType))
                OperationType.ROTO -> rotated = rotated.plus(countForMaterial(op.materialType))
                OperationType.CAMBIO_TECNOLOGIA -> {
                    changes += 1
                    op.fromMaterialType?.let { lifted = lifted.plus(countForMaterial(it)) }
                    op.toMaterialType?.let { tended = tended.plus(countForMaterial(it)) }
                }
                OperationType.RECUPERADO -> lifted = lifted.plus(countForMaterial(op.materialType))
                OperationType.SIN_ACCION -> noAction += 1
                OperationType.DEFAULT -> Unit
            }
            if (op.liftedGeophoneCount > 0) lifted = lifted.plus(countForMaterial(MaterialType.GEOFONO, op.liftedGeophoneCount))
            if (op.tendedGeophoneCount > 0) tended = tended.plus(countForMaterial(MaterialType.GEOFONO, op.tendedGeophoneCount))
            if (op.liftedDeviceCount > 0) lifted = lifted.plus(countForMaterial(MaterialType.DISPOSITIVO, op.liftedDeviceCount))
            if (op.tendedDeviceCount > 0) tended = tended.plus(countForMaterial(MaterialType.DISPOSITIVO, op.tendedDeviceCount))
        }
        return OperationTotals(tended, lifted, rotated, changes, noAction)
    }
}
