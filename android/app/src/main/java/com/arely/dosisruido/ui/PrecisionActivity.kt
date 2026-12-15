package com.arely.dosisruido.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.arely.dosisruido.R
import com.arely.dosisruido.calibration.CalibrationRunner
import com.arely.dosisruido.calibration.PrefsProfileStore
import com.arely.dosisruido.capture.AudioCapture
import com.arely.dosisruido.data.AppDatabase
import com.arely.dosisruido.domain.LEVEL_FLOOR_DBA
import com.arely.dosisruido.domain.NOMINAL_FULL_SCALE_SPL_DB
import com.arely.dosisruido.dsp.LevelMeter
import com.arely.dosisruido.precision.LaeqWindow
import com.arely.dosisruido.precision.PRECISION_MIN_WINDOW_S
import com.arely.dosisruido.precision.PrecisionRecord
import com.arely.dosisruido.precision.parseCsv
import com.arely.dosisruido.precision.parseReference
import com.arely.dosisruido.precision.round1
import com.arely.dosisruido.precision.summarize
import com.arely.dosisruido.precision.toCsv
import com.arely.dosisruido.service.MeasurementBus
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Prueba de precisión: la persona pone un sonómetro junto al teléfono, escribe lo que marca, y la app guarda ese
 * valor junto a su propio promedio del mismo tramo. Mide por su cuenta (no es una jornada: no suma dosis ni se
 * envía). Todo queda en el teléfono y se exporta a CSV.
 */
class PrecisionActivity : AppCompatActivity() {

    private lateinit var tvPhone: TextView
    private lateinit var tvNow: TextView
    private lateinit var tvAvg: TextView
    private lateinit var tvAvgInfo: TextView
    private lateinit var tvMessage: TextView
    private lateinit var tvStats: TextView
    private lateinit var tvList: TextView
    private lateinit var etReference: EditText
    private lateinit var etNote: EditText
    private lateinit var btnSave: Button

    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val window = LaeqWindow() // protegido por `lock`
    /** Al escribir, el promedio se congela: los toques junto al micrófono no deben entrar en la comparación. */
    @Volatile private var frozen = false
    private var capture: AudioCapture? = null
    private var meter: LevelMeter? = null
    private var offsetDb: Double? = null
    private var source = "-"
    private var records: List<PrecisionRecord> = emptyList()

    private val file: File get() = File(filesDir, "prueba_precision.csv")
    private val phone: String get() = "${CalibrationRunner.brand} ${CalibrationRunner.model}"

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startCapture() else tvMessage.text = getString(R.string.error_permiso_microfono)
    }

    private val export = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@registerForActivityResult
        val csv = "﻿" + toCsv(records) // la marca BOM hace que Excel lea bien las tildes
        AppDatabase.io.execute {
            val ok = try {
                contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) } != null
            } catch (_: Exception) {
                false
            }
            main.post { tvMessage.text = getString(if (ok) R.string.precision_exportado else R.string.precision_error_exportar) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_precision)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        tvPhone = findViewById(R.id.tvPhone)
        tvNow = findViewById(R.id.tvNow)
        tvAvg = findViewById(R.id.tvAvg)
        tvAvgInfo = findViewById(R.id.tvAvgInfo)
        tvMessage = findViewById(R.id.tvMessage)
        tvStats = findViewById(R.id.tvStats)
        tvList = findViewById(R.id.tvList)
        etReference = findViewById(R.id.etReference)
        etNote = findViewById(R.id.etNote)
        btnSave = findViewById(R.id.btnSave)

        findViewById<Button>(R.id.btnReset).setOnClickListener {
            restartWindow()
            tvMessage.text = getString(R.string.precision_reiniciado)
        }
        val freezeOnFocus = View.OnFocusChangeListener { _, hasFocus -> if (hasFocus && !frozen) { frozen = true; renderAverage() } }
        etReference.onFocusChangeListener = freezeOnFocus
        etNote.onFocusChangeListener = freezeOnFocus
        btnSave.setOnClickListener { save() }
        findViewById<Button>(R.id.btnExport).setOnClickListener {
            if (records.isEmpty()) tvMessage.text = getString(R.string.precision_nada_que_exportar)
            else export.launch(exportName())
        }
        findViewById<Button>(R.id.btnClearPrecision).setOnClickListener { confirmClear() }
        load()
    }

    override fun onStart() {
        super.onStart()
        offsetDb = PrefsProfileStore(this).profile?.offsetDb
        if (MeasurementBus.state.running) {
            // El micrófono ya lo usa la jornada; además, mezclar ambas cosas confundiría la comparación.
            showBlocked(getString(R.string.precision_jornada_en_curso))
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startCapture()
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    override fun onStop() {
        stopCapture() // fuera de la pantalla no se mide: el micrófono no queda abierto sin que la persona lo vea
        super.onStop()
    }

    private fun showBlocked(msg: String) {
        tvMessage.text = msg
        btnSave.isEnabled = false
        tvNow.text = getString(R.string.sin_dato)
        tvAvg.text = getString(R.string.sin_dato)
        tvAvgInfo.text = ""
    }

    /** Promedio a cero y midiendo otra vez; los campos pierden el foco para que el siguiente toque vuelva a congelar. */
    private fun restartWindow() {
        synchronized(lock) { window.reset() }
        frozen = false
        val focused = currentFocus
        etReference.clearFocus()
        etNote.clearFocus()
        focused?.let { getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(it.windowToken, 0) }
        renderAverage()
    }

    private fun startCapture() {
        if (capture != null) return
        synchronized(lock) { window.reset() }
        frozen = false
        val cap = AudioCapture(
            context = this,
            onSamples = { buf, n -> onSamples(buf, n) },
            onError = { msg -> main.post { stopCapture(); showBlocked(msg) } },
        )
        meter = LevelMeter(cap.sampleRate)
        capture = cap
        if (cap.start()) {
            source = cap.sourceName
            btnSave.isEnabled = true
            renderPhone()
            renderAverage()
        }
    }

    private fun stopCapture() {
        capture?.stop()
        capture = null
        meter = null
    }

    // Hilo de captura.
    private fun onSamples(buf: ShortArray, n: Int) {
        val m = meter ?: return
        val offset = offsetDb ?: 0.0
        for (block in m.push(buf, n)) {
            val raw = block.laeqDbfs + NOMINAL_FULL_SCALE_SPL_DB // misma conversión que la jornada
            val shown = raw + offset
            if (!frozen) synchronized(lock) { window.add(raw, shown, block.durationS, block.clipped) }
            main.post { renderNow(shown, block.clipped); renderAverage() }
        }
    }

    private fun levelText(v: Double) =
        if (v < LEVEL_FLOOR_DBA) getString(R.string.nivel_bajo_fmt, LEVEL_FLOOR_DBA.toInt()) else getString(R.string.nivel_1d_fmt, v)

    private fun renderNow(level: Double, clipped: Boolean) {
        tvNow.text = levelText(level)
        if (clipped) tvMessage.text = getString(R.string.audio_saturado)
    }

    private fun renderAverage() {
        val (laeq, seconds) = synchronized(lock) { window.laeq() to window.seconds.toInt() }
        tvAvg.text = laeq?.let { levelText(it) } ?: getString(R.string.sin_dato)
        tvAvgInfo.text = when {
            frozen -> getString(R.string.precision_congelado_fmt, seconds)
            seconds < PRECISION_MIN_WINDOW_S -> getString(R.string.precision_esperando_fmt, seconds, PRECISION_MIN_WINDOW_S)
            else -> getString(R.string.precision_segundos_fmt, seconds)
        }
    }

    private fun renderPhone() {
        val o = offsetDb
        val profile = if (o == null) getString(R.string.precision_sin_perfil) else getString(R.string.precision_con_perfil_fmt, o)
        tvPhone.text = getString(R.string.precision_telefono_fmt, phone, Fmt.source(this, source), profile)
    }

    private fun save() {
        val reference = parseReference(etReference.text.toString())
            ?: return run { tvMessage.text = getString(R.string.precision_error_valor) }
        val snap = synchronized(lock) {
            if (window.seconds < PRECISION_MIN_WINDOW_S) null
            else Triple(window.laeq()!!, window.rawLaeq()!!, window.seconds.toInt()) to window.clipped
        } ?: return run { tvMessage.text = getString(R.string.precision_error_poco_tiempo, PRECISION_MIN_WINDOW_S) }
        val (levels, clipped) = snap
        val (shown, raw, seconds) = levels
        val record = PrecisionRecord(
            timeMs = System.currentTimeMillis(),
            phone = phone,
            referenceDba = round1(reference),
            appRawDba = round1(raw),
            appDba = round1(shown),
            windowS = seconds,
            offsetDb = offsetDb,
            clipped = clipped,
            source = source,
            note = etNote.text.toString().replace('\n', ' ').trim(),
        )
        records = records + record
        persist(records)
        etReference.text?.clear()
        restartWindow() // el siguiente punto empieza de cero
        tvMessage.text = getString(R.string.precision_guardado_fmt, record.referenceDba, record.appDba, record.differenceDb)
        renderRecords()
    }

    private fun load() {
        AppDatabase.io.execute {
            val loaded = try { if (file.exists()) parseCsv(file.readText(Charsets.UTF_8)) else emptyList() } catch (_: Exception) { emptyList() }
            main.post { records = loaded; renderRecords() }
        }
    }

    private fun persist(list: List<PrecisionRecord>) {
        val text = toCsv(list)
        AppDatabase.io.execute {
            try {
                file.writeText(text, Charsets.UTF_8)
            } catch (_: Exception) {
                main.post { tvMessage.text = getString(R.string.precision_error_guardar) }
            }
        }
    }

    private fun renderRecords() {
        val stats = summarize(records)
        tvStats.text = if (stats == null) getString(R.string.precision_sin_registros)
        else getString(
            R.string.precision_resumen_fmt,
            stats.n, stats.meanDiffDb, stats.meanAbsDiffDb, stats.maxAbsDiffDb, stats.withinTolerance, stats.n, stats.toleranceDb,
        )
        val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
        tvList.text = records.takeLast(10).reversed().joinToString("\n") {
            getString(R.string.precision_fila_fmt, fmt.format(Date(it.timeMs)), it.referenceDba, it.appDba, it.differenceDb, it.windowS) +
                (if (it.clipped) " · " + getString(R.string.precision_saturo) else "")
        }
        tvList.visibility = if (records.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun confirmClear() {
        if (records.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle(R.string.precision_borrar_titulo)
            .setMessage(R.string.precision_borrar_mensaje)
            .setPositiveButton(R.string.borrar_confirmar) { _, _ ->
                records = emptyList()
                AppDatabase.io.execute { file.delete() }
                renderRecords()
                tvMessage.text = ""
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun exportName(): String {
        val safe = phone.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_')
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(Date())
        return "prueba_precision_${safe}_$stamp.csv"
    }
}
