package com.reportecampo

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.*
import androidx.core.content.FileProvider
import com.reportecampo.config.ProjectConfig
import com.reportecampo.data.*
import com.reportecampo.logic.CaptureCalculator
import com.reportecampo.logic.CaptureValidator
import com.reportecampo.pdf.SimplePdfGenerator
import com.reportecampo.storage.ProjectLinesStore
import com.reportecampo.storage.ReportJsonExporter
import com.reportecampo.storage.CryptoManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var lines: ProjectLines
    private val photos = mutableListOf<String>()
    private val segments = mutableListOf<WorkSegment>()
    private val selectedStakes = mutableSetOf<StakeKey>()
    private var pendingPhotoFile: File? = null
    private var multiSelectEnabled = false

    private lateinit var screenHost: LinearLayout
    private lateinit var titleText: TextView
    private lateinit var statusText: TextView
    private lateinit var summaryText: TextView
    private lateinit var photoStatus: TextView
    private lateinit var backButton: Button
    private lateinit var nextButton: Button

    private lateinit var categorySpinner: Spinner
    private lateinit var employeeNumber: EditText
    private lateinit var cabo: EditText
    private lateinit var cellphone: EditText
    private lateinit var radioSerial: EditText
    private lateinit var tabletEconomic: EditText
    private lateinit var sercelTablet: EditText
    private lateinit var fieldMonitor: EditText
    private lateinit var signaturePad: SignaturePadView
    private lateinit var observations: EditText

    private lateinit var activitySpinner: Spinner
    private lateinit var materialSpinner: Spinner
    private lateinit var lineInput: EditText
    private lateinit var initialStake: EditText
    private lateinit var finalStake: EditText

    private var editingSegmentIndex: Int? = null
    private var step = 0
    private var profilePrefilled = false
    private var loadedProfile: LocalProfile? = null
    private val reqImportLines = 1001
    private val reqTakePhoto = 1002
    private val reqPickPhoto = 1003

    data class StakeKey(val segmentIndex: Int, val stake: Int)

    data class LocalProfile(
        val categoryIndex: Int,
        val employeeNumber: String,
        val name: String,
        val cellphone: String,
        val radioSerial: String,
        val tabletEconomic: String,
        val sercelTablet: String,
        val fieldMonitor: String,
        val lastUsed: Long
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lines = ProjectLinesStore.load(this)
        if (!checkAppAccess()) return
        setContentView(buildShell())
        restoreDraftState()
        showStep(0)
    }

    private fun checkAppAccess(): Boolean {
        val prefs = getSharedPreferences("app_guard", MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val firstWall = prefs.getLong("first_wall_time", 0L)
        val firstElapsed = prefs.getLong("first_elapsed", 0L)
        if (firstWall == 0L) {
            prefs.edit()
                .putLong("first_wall_time", now)
                .putLong("first_elapsed", SystemClock.elapsedRealtime())
                .apply()
        } else {
            val elapsedDelta = SystemClock.elapsedRealtime() - firstElapsed
            val expectedMinimumWall = firstWall + elapsedDelta - 24L * 60L * 60L * 1000L
            if (now < expectedMinimumWall) {
                showBlocked("La fecha/hora del dispositivo parece modificada. Solicite una versión nueva o ajuste la fecha correcta.")
                return false
            }
        }
        val expiry = runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(ProjectConfig.EXPIRATION_DATE)?.time ?: Long.MAX_VALUE
        }.getOrDefault(Long.MAX_VALUE)
        if (now > expiry + 24L * 60L * 60L * 1000L) {
            showBlocked("Esta versión de Reporte de Campo caducó el ${ProjectConfig.EXPIRATION_DATE}.")
            return false
        }
        return true
    }

    private fun showBlocked(message: String) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        root.addView(TextView(this).apply {
            text = "Reporte de Campo"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "\n$message"
            textSize = 16f
            gravity = Gravity.CENTER
        })
        setContentView(root)
    }

    private fun buildShell(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 28, 28, 28)
            setBackgroundColor(Color.rgb(248, 250, 252))
        }
        titleText = TextView(this).apply {
            text = "Reporte de Campo"
            textSize = 23f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(Color.rgb(25, 55, 90))
            setPadding(0, 0, 0, 12)
        }
        root.addView(titleText)
        statusText = TextView(this).apply { textSize = 12.5f; setPadding(0, 0, 0, 12) }
        root.addView(statusText)
        val scroll = ScrollView(this)
        screenHost = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(screenHost)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        backButton = Button(this).apply { text = "Atrás"; setOnClickListener { if (step > 0) showStep(step - 1) } }
        nextButton = Button(this).apply { text = "Siguiente"; setOnClickListener { goNext() } }
        nav.addView(backButton, LinearLayout.LayoutParams(0, -2, 1f))
        nav.addView(nextButton, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(nav)
        return root
    }

    private fun goNext() {
        saveDraftState()
        if (step == 2) {
            if (!addPendingSegmentIfComplete(requireValid = true)) return
            if (segments.isEmpty()) {
                toast("Capture al menos un tramo válido")
                return
            }
        }
        if (step < 5) showStep(step + 1) else exportReport()
    }

    private fun showStep(newStep: Int) {
        step = newStep
        screenHost.removeAllViews()
        refreshStatus()
        if (::backButton.isInitialized) backButton.visibility = if (step == 0) View.GONE else View.VISIBLE
        if (::nextButton.isInitialized) nextButton.text = if (step == 5) "Finalizar" else "Siguiente"
        when (step) {
            0 -> screenProject()
            1 -> screenResponsible()
            2 -> screenSegments()
            3 -> screenStakeMap()
            4 -> screenEquipmentAndPhotos()
            5 -> screenSummary()
        }
    }

    private fun refreshStatus() {
        val brigada = if (lines.brigade.isBlank()) "S/D" else lines.brigade
        val updated = if (lines.updatedAt.isBlank()) lines.version else lines.updatedAt
        statusText.text = "Paso ${step + 1} de 6 | Proyecto: ${lines.project} | Brigada: $brigada | Líneas: ${lines.validLines.size} | Act.: $updated"
    }

    private fun screenProject() {
        screenHost.addView(section("1. Proyecto y líneas"))
        screenHost.addView(help("La app valida únicamente líneas receptoras. Las estacas no se bloquean porque en campo pueden existir puntos no medidos todavía."))
        val brigada = if (lines.brigade.isBlank()) "Sin brigada" else lines.brigade
        val updated = if (lines.updatedAt.isBlank()) lines.version else lines.updatedAt
        screenHost.addView(cardText("Proyecto: ${lines.project}\nBrigada: $brigada\nÚltima actualización: $updated\nLíneas cargadas: ${lines.validLines.size}"))
        screenHost.addView(Button(this).apply { text = "Actualizar líneas desde JSON"; setOnClickListener { openJsonPicker() } })
        if (ProjectConfig.DEBUG_PREFILL_ENABLED) {
            screenHost.addView(Button(this).apply { text = "DEBUG: rellenar datos de prueba"; setOnClickListener { fillDebugData() } })
        }
    }

    private fun screenResponsible() {
        screenHost.addView(section("2. Responsable"))
        screenHost.addView(help("Si esta tableta ya la usó la misma persona, los datos aparecen prellenados. Puede editarlos o tocar No soy yo."))
        if (!::categorySpinner.isInitialized) categorySpinner = Spinner(this)
        categorySpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, PersonCategory.values().map { it.label })
        if (!::employeeNumber.isInitialized) employeeNumber = EditText(this)
        if (!::cabo.isInitialized) cabo = EditText(this)
        if (!profilePrefilled) applyLatestProfile()
        applyDraftFieldsIfAny()

        loadedProfile?.let { profile ->
            screenHost.addView(cardText("Perfil detectado:\n${profile.name}\nNo. empleado: ${profile.employeeNumber}"))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(Button(this).apply { text = "No soy yo"; setOnClickListener { clearCurrentProfileFields(); showStep(1) } }, LinearLayout.LayoutParams(0, -2, 1f))
            if (loadProfiles().size > 1) {
                row.addView(Button(this).apply { text = "Cambiar perfil"; setOnClickListener { showProfileChooser() } }, LinearLayout.LayoutParams(0, -2, 1f))
            }
            screenHost.addView(row)
        }

        screenHost.addView(label("Categoría")); screenHost.addView(categorySpinner)
        attachInput(screenHost, employeeNumber, "Número de empleado", false)
        attachInput(screenHost, cabo, "Nombre", false)
    }

    private fun screenSegments() {
        screenHost.addView(section("3. Tramos trabajados"))
        screenHost.addView(help("Capture línea, estaca inicial y final. Si presiona Siguiente sin dar Agregar tramo, se tomará lo escrito como único tramo."))

        if (!::activitySpinner.isInitialized) activitySpinner = Spinner(this)
        activitySpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, ActivityType.values().map { it.label })
        if (!::materialSpinner.isInitialized) materialSpinner = Spinner(this)
        materialSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, MaterialType.values().filter { it != MaterialType.GEOFONO && it != MaterialType.BOTELLA && it != MaterialType.DISPOSITIVO }.map { it.label })
        screenHost.addView(label("Acción principal del tramo")); screenHost.addView(activitySpinner)
        screenHost.addView(label("Tecnología / material principal")); screenHost.addView(materialSpinner)

        if (!::lineInput.isInitialized) lineInput = EditText(this)
        if (!::initialStake.isInitialized) initialStake = EditText(this)
        if (!::finalStake.isInitialized) finalStake = EditText(this)
        attachInput(screenHost, lineInput, "Línea receptora", true)
        attachInput(screenHost, initialStake, "Estaca inicial", true)
        attachInput(screenHost, finalStake, "Estaca final", true)

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply { text = if (editingSegmentIndex == null) "Agregar tramo" else "Guardar edición"; setOnClickListener { addSegmentFromInputs() } }, LinearLayout.LayoutParams(0, -2, 1f))
        actions.addView(Button(this).apply { text = "Limpiar"; setOnClickListener { clearSegmentInputs() } }, LinearLayout.LayoutParams(0, -2, 1f))
        screenHost.addView(actions)

        summaryText = TextView(this).apply { textSize = 14f; setPadding(0, 20, 0, 12) }
        screenHost.addView(summaryText)
        updateSegmentListWithButtons()
    }

    private fun screenStakeMap() {
        addPendingSegmentIfComplete()
        screenHost.addView(section("4. Mapa de estacas"))
        screenHost.addView(help("Todas las estacas toman la acción principal por default. Toque una estaca para cambiar solo esa. Active selección múltiple solo cuando varias estacas tengan exactamente la misma acción."))

        val switch = Switch(this).apply {
            text = "Seleccionar varias estacas"
            isChecked = multiSelectEnabled
            setOnCheckedChangeListener { _, checked -> multiSelectEnabled = checked; selectedStakes.clear(); showStep(3) }
        }
        screenHost.addView(switch)

        if (multiSelectEnabled) {
            screenHost.addView(TextView(this).apply {
                text = "Seleccionadas: ${selectedStakes.size}"
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 4, 0, 8)
            })
            if (selectedStakes.isNotEmpty()) {
                screenHost.addView(Button(this).apply {
                    text = "Aplicar acción a ${selectedStakes.size} estaca(s)"
                    setOnClickListener { showActionDialog(selectedStakes.toList()) }
                })
            }
        }

        screenHost.addView(colorLegend())
        if (segments.isEmpty()) {
            screenHost.addView(help("No hay tramos. Regrese y capture al menos uno."))
            return
        }

        segments.forEachIndexed { segmentIndex, segment ->
            screenHost.addView(section("Línea ${segment.line} | ${segment.initialStake}-${segment.finalStake} | ${segment.activityType.label} ${segment.materialType.label}"))
            val grid = GridLayout(this).apply {
                columnCount = 3
                setPadding(0, 6, 0, 18)
            }
            segment.operations.sortedByDescending { it.stake }.forEach { op ->
                val key = StakeKey(segmentIndex, op.stake)
                grid.addView(stakeButton(key, op))
            }
            screenHost.addView(grid)
        }
    }

    private fun screenEquipmentAndPhotos() {
        screenHost.addView(section("5. Equipo, firma y evidencia"))
        screenHost.addView(help("Capture equipo usado, firme y tome foto del reporte físico. La foto del reporte físico es obligatoria para cerrar el reporte."))
        if (!::radioSerial.isInitialized) radioSerial = EditText(this)
        if (!::tabletEconomic.isInitialized) tabletEconomic = EditText(this)
        if (!::sercelTablet.isInitialized) sercelTablet = EditText(this)
        if (!::fieldMonitor.isInitialized) fieldMonitor = EditText(this)
        if (!::signaturePad.isInitialized) signaturePad = SignaturePadView(this)
        applyEquipmentFromProfileIfBlank()
        applyDraftFieldsIfAny()
        attachInput(screenHost, radioSerial, "Serie de radio", false)
        attachInput(screenHost, tabletEconomic, "Número económico de tableta", false)
        attachInput(screenHost, sercelTablet, "Serie de tableta Sercel", false)
        attachInput(screenHost, fieldMonitor, "Serie Field Monitor", false)
        screenHost.addView(label("Firma con dedo"))
        if (signaturePad.parent != null) (signaturePad.parent as LinearLayout).removeView(signaturePad)
        screenHost.addView(signaturePad, LinearLayout.LayoutParams(-1, 260))
        screenHost.addView(Button(this).apply { text = "Limpiar firma"; setOnClickListener { signaturePad.clear() } })
        val photoRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        photoRow.addView(Button(this).apply { text = "Tomar foto"; setOnClickListener { takePhoto() } }, LinearLayout.LayoutParams(0, -2, 1f))
        photoRow.addView(Button(this).apply { text = "Subir foto"; setOnClickListener { pickPhotoFromFiles() } }, LinearLayout.LayoutParams(0, -2, 1f))
        screenHost.addView(photoRow)
        photoStatus = TextView(this).apply { text = "Fotos anexadas: ${photos.size}"; setPadding(0, 8, 0, 12) }
        screenHost.addView(photoStatus)
        screenHost.addView(photoThumbnailsView())
        if (!::observations.isInitialized) observations = EditText(this).apply { minLines = 3; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE }
        attachInput(screenHost, observations, "Observaciones", false, single = false)
    }

    private fun screenSummary() {
        screenHost.addView(section("6. Resumen y cierre"))
        screenHost.addView(help("Estos totales deben coincidir con su reporte físico y con lo entregado en taller."))
        summaryText = TextView(this).apply { textSize = 14f; setPadding(0, 8, 0, 16) }
        screenHost.addView(summaryText)
        val capture = currentCapture(showErrors = false)
        summaryText.text = if (capture != null) buildSummary(capture, includePaths = false) else "Faltan datos para generar resumen."
        screenHost.addView(Button(this).apply { text = "Confirmar y generar reporte"; setOnClickListener { exportReport() } })
    }

    private fun addPendingSegmentIfComplete(requireValid: Boolean = false): Boolean {
        if (!::lineInput.isInitialized || !::initialStake.isInitialized || !::finalStake.isInitialized) return true
        val hasText = lineInput.text.toString().isNotBlank() || initialStake.text.toString().isNotBlank() || finalStake.text.toString().isNotBlank()
        return if (hasText) addSegmentFromInputs(silent = true, requireValid = requireValid) else true
    }

    private fun addSegmentFromInputs(silent: Boolean = false, requireValid: Boolean = true): Boolean {
        val lineValue = lineInput.text.toString().toIntOrNull()
        val initialText = initialStake.text.toString().trim()
        val finalText = finalStake.text.toString().trim()
        val initial = initialText.toIntOrNull() ?: finalText.toIntOrNull()
        val final = finalText.toIntOrNull() ?: initial
        if (lineValue == null || initial == null || final == null) {
            if (!silent || requireValid) toast("Capture línea y al menos una estaca")
            return false
        }
        if (!lines.validLines.contains(lineValue)) {
            toast("La línea $lineValue no está permitida para este proyecto. Corrija la línea o actualice el archivo de líneas.")
            return false
        }
        val allowedMainMaterials = MaterialType.values().filter { it != MaterialType.GEOFONO && it != MaterialType.BOTELLA && it != MaterialType.DISPOSITIVO }
        val activity = ActivityType.values()[activitySpinner.selectedItemPosition]
        val material = allowedMainMaterials[materialSpinner.selectedItemPosition]
        val range = CaptureCalculator.normalizeRange(initial, final)
        val stakes = CaptureCalculator.stakesInRange(initial, final, ProjectConfig.STAKE_STEP)
        val notes = CaptureValidator.notesForSegment(lineValue, lines.validLines, initial, final, range.corrected)
        val defaultOp = CaptureCalculator.defaultOperationFor(activity)
        val operations = stakes.map { stake -> StakeOperation(lineValue, stake, defaultOp, material, isDefault = true) }
        val segment = WorkSegment(activity, material, lineValue, initial, final, lineValue, range.initial, range.final, range.corrected, ProjectConfig.STAKE_STEP, stakes.size, operations, notes)
        val editIndex = editingSegmentIndex
        if (editIndex != null && editIndex in segments.indices) segments[editIndex] = segment else segments.add(segment)
        clearSegmentInputs()
        saveDraftState()
        if (!silent) {
            toast(if (editIndex == null) "Tramo agregado: ${stakes.size} estacas" else "Tramo actualizado")
            if (step == 2) { showStep(2); return true }
        }
        if (::summaryText.isInitialized) updateSegmentListWithButtons()
        return true
    }

    private fun clearSegmentInputs() {
        lineInput.text.clear(); initialStake.text.clear(); finalStake.text.clear(); editingSegmentIndex = null
    }

    private fun updateSegmentListWithButtons() {
        summaryText.text = if (segments.isEmpty()) "Aún no hay tramos agregados." else "Tramos agregados: ${segments.size}"
        // Remove old dynamic list by rebuilding the screen list below the summary only through current screen refresh simplicity.
        if (step != 2) return
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 8, 0, 8) }
        segments.forEachIndexed { index, s ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 8, 0, 8) }
            row.addView(TextView(this).apply { text = "${index + 1}. ${s.activityType.label} | ${s.materialType.label} | L${s.line} | ${s.initialStake}-${s.finalStake} | ${s.calculatedQuantity} estacas"; textSize = 14f })
            val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            buttons.addView(Button(this).apply { text = "Editar"; setOnClickListener { loadSegmentForEdit(index) } }, LinearLayout.LayoutParams(0, -2, 1f))
            buttons.addView(Button(this).apply { text = "Eliminar"; setOnClickListener { segments.removeAt(index); saveDraftState(); showStep(2) } }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(buttons)
            listBox.addView(row)
        }
        screenHost.addView(listBox)
    }

    private fun loadSegmentForEdit(index: Int) {
        val s = segments[index]
        editingSegmentIndex = index
        activitySpinner.setSelection(ActivityType.values().indexOf(s.activityType))
        val allowedMainMaterials = MaterialType.values().filter { it != MaterialType.GEOFONO && it != MaterialType.BOTELLA && it != MaterialType.DISPOSITIVO }
        materialSpinner.setSelection(allowedMainMaterials.indexOf(s.materialType).coerceAtLeast(0))
        lineInput.setText(s.lineOriginal.toString())
        initialStake.setText(s.initialStakeOriginal.toString())
        finalStake.setText(s.finalStakeOriginal.toString())
        toast("Editando tramo ${index + 1}. Cambie datos y presione Guardar edición.")
    }

    private fun stakeButton(key: StakeKey, op: StakeOperation): TextView {
        val selected = selectedStakes.contains(key)
        val text = if (selected) "✓ ${op.stake}" else op.stake.toString()
        return TextView(this).apply {
            this.text = text
            gravity = Gravity.CENTER
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setBackgroundColor(if (selected) Color.rgb(80, 40, 110) else colorForOperation(op.operationType))
            setPadding(10, 12, 10, 12)
            val lp = GridLayout.LayoutParams().apply { width = 180; height = 86; setMargins(8, 8, 8, 8) }
            layoutParams = lp
            setOnClickListener {
                if (multiSelectEnabled) {
                    if (selectedStakes.contains(key)) selectedStakes.remove(key) else selectedStakes.add(key)
                    showStep(3)
                } else {
                    showActionDialog(listOf(key))
                }
            }
        }
    }

    private fun showActionDialog(keys: List<StakeKey>) {
        val actions = listOf(
            OperationType.LEVANTO,
            OperationType.TENDIO,
            OperationType.ROTO,
            OperationType.CAMBIO_TECNOLOGIA,
            OperationType.RECUPERADO,
            OperationType.SIN_ACCION
        )
        AlertDialog.Builder(this)
            .setTitle(if (keys.size == 1) "¿Qué hizo en esta estaca?" else "¿Qué hizo en estas ${keys.size} estacas?")
            .setItems(actions.map { it.label }.toTypedArray()) { _, which ->
                showActionDetailsDialog(keys, actions[which])
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun showActionDetailsDialog(keys: List<StakeKey>, action: OperationType) {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 12, 24, 4) }
        val max = keys.size
        val mainMaterials = MaterialType.values().filter { it != MaterialType.GEOFONO && it != MaterialType.BOTELLA && it != MaterialType.DISPOSITIVO }
        val materialSpinnerDialog = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, mainMaterials.map { it.label }) }
        val fromSpinner = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, mainMaterials.map { it.label }) }
        val toSpinner = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, mainMaterials.map { it.label }) }
        val liftedGeoCount = numberInput("0 - máximo $max", "0")
        val tendedGeoCount = numberInput("0 - máximo $max", "0")
        val liftedDeviceCount = numberInput("0 - máximo $max", "0")
        val tendedDeviceCount = numberInput("0 - máximo $max", "0")
        val recoveredSerial = EditText(this).apply { hint = "Serie del nodo recuperado"; setSingleLine(true) }
        val incidentSpinner = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, IncidentType.values().map { it.label }) }
        val note = EditText(this).apply {
            hint = if (action == OperationType.SIN_ACCION) "Comentario obligatorio: explique qué pasó" else "Comentario opcional"
            setSingleLine(false)
            minLines = 2
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }

        root.addView(help("Se aplicará a $max estaca(s). Capture solo lo relacionado con la acción."))
        when (action) {
            OperationType.LEVANTO -> {
                root.addView(label("¿Qué levantó?")); root.addView(materialSpinnerDialog)
                root.addView(label("Geófonos levantados")); root.addView(liftedGeoCount)
                root.addView(label("Arneses / dispositivos levantados")); root.addView(liftedDeviceCount)
            }
            OperationType.TENDIO -> {
                root.addView(label("¿Qué tendió?")); root.addView(materialSpinnerDialog)
                root.addView(label("Geófonos tendidos")); root.addView(tendedGeoCount)
                root.addView(label("Arneses / dispositivos tendidos")); root.addView(tendedDeviceCount)
            }
            OperationType.ROTO -> {
                root.addView(label("¿Qué rotó / checó?")); root.addView(materialSpinnerDialog)
            }
            OperationType.CAMBIO_TECNOLOGIA -> {
                root.addView(label("¿Qué quitó?")); root.addView(fromSpinner)
                root.addView(label("¿Qué puso?")); root.addView(toSpinner)
                root.addView(help("La app contará automáticamente lo quitado como levantado y lo instalado como tendido. Ajuste geófonos/arneses solo cuando aplique."))
                root.addView(label("Geófonos levantados")); root.addView(liftedGeoCount)
                root.addView(label("Geófonos tendidos")); root.addView(tendedGeoCount)
                root.addView(label("Arneses / dispositivos levantados")); root.addView(liftedDeviceCount)
                root.addView(label("Arneses / dispositivos tendidos")); root.addView(tendedDeviceCount)
            }
            OperationType.RECUPERADO -> {
                root.addView(label("¿Qué recuperó?")); root.addView(materialSpinnerDialog)
                root.addView(label("Número de serie del nodo recuperado")); root.addView(recoveredSerial)
                root.addView(label("Geófonos recuperados / levantados")); root.addView(liftedGeoCount)
                root.addView(label("Arneses / dispositivos recuperados")); root.addView(liftedDeviceCount)
            }
            OperationType.SIN_ACCION -> {
                root.addView(help("Use esto cuando no había nodo/equipo, no estaba tendido o no se pudo trabajar esa estaca."))
            }
            OperationType.DEFAULT -> Unit
        }

        if (action != OperationType.SIN_ACCION) {
            root.addView(label("Dato extra (opcional)")); root.addView(incidentSpinner)
        }
        root.addView(label("Comentario")); root.addView(note)

        val dialog = AlertDialog.Builder(this)
            .setTitle(if (max == 1) action.label else "${action.label} a $max estacas")
            .setView(root)
            .setPositiveButton("Guardar", null)
            .setNegativeButton("Cancelar", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val counts = listOf(
                    liftedGeoCount to countFrom(liftedGeoCount),
                    tendedGeoCount to countFrom(tendedGeoCount),
                    liftedDeviceCount to countFrom(liftedDeviceCount),
                    tendedDeviceCount to countFrom(tendedDeviceCount)
                )
                if (counts.any { it.second > max }) {
                    toast("Los números no pueden ser mayores a $max estaca(s)")
                    return@setOnClickListener
                }
                if (action == OperationType.SIN_ACCION && note.text.toString().trim().isBlank()) {
                    toast("Explique en comentario por qué no había / no se pudo trabajar")
                    return@setOnClickListener
                }
                val material = mainMaterials[materialSpinnerDialog.selectedItemPosition.coerceAtLeast(0)]
                val from = mainMaterials[fromSpinner.selectedItemPosition.coerceAtLeast(0)]
                val to = mainMaterials[toSpinner.selectedItemPosition.coerceAtLeast(0)]
                val incident = if (action == OperationType.SIN_ACCION) IncidentType.NINGUNO else IncidentType.values()[incidentSpinner.selectedItemPosition]
                applyActionToKeys(
                    keys = keys,
                    action = action,
                    material = material,
                    from = from,
                    to = to,
                    liftedGeoCount = countFrom(liftedGeoCount),
                    tendedGeoCount = countFrom(tendedGeoCount),
                    liftedDeviceCount = countFrom(liftedDeviceCount),
                    tendedDeviceCount = countFrom(tendedDeviceCount),
                    recoveredSerial = recoveredSerial.text.toString().trim(),
                    incidentType = incident,
                    note = note.text.toString().trim()
                )
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun numberInput(hintText: String, defaultValue: String = "0"): EditText = EditText(this).apply {
        hint = hintText
        setText(defaultValue)
        inputType = InputType.TYPE_CLASS_NUMBER
        setSelectAllOnFocus(true)
    }

    private fun countFrom(edit: EditText): Int = edit.text.toString().toIntOrNull()?.coerceAtLeast(0) ?: 0

    private fun applyActionToKeys(
        keys: List<StakeKey>,
        action: OperationType,
        material: MaterialType,
        from: MaterialType,
        to: MaterialType,
        liftedGeoCount: Int,
        tendedGeoCount: Int,
        liftedDeviceCount: Int,
        tendedDeviceCount: Int,
        recoveredSerial: String,
        incidentType: IncidentType,
        note: String
    ) {
        val orderedKeys = keys.sortedWith(compareBy<StakeKey> { it.segmentIndex }.thenByDescending { it.stake })
        val liftedGeoSet = orderedKeys.take(liftedGeoCount).toSet()
        val tendedGeoSet = orderedKeys.take(tendedGeoCount).toSet()
        val liftedDeviceSet = orderedKeys.take(liftedDeviceCount).toSet()
        val tendedDeviceSet = orderedKeys.take(tendedDeviceCount).toSet()

        orderedKeys.groupBy { it.segmentIndex }.forEach { (segmentIndex, keyList) ->
            if (segmentIndex !in segments.indices) return@forEach
            val segment = segments[segmentIndex]
            val keysForSegment = keyList.toSet()
            val updated = segment.operations.map { op ->
                val key = StakeKey(segmentIndex, op.stake)
                if (key in keysForSegment) {
                    val newMaterial = if (action == OperationType.CAMBIO_TECNOLOGIA) to else material
                    op.copy(
                        operationType = action,
                        materialType = newMaterial,
                        fromMaterialType = if (action == OperationType.CAMBIO_TECNOLOGIA) from else null,
                        toMaterialType = if (action == OperationType.CAMBIO_TECNOLOGIA) to else null,
                        liftedGeophoneCount = if (key in liftedGeoSet) 1 else 0,
                        tendedGeophoneCount = if (key in tendedGeoSet) 1 else 0,
                        liftedDeviceCount = if (key in liftedDeviceSet) 1 else 0,
                        tendedDeviceCount = if (key in tendedDeviceSet) 1 else 0,
                        recoveredSerial = recoveredSerial,
                        incidentType = incidentType,
                        isDefault = false,
                        note = note
                    )
                } else op
            }
            segments[segmentIndex] = segment.copy(operations = updated)
        }
        selectedStakes.clear()
        saveDraftState()
        toast("Acción aplicada")
        showStep(3)
    }

    private fun colorLegend(): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 8, 0, 12) }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        listOf(
            Color.rgb(38, 105, 190) to "Rotó",
            Color.rgb(39, 150, 86) to "Tendió",
            Color.rgb(190, 55, 55) to "Levantó"
        ).forEach { (color, text) -> row1.addView(legendItem(color, text), LinearLayout.LayoutParams(0, -2, 1f)) }
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        listOf(
            Color.rgb(205, 150, 25) to "Cambio",
            Color.rgb(20, 130, 145) to "Recuperado",
            Color.rgb(110, 110, 110) to "No había"
        ).forEach { (color, text) -> row2.addView(legendItem(color, text), LinearLayout.LayoutParams(0, -2, 1f)) }
        box.addView(row1)
        box.addView(row2)
        return box
    }

    private fun legendItem(color: Int, labelText: String): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(4, 4, 4, 4) }
        row.addView(TextView(this).apply {
            text = "●"
            textSize = 18f
            setTextColor(color)
            gravity = Gravity.CENTER
        })
        row.addView(TextView(this).apply {
            text = " $labelText"
            textSize = 12.5f
        })
        return row
    }

    private fun colorForOperation(op: OperationType): Int = when (op) {
        OperationType.TENDIO -> Color.rgb(39, 150, 86)
        OperationType.LEVANTO -> Color.rgb(190, 55, 55)
        OperationType.ROTO -> Color.rgb(38, 105, 190)
        OperationType.CAMBIO_TECNOLOGIA -> Color.rgb(205, 150, 25)
        OperationType.RECUPERADO -> Color.rgb(20, 130, 145)
        OperationType.SIN_ACCION -> Color.rgb(110, 110, 110)
        OperationType.DEFAULT -> Color.rgb(38, 105, 190)
    }

    private fun buildTotalsText(): String {
        val totals = CaptureCalculator.totals(segments)
        val parts = mutableListOf<String>()
        countLine("USTED TENDIÓ", totals.tended)?.let { parts.add(it) }
        countLine("USTED LEVANTÓ", totals.lifted)?.let { parts.add(it) }
        countLine("USTED ROTÓ", totals.rotated)?.let { parts.add(it) }
        if (totals.technologyChanges > 0) parts.add("CAMBIOS DE TECNOLOGÍA: ${totals.technologyChanges}")
        if (totals.noActionCount > 0) parts.add("SIN ACCIÓN / NO HABÍA: ${totals.noActionCount}")
        return if (parts.isEmpty()) "Sin movimientos registrados." else parts.joinToString("\n\n")
    }


    private fun currentCapture(showErrors: Boolean = true): FieldCapture? {
        val category = if (::categorySpinner.isInitialized) PersonCategory.values()[categorySpinner.selectedItemPosition] else PersonCategory.CABO
        val employeeText = if (::employeeNumber.isInitialized) employeeNumber.text.toString().trim() else ""
        val caboText = if (::cabo.isInitialized) cabo.text.toString().trim() else ""
        if (employeeText.isBlank()) { if (showErrors) toast("Falta número de empleado"); return null }
        if (caboText.isBlank()) { if (showErrors) toast("Falta nombre"); return null }
        if (segments.isEmpty()) { if (showErrors) toast("Agrega al menos un tramo"); return null }
        if (photos.isEmpty()) { if (showErrors) toast("Falta foto del reporte físico"); return null }
        val assigned = EquipmentAssigned(
            cellphone = "",
            radioSerial = if (::radioSerial.isInitialized) radioSerial.text.toString().trim() else "",
            tabletEconomicNumber = if (::tabletEconomic.isInitialized) tabletEconomic.text.toString().trim() else "",
            sercelTabletSerial = if (::sercelTablet.isInitialized) sercelTablet.text.toString().trim() else "",
            fieldMonitorSerial = if (::fieldMonitor.isInitialized) fieldMonitor.text.toString().trim() else "",
            digitalSignature = saveSignatureIfAny()
        )
        val totals = CaptureCalculator.totals(segments)
        val notes = CaptureValidator.buildSystemNotes(assigned, segments, photos.size)
        return FieldCapture(
            projectName = ProjectConfig.PROJECT_NAME,
            appVersion = ProjectConfig.APP_VERSION,
            date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
            personCategory = category,
            employeeNumber = employeeText,
            cabo = caboText,
            stakeStep = ProjectConfig.STAKE_STEP,
            calculatedStakeCount = segments.sumOf { it.calculatedQuantity },
            segments = segments.toList(),
            tended = totals.tended,
            lifted = totals.lifted,
            rotated = totals.rotated,
            technologyChanges = totals.technologyChanges,
            noActionCount = totals.noActionCount,
            equipmentAssigned = assigned,
            observations = if (::observations.isInitialized) observations.text.toString().trim() else "",
            systemNotes = notes,
            physicalReportPhotos = photos.toList()
        )
    }

    private fun buildSummary(c: FieldCapture, includePaths: Boolean): String {
        val sb = StringBuilder()
        sb.appendLine("RESUMEN DEL REPORTE")
        sb.appendLine("Responsable: ${c.personCategory.label} ${c.cabo}")
        sb.appendLine("No. empleado: ${c.employeeNumber}")
        sb.appendLine("Fecha: ${c.date}")
        sb.appendLine()
        sb.appendLine("TRAMOS CAPTURADOS")
        c.segments.forEach { s ->
            val corrected = if (s.wasStakeRangeCorrected) " | rango corregido" else ""
            sb.appendLine("• Línea ${s.line}: ${s.initialStake} a ${s.finalStake} (${s.calculatedQuantity} estacas)$corrected")
        }
        val totalsText = buildTotalsText()
        if (totalsText.isNotBlank() && totalsText != "Sin movimientos registrados.") {
            sb.appendLine()
            sb.appendLine("MOVIMIENTOS")
            sb.appendLine(totalsText)
        }
        val changes = c.segments.flatMap { it.operations }.filter { it.operationType == OperationType.CAMBIO_TECNOLOGIA }
        if (changes.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("CAMBIOS DE TECNOLOGÍA")
            changes.groupBy { "${it.fromMaterialType?.label ?: "S/D"} x ${it.toMaterialType?.label ?: "S/D"}" }.forEach { (label, ops) ->
                sb.appendLine("• $label: ${ops.size}")
            }
        }
        val noAction = c.segments.flatMap { it.operations }.filter { it.operationType == OperationType.SIN_ACCION }
        if (noAction.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("NO HABÍA / SIN EQUIPO")
            sb.appendLine("• ${noAction.size} estaca(s)")
        }
        val incidents = c.segments.flatMap { it.operations }.filter { it.incidentType != IncidentType.NINGUNO }
        if (incidents.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("DATOS EXTRA")
            incidents.groupBy { it.incidentType.label }.forEach { (label, ops) -> sb.appendLine("• $label: ${ops.size}") }
        }
        sb.appendLine()
        sb.appendLine("EVIDENCIA")
        sb.appendLine("• Fotos anexadas: ${c.physicalReportPhotos.size}")
        if (c.equipmentAssigned.digitalSignature.isNotBlank()) sb.appendLine("• Firma digital: sí")
        if (includePaths) sb.appendLine("Fotos: ${c.physicalReportPhotos.joinToString()}")
        return sb.toString().trim()
    }

    private fun countLine(label: String, e: EquipmentCount): String? {
        val items = listOfNotNull(
            if (e.inova > 0) "INOVA: ${e.inova}" else null,
            if (e.afu > 0) "AFU: ${e.afu}" else null,
            if (e.dfu > 0) "DFU: ${e.dfu}" else null,
            if (e.geofono > 0) "GEOFONO: ${e.geofono}" else null,
            if (e.botella > 0) "BOTELLA: ${e.botella}" else null,
            if (e.dispositivo > 0) "DISPOSITIVO: ${e.dispositivo}" else null,
            if (e.estaca > 0) "ESTACAS: ${e.estaca}" else null
        )
        return if (items.isEmpty()) null else "$label;" + items.joinToString(" | ")
    }



    private fun saveSignatureIfAny(): String {
        if (!::signaturePad.isInitialized || signaturePad.isBlank()) return ""
        val dir = File(getExternalFilesDir(null), "signatures").apply { mkdirs() }
        val file = File(dir, "firma_${System.currentTimeMillis()}.png")
        signaturePad.saveToFile(file)
        return file.absolutePath
    }

    private fun applyLatestProfile() {
        val profile = loadProfiles().firstOrNull()
        profilePrefilled = true
        loadedProfile = profile
        profile?.let { applyProfile(it) }
    }

    private fun applyProfile(profile: LocalProfile) {
        loadedProfile = profile
        if (::categorySpinner.isInitialized) categorySpinner.setSelection(profile.categoryIndex.coerceIn(0, PersonCategory.values().lastIndex))
        if (::employeeNumber.isInitialized) employeeNumber.setText(profile.employeeNumber)
        if (::cabo.isInitialized) cabo.setText(profile.name)
        if (::radioSerial.isInitialized) radioSerial.setText(profile.radioSerial)
        if (::tabletEconomic.isInitialized) tabletEconomic.setText(profile.tabletEconomic)
        if (::sercelTablet.isInitialized) sercelTablet.setText(profile.sercelTablet)
        if (::fieldMonitor.isInitialized) fieldMonitor.setText(profile.fieldMonitor)
    }

    private fun applyEquipmentFromProfileIfBlank() {
        val profile = loadedProfile ?: return
        if (radioSerial.text.isNullOrBlank()) radioSerial.setText(profile.radioSerial)
        if (tabletEconomic.text.isNullOrBlank()) tabletEconomic.setText(profile.tabletEconomic)
        if (sercelTablet.text.isNullOrBlank()) sercelTablet.setText(profile.sercelTablet)
        if (fieldMonitor.text.isNullOrBlank()) fieldMonitor.setText(profile.fieldMonitor)
    }

    private fun clearCurrentProfileFields() {
        loadedProfile = null
        profilePrefilled = true
        if (::employeeNumber.isInitialized) employeeNumber.text.clear()
        if (::cabo.isInitialized) cabo.text.clear()
        if (::radioSerial.isInitialized) radioSerial.text.clear()
        if (::tabletEconomic.isInitialized) tabletEconomic.text.clear()
        if (::sercelTablet.isInitialized) sercelTablet.text.clear()
        if (::fieldMonitor.isInitialized) fieldMonitor.text.clear()
        toast("Perfil limpiado")
    }

    private fun showProfileChooser() {
        val profiles = loadProfiles()
        if (profiles.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle("Seleccione perfil")
            .setItems(profiles.map { "${it.name} | No. ${it.employeeNumber}" }.toTypedArray()) { _, which ->
                applyProfile(profiles[which])
                showStep(1)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun saveProfileFromCurrentCapture(capture: FieldCapture) {
        val profile = LocalProfile(
            categoryIndex = PersonCategory.values().indexOf(capture.personCategory).coerceAtLeast(0),
            employeeNumber = capture.employeeNumber,
            name = capture.cabo,
            cellphone = capture.equipmentAssigned.cellphone,
            radioSerial = capture.equipmentAssigned.radioSerial,
            tabletEconomic = capture.equipmentAssigned.tabletEconomicNumber,
            sercelTablet = capture.equipmentAssigned.sercelTabletSerial,
            fieldMonitor = capture.equipmentAssigned.fieldMonitorSerial,
            lastUsed = System.currentTimeMillis()
        )
        val remaining = loadProfiles().filterNot { it.employeeNumber == profile.employeeNumber && it.name.equals(profile.name, ignoreCase = true) }
        saveProfiles((listOf(profile) + remaining).take(4))
    }

    private fun loadProfiles(): List<LocalProfile> {
        val raw = getSharedPreferences("local_profiles", MODE_PRIVATE).getString("profiles", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                LocalProfile(
                    categoryIndex = o.optInt("categoryIndex", 0),
                    employeeNumber = o.optString("employeeNumber"),
                    name = o.optString("name"),
                    cellphone = o.optString("cellphone"),
                    radioSerial = o.optString("radioSerial"),
                    tabletEconomic = o.optString("tabletEconomic"),
                    sercelTablet = o.optString("sercelTablet"),
                    fieldMonitor = o.optString("fieldMonitor"),
                    lastUsed = o.optLong("lastUsed", 0L)
                )
            }.filter { it.name.isNotBlank() || it.employeeNumber.isNotBlank() }.sortedByDescending { it.lastUsed }
        }.getOrDefault(emptyList())
    }

    private fun saveProfiles(profiles: List<LocalProfile>) {
        val arr = JSONArray()
        profiles.take(4).forEach { p ->
            arr.put(JSONObject().apply {
                put("categoryIndex", p.categoryIndex)
                put("employeeNumber", p.employeeNumber)
                put("name", p.name)
                put("cellphone", p.cellphone)
                put("radioSerial", p.radioSerial)
                put("tabletEconomic", p.tabletEconomic)
                put("sercelTablet", p.sercelTablet)
                put("fieldMonitor", p.fieldMonitor)
                put("lastUsed", p.lastUsed)
            })
        }
        getSharedPreferences("local_profiles", MODE_PRIVATE).edit().putString("profiles", arr.toString()).apply()
    }


    private fun fillDebugData() {
        runCatching {
            if (!::categorySpinner.isInitialized) categorySpinner = Spinner(this).also {
                it.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, PersonCategory.values().map { c -> c.label })
            }
            categorySpinner.setSelection(PersonCategory.CABO.ordinal)
            if (!::employeeNumber.isInitialized) employeeNumber = EditText(this)
            if (!::cabo.isInitialized) cabo = EditText(this)
            employeeNumber.setText("C-001A")
            cabo.setText("RAYMUNDO GUTIERREZ JIMENEZ")
            if (!::radioSerial.isInitialized) radioSerial = EditText(this)
            if (!::tabletEconomic.isInitialized) tabletEconomic = EditText(this)
            if (!::sercelTablet.isInitialized) sercelTablet = EditText(this)
            if (!::fieldMonitor.isInitialized) fieldMonitor = EditText(this)
            radioSerial.setText("RD-371-08")
            tabletEconomic.setText("TAB-371-02")
            sercelTablet.setText("SERCEL-TAB-05")
            fieldMonitor.setText("FM-371-01")
            segments.clear()
            val activity = ActivityType.ROTACION
            val material = MaterialType.AFU
            val line = 1930
            val initial = 10338
            val final = 10346
            val range = CaptureCalculator.normalizeRange(initial, final)
            val stakes = CaptureCalculator.stakesInRange(initial, final, ProjectConfig.STAKE_STEP)
            val operations = stakes.map { stake -> StakeOperation(line, stake, OperationType.ROTO, material, isDefault = true) }.toMutableList()
            if (operations.isNotEmpty()) operations[0] = operations[0].copy(operationType = OperationType.CAMBIO_TECNOLOGIA, fromMaterialType = MaterialType.AFU, toMaterialType = MaterialType.DFU, materialType = MaterialType.DFU, liftedGeophoneCount = 1, tendedGeophoneCount = 1, isDefault = false, note = "Cambio de prueba")
            if (operations.size > 1) operations[1] = operations[1].copy(operationType = OperationType.SIN_ACCION, isDefault = false, note = "No había nodo en la estaca")
            segments.add(WorkSegment(activity, material, line, initial, final, line, range.initial, range.final, range.corrected, ProjectConfig.STAKE_STEP, stakes.size, operations))
            if (photos.isEmpty()) photos.add(createDebugPhoto().absolutePath)
            saveDraftState()
            toast("Datos de prueba cargados")
            showStep(1)
        }.onFailure { toast("No se pudieron cargar datos DEBUG: ${it.message}") }
    }

    private fun createDebugPhoto(): File {
        val dir = File(externalCacheDir, "photos").apply { mkdirs() }
        val file = File(dir, "debug_reporte_fisico.jpg")
        if (!file.exists()) {
            val bmp = Bitmap.createBitmap(900, 600, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint().apply { color = Color.WHITE }
            canvas.drawRect(0f, 0f, 900f, 600f, paint)
            paint.color = Color.rgb(25, 55, 90)
            paint.textSize = 42f
            paint.typeface = Typeface.DEFAULT_BOLD
            canvas.drawText("REPORTE FÍSICO DEBUG", 80f, 120f, paint)
            paint.textSize = 28f
            paint.typeface = Typeface.DEFAULT
            canvas.drawText("Imagen temporal para pruebas", 80f, 180f, paint)
            file.outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 85, out) }
        }
        return file
    }

    private fun openJsonPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "application/json" }
        startActivityForResult(intent, reqImportLines)
    }

    private fun takePhoto() {
        runCatching {
            val dir = File(externalCacheDir, "photos").apply { mkdirs() }
            val file = File(dir, "reporte_fisico_${System.currentTimeMillis()}.jpg")
            pendingPhotoFile = file
            saveDraftState()
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, uri)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (intent.resolveActivity(packageManager) == null) {
                toast("No se encontró aplicación de cámara. Use Subir foto.")
                return
            }
            startActivityForResult(intent, reqTakePhoto)
        }.onFailure { toast("No se pudo abrir la cámara. Use Subir foto.") }
    }

    private fun pickPhotoFromFiles() {
        runCatching {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivityForResult(intent, reqPickPhoto)
        }.onFailure { toast("No se pudo abrir el selector de fotos") }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            reqImportLines -> data?.data?.let { uri ->
                runCatching { ProjectLinesStore.importFromUri(this, uri) }
                    .onSuccess { lines = it; refreshStatus(); toast("Líneas actualizadas") }
                    .onFailure { toast("No se pudo importar: ${it.message}") }
            }
            reqTakePhoto -> pendingPhotoFile?.let {
                if (it.exists() && it.length() > 0) addPhotoPath(it.absolutePath) else toast("No se guardó la foto")
            }
            reqPickPhoto -> data?.data?.let { uri ->
                runCatching { copyPickedPhoto(uri) }
                    .onSuccess { addPhotoPath(it.absolutePath) }
                    .onFailure { toast("No se pudo anexar la foto") }
            }
        }
    }

    private fun addPhotoPath(path: String) {
        if (!photos.contains(path)) photos.add(path)
        saveDraftState()
        if (::photoStatus.isInitialized) photoStatus.text = "Fotos anexadas: ${photos.size}"
        toast("Foto anexada")
        if (step == 4) showStep(4)
    }

    private fun copyPickedPhoto(uri: Uri): File {
        val dir = File(externalCacheDir, "photos").apply { mkdirs() }
        val file = File(dir, "reporte_fisico_${System.currentTimeMillis()}.jpg")
        contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Sin lectura" }
            file.outputStream().use { output -> input.copyTo(output) }
        }
        return file
    }

    private fun exportReport() {
        val c = currentCapture() ?: return
        val encryptedPayload = CryptoManager.encryptJson(ReportJsonExporter.toJson(c).toString(2))
        val pdf = SimplePdfGenerator.generate(this, c, encryptedPayload)
        saveProfileFromCurrentCapture(c)
        clearDraftState()
        if (::summaryText.isInitialized) summaryText.text = buildSummary(c, includePaths = false) + "\n\nReporte generado correctamente."
        toast("Reporte generado")
        shareGeneratedPdf(pdf)
    }

    private fun shareGeneratedPdf(pdf: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", pdf)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra(Intent.EXTRA_SUBJECT, pdf.nameWithoutExtension)
                putExtra(Intent.EXTRA_TEXT, "Reporte de Campo: ${pdf.name}")
            }
            startActivity(Intent.createChooser(intent, "Compartir reporte"))
        }.onFailure { toast("Reporte generado. No se pudo abrir compartir.") }
    }


    private fun photoThumbnailsView(): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 4, 0, 12) }
        photos.forEachIndexed { index, path ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 6, 0, 6) }
            val image = ImageView(this).apply {
                val bmp = runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
                if (bmp != null) setImageBitmap(Bitmap.createScaledBitmap(bmp, 120, 90, true))
                setBackgroundColor(Color.rgb(230, 235, 240))
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            row.addView(image, LinearLayout.LayoutParams(140, 100))
            row.addView(TextView(this).apply { text = "Foto ${index + 1}"; setPadding(12, 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(Button(this).apply { text = "Quitar"; setOnClickListener { photos.removeAt(index); saveDraftState(); showStep(4) } })
            box.addView(row)
        }
        return box
    }

    override fun onPause() {
        super.onPause()
        saveDraftState()
    }

    private fun saveDraftState() {
        runCatching {
            val root = JSONObject().apply {
                put("photos", JSONArray(photos))
                put("segments", JSONArray().apply { segments.forEach { put(segmentToJson(it)) } })
                put("categoryIndex", if (::categorySpinner.isInitialized) categorySpinner.selectedItemPosition else 0)
                put("employeeNumber", if (::employeeNumber.isInitialized) employeeNumber.text.toString() else "")
                put("cabo", if (::cabo.isInitialized) cabo.text.toString() else "")
                put("radioSerial", if (::radioSerial.isInitialized) radioSerial.text.toString() else "")
                put("tabletEconomic", if (::tabletEconomic.isInitialized) tabletEconomic.text.toString() else "")
                put("sercelTablet", if (::sercelTablet.isInitialized) sercelTablet.text.toString() else "")
                put("fieldMonitor", if (::fieldMonitor.isInitialized) fieldMonitor.text.toString() else "")
                put("observations", if (::observations.isInitialized) observations.text.toString() else "")
                pendingPhotoFile?.absolutePath?.let { put("pendingPhoto", it) }
            }
            getSharedPreferences("draft_capture", MODE_PRIVATE).edit().putString("draft", root.toString()).apply()
        }
    }

    private fun restoreDraftState() {
        runCatching {
            val raw = getSharedPreferences("draft_capture", MODE_PRIVATE).getString("draft", null) ?: return
            val root = JSONObject(raw)
            photos.clear()
            val arrPhotos = root.optJSONArray("photos") ?: JSONArray()
            for (i in 0 until arrPhotos.length()) arrPhotos.optString(i).takeIf { it.isNotBlank() }?.let { photos.add(it) }
            root.optString("pendingPhoto").takeIf { it.isNotBlank() }?.let { pendingPhotoFile = File(it) }
            segments.clear()
            val arrSeg = root.optJSONArray("segments") ?: JSONArray()
            for (i in 0 until arrSeg.length()) segments.add(segmentFromJson(arrSeg.getJSONObject(i)))
        }
    }

    private fun applyDraftFieldsIfAny() {
        runCatching {
            val raw = getSharedPreferences("draft_capture", MODE_PRIVATE).getString("draft", null) ?: return
            val root = JSONObject(raw)
            if (::categorySpinner.isInitialized) categorySpinner.setSelection(root.optInt("categoryIndex", categorySpinner.selectedItemPosition).coerceIn(0, PersonCategory.values().lastIndex))
            if (::employeeNumber.isInitialized && employeeNumber.text.isNullOrBlank()) employeeNumber.setText(root.optString("employeeNumber"))
            if (::cabo.isInitialized && cabo.text.isNullOrBlank()) cabo.setText(root.optString("cabo"))
            if (::radioSerial.isInitialized && radioSerial.text.isNullOrBlank()) radioSerial.setText(root.optString("radioSerial"))
            if (::tabletEconomic.isInitialized && tabletEconomic.text.isNullOrBlank()) tabletEconomic.setText(root.optString("tabletEconomic"))
            if (::sercelTablet.isInitialized && sercelTablet.text.isNullOrBlank()) sercelTablet.setText(root.optString("sercelTablet"))
            if (::fieldMonitor.isInitialized && fieldMonitor.text.isNullOrBlank()) fieldMonitor.setText(root.optString("fieldMonitor"))
            if (::observations.isInitialized && observations.text.isNullOrBlank()) observations.setText(root.optString("observations"))
        }
    }

    private fun clearDraftState() {
        getSharedPreferences("draft_capture", MODE_PRIVATE).edit().remove("draft").apply()
        segments.clear()
        photos.clear()
        selectedStakes.clear()
    }

    private fun segmentToJson(s: WorkSegment): JSONObject = JSONObject().apply {
        put("activityType", s.activityType.name); put("materialType", s.materialType.name)
        put("lineOriginal", s.lineOriginal); put("initialStakeOriginal", s.initialStakeOriginal); put("finalStakeOriginal", s.finalStakeOriginal)
        put("line", s.line); put("initialStake", s.initialStake); put("finalStake", s.finalStake)
        put("wasStakeRangeCorrected", s.wasStakeRangeCorrected); put("stakeStep", s.stakeStep); put("calculatedQuantity", s.calculatedQuantity)
        put("systemNotes", JSONArray(s.systemNotes))
        put("operations", JSONArray().apply { s.operations.forEach { put(operationToJson(it)) } })
    }

    private fun operationToJson(op: StakeOperation): JSONObject = JSONObject().apply {
        put("line", op.line); put("stake", op.stake); put("operationType", op.operationType.name); put("materialType", op.materialType.name)
        put("fromMaterialType", op.fromMaterialType?.name ?: ""); put("toMaterialType", op.toMaterialType?.name ?: "")
        put("liftedGeophoneCount", op.liftedGeophoneCount); put("tendedGeophoneCount", op.tendedGeophoneCount)
        put("liftedDeviceCount", op.liftedDeviceCount); put("tendedDeviceCount", op.tendedDeviceCount)
        put("recoveredSerial", op.recoveredSerial); put("incidentType", op.incidentType.name); put("isDefault", op.isDefault); put("note", op.note)
    }

    private fun segmentFromJson(o: JSONObject): WorkSegment = WorkSegment(
        activityType = enumValueOf(o.optString("activityType", ActivityType.CHEQUEO.name)),
        materialType = enumValueOf(o.optString("materialType", MaterialType.AFU.name)),
        lineOriginal = o.optInt("lineOriginal"), initialStakeOriginal = o.optInt("initialStakeOriginal"), finalStakeOriginal = o.optInt("finalStakeOriginal"),
        line = o.optInt("line"), initialStake = o.optInt("initialStake"), finalStake = o.optInt("finalStake"),
        wasStakeRangeCorrected = o.optBoolean("wasStakeRangeCorrected"), stakeStep = o.optInt("stakeStep", ProjectConfig.STAKE_STEP), calculatedQuantity = o.optInt("calculatedQuantity"),
        operations = mutableListOf<StakeOperation>().apply { val a=o.optJSONArray("operations") ?: JSONArray(); for (i in 0 until a.length()) add(operationFromJson(a.getJSONObject(i))) },
        systemNotes = mutableListOf<String>().apply { val a=o.optJSONArray("systemNotes") ?: JSONArray(); for (i in 0 until a.length()) add(a.optString(i)) }
    )

    private fun operationFromJson(o: JSONObject): StakeOperation = StakeOperation(
        line = o.optInt("line"), stake = o.optInt("stake"),
        operationType = enumValueOf(o.optString("operationType", OperationType.DEFAULT.name)),
        materialType = enumValueOf(o.optString("materialType", MaterialType.AFU.name)),
        fromMaterialType = o.optString("fromMaterialType").takeIf { it.isNotBlank() }?.let { enumValueOf<MaterialType>(it) },
        toMaterialType = o.optString("toMaterialType").takeIf { it.isNotBlank() }?.let { enumValueOf<MaterialType>(it) },
        liftedGeophoneCount = o.optInt("liftedGeophoneCount"), tendedGeophoneCount = o.optInt("tendedGeophoneCount"),
        liftedDeviceCount = o.optInt("liftedDeviceCount"), tendedDeviceCount = o.optInt("tendedDeviceCount"),
        recoveredSerial = o.optString("recoveredSerial"), incidentType = enumValueOf(o.optString("incidentType", IncidentType.NINGUNO.name)),
        isDefault = o.optBoolean("isDefault", true), note = o.optString("note")
    )

    private fun section(text: String) = TextView(this).apply {
        this.text = text
        textSize = 18f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.rgb(25, 55, 90))
        setPadding(0, 10, 0, 8)
    }
    private fun help(text: String) = TextView(this).apply {
        this.text = text
        textSize = 12.5f
        setTextColor(Color.rgb(80, 90, 105))
        setPadding(0, 4, 0, 12)
    }
    private fun label(text: String) = TextView(this).apply { this.text = text; setPadding(0, 12, 0, 4); typeface = Typeface.DEFAULT_BOLD }

    private fun cardText(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 15f
        setTextColor(Color.rgb(35, 45, 60))
        setBackgroundColor(Color.WHITE)
        setPadding(18, 16, 18, 16)
    }

    private fun attachInput(root: LinearLayout, edit: EditText, hint: String, numeric: Boolean, single: Boolean = true) {
        root.addView(label(hint))
        if (edit.parent != null) (edit.parent as LinearLayout).removeView(edit)
        edit.hint = hint
        edit.setSingleLine(single)
        edit.inputType = if (numeric) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED else if (single) InputType.TYPE_CLASS_TEXT else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        root.addView(edit)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}

class SignaturePadView(context: android.content.Context) : View(context) {
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(30, 30, 30)
        strokeWidth = 6f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private var hasInk = false

    init {
        setBackgroundColor(Color.rgb(245, 245, 245))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(160, 160, 160)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRect(2f, 2f, width - 2f, height - 2f, border)
        canvas.drawPath(path, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        disallowParentScroll(true)
        when (event.action) {
            MotionEvent.ACTION_DOWN -> { path.moveTo(event.x, event.y); hasInk = true }
            MotionEvent.ACTION_MOVE -> path.lineTo(event.x, event.y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> disallowParentScroll(false)
        }
        invalidate()
        return true
    }

    private fun disallowParentScroll(disallow: Boolean) {
        var p = parent
        while (p != null) {
            p.requestDisallowInterceptTouchEvent(disallow)
            p = p.parent
        }
    }

    fun clear() {
        path.reset()
        hasInk = false
        invalidate()
    }

    fun isBlank(): Boolean = !hasInk

    fun saveToFile(file: File) {
        val bitmap = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        draw(canvas)
        file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
    }
}