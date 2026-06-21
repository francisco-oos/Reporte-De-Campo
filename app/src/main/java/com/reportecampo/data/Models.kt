package com.reportecampo.data

enum class ActivityType(val label: String) {
    TENDIDO("Tendido"),
    LEVANTADO("Levantado"),
    ROTACION("Rotación"),
    CHEQUEO("Chequeo / Reparación")
}

enum class MaterialType(val label: String) {
    INOVA("INOVA"),
    AFU("AFU"),
    DFU("DFU"),
    GEOFONO("GEOFONO"),
    BOTELLA("BOTELLA"),
    DISPOSITIVO("DISPOSITIVO")
}

enum class OperationType(val label: String) {
    DEFAULT("Acción principal"),
    TENDIO("Tendió"),
    LEVANTO("Levantó"),
    ROTO("Rotó"),
    CAMBIO_TECNOLOGIA("Cambio de tecnología"),
    RECUPERADO("Recuperado"),
    SIN_ACCION("No había / sin acción")
}

enum class IncidentType(val label: String) {
    NINGUNO("Sin dato extra"),
    ROBADO("Robado"),
    EXTRAVIADO("Extraviado"),
    DANADO("Dañado")
}

enum class PersonCategory(val label: String) {
    CABO("Cabo"),
    CHECADOR("Checador"),
    GESTOR("Gestor"),
    OBRERO("Obrero")
}

data class EquipmentCount(
    val inova: Int = 0,
    val afu: Int = 0,
    val dfu: Int = 0,
    val geofono: Int = 0,
    val botella: Int = 0,
    val dispositivo: Int = 0,
    val estaca: Int = 0
) {
    fun plus(other: EquipmentCount): EquipmentCount = EquipmentCount(
        inova = inova + other.inova,
        afu = afu + other.afu,
        dfu = dfu + other.dfu,
        geofono = geofono + other.geofono,
        botella = botella + other.botella,
        dispositivo = dispositivo + other.dispositivo,
        estaca = estaca + other.estaca
    )
}

data class EquipmentAssigned(
    val cellphone: String = "",
    val radioSerial: String = "",
    val tabletEconomicNumber: String = "",
    val sercelTabletSerial: String = "",
    val fieldMonitorSerial: String = "",
    val digitalSignature: String = ""
)

data class StakeOperation(
    val line: Int,
    val stake: Int,
    val operationType: OperationType,
    val materialType: MaterialType,
    val fromMaterialType: MaterialType? = null,
    val toMaterialType: MaterialType? = null,
    val liftedGeophoneCount: Int = 0,
    val tendedGeophoneCount: Int = 0,
    val liftedDeviceCount: Int = 0,
    val tendedDeviceCount: Int = 0,
    val recoveredSerial: String = "",
    val incidentType: IncidentType = IncidentType.NINGUNO,
    val isDefault: Boolean = true,
    val note: String = ""
)

data class WorkSegment(
    val activityType: ActivityType,
    val materialType: MaterialType,
    val lineOriginal: Int,
    val initialStakeOriginal: Int,
    val finalStakeOriginal: Int,
    val line: Int,
    val initialStake: Int,
    val finalStake: Int,
    val wasStakeRangeCorrected: Boolean,
    val stakeStep: Int,
    val calculatedQuantity: Int,
    val operations: List<StakeOperation>,
    val systemNotes: List<String> = emptyList()
)

data class FieldCapture(
    val projectName: String,
    val appVersion: String,
    val date: String,
    val personCategory: PersonCategory,
    val employeeNumber: String,
    val cabo: String,
    val stakeStep: Int,
    val calculatedStakeCount: Int,
    val segments: List<WorkSegment>,
    val tended: EquipmentCount,
    val lifted: EquipmentCount,
    val rotated: EquipmentCount,
    val technologyChanges: Int,
    val noActionCount: Int,
    val equipmentAssigned: EquipmentAssigned,
    val observations: String,
    val systemNotes: List<String>,
    val physicalReportPhotos: List<String>
)

data class ProjectLines(
    val project: String,
    val brigade: String = "",
    val version: String,
    val updatedAt: String = "",
    val validLines: List<Int>
)
