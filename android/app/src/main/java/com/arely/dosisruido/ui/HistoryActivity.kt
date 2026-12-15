package com.arely.dosisruido.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.arely.dosisruido.R
import com.arely.dosisruido.data.AppDatabase
import com.arely.dosisruido.data.JornadaEntity
import com.arely.dosisruido.data.Periodo
import com.arely.dosisruido.data.ResumenPeriodo
import com.arely.dosisruido.data.resumirPorPeriodo
import com.arely.dosisruido.domain.LEVEL_FLOOR_DBA
import com.arely.dosisruido.net.SyncSettings
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.color.MaterialColors
import android.widget.ProgressBar
import java.text.SimpleDateFormat
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/**
 * Historial local de jornadas (RF06). Todo se lee del teléfono; no usa la red. Se ve como lista de jornadas o
 * resumido por día, semana o mes.
 */
class HistoryActivity : AppCompatActivity() {

    private val adapter = JornadaAdapter()
    private val resumenAdapter = ResumenAdapter()
    private lateinit var list: RecyclerView
    private lateinit var empty: TextView
    private lateinit var clear: Button
    private lateinit var nota: TextView

    /** `null` = lista de jornadas; si no, el período por el que se resume. */
    private var vista: Periodo? = null
    private var rows: List<JornadaEntity> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        empty = findViewById(R.id.tvEmpty)
        clear = findViewById(R.id.btnClear)
        nota = findViewById(R.id.tvNotaResumen)
        list = findViewById<RecyclerView>(R.id.list).apply {
            layoutManager = LinearLayoutManager(this@HistoryActivity)
            adapter = this@HistoryActivity.adapter
        }
        findViewById<MaterialButtonToggleGroup>(R.id.toggleVista).addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            vista = when (id) {
                R.id.btnVistaDia -> Periodo.DIA
                R.id.btnVistaSemana -> Periodo.SEMANA
                R.id.btnVistaMes -> Periodo.MES
                else -> null
            }
            render()
        }
        clear.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(R.string.borrar_titulo)
                .setMessage(R.string.borrar_mensaje)
                .setPositiveButton(R.string.borrar_confirmar) { _, _ ->
                    val db = AppDatabase.get(this)
                    AppDatabase.io.execute { db.jornadas().borrarTodo(); db.puntos().borrarTodo(); db.alertas().borrarTodo(); load() }
                }
                .setNegativeButton(R.string.cancelar, null)
                .show()
        }
    }

    override fun onStart() {
        super.onStart()
        AppDatabase.io.execute { load() }
    }

    /** Se llama en el hilo de la base; entrega el resultado al hilo principal. */
    private fun load() {
        val loaded = AppDatabase.get(this).jornadas().todas()
        val settings = SyncSettings(this)
        val registered = settings.registered
        val purged = settings.purgedBeforeMs
        runOnUiThread {
            rows = loaded
            adapter.submit(loaded, registered, purged)
            render()
            empty.visibility = if (loaded.isEmpty()) View.VISIBLE else View.GONE
            clear.isEnabled = loaded.isNotEmpty()
        }
    }

    /** Muestra la lista de jornadas o el resumen del período elegido, con los mismos datos ya cargados. */
    private fun render() {
        val periodo = vista
        if (periodo == null) {
            list.adapter = adapter
            nota.visibility = View.GONE
        } else {
            resumenAdapter.submit(resumirPorPeriodo(rows, periodo))
            list.adapter = resumenAdapter
            nota.visibility = View.VISIBLE
        }
    }

    private class ResumenAdapter : RecyclerView.Adapter<ResumenAdapter.Holder>() {
        private var items: List<ResumenPeriodo> = emptyList()
        private val dia = DateTimeFormatter.ofPattern("EEE d MMM", Locale.forLanguageTag("es"))
        private val diaCorto = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("es"))
        private val mes = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("es"))

        fun submit(nuevos: List<ResumenPeriodo>) {
            items = nuevos
            notifyDataSetChanged()
        }

        class Holder(v: View) : RecyclerView.ViewHolder(v) {
            val periodo: TextView = v.findViewById(R.id.tvPeriodo)
            val dosis: TextView = v.findViewById(R.id.tvDosis)
            val barra: ProgressBar = v.findViewById(R.id.barDosis)
            val detalle: TextView = v.findViewById(R.id.tvDetalle)
            val extremos: TextView = v.findViewById(R.id.tvExtremos)
            val aviso: TextView = v.findViewById(R.id.tvAviso)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_resumen, parent, false))

        override fun getItemCount() = items.size

        override fun onBindViewHolder(h: Holder, position: Int) {
            val r = items[position]
            val ctx = h.itemView.context
            h.periodo.text = when (r.periodo) {
                Periodo.DIA -> r.inicio.format(dia)
                Periodo.SEMANA -> ctx.getString(R.string.resumen_semana_fmt, r.inicio.format(diaCorto), r.inicio.plusDays(6).format(diaCorto))
                Periodo.MES -> r.inicio.format(mes)
            }.replaceFirstChar { it.uppercase() }

            if (r.sinDatos) {
                h.dosis.text = ctx.getString(R.string.resumen_sin_datos)
                h.barra.visibility = View.GONE
                h.detalle.visibility = View.GONE
                h.extremos.visibility = View.GONE
            } else {
                h.dosis.text = ctx.getString(
                    if (r.periodo == Periodo.DIA) R.string.resumen_dosis_dia_fmt else R.string.resumen_dosis_media_fmt,
                    r.dosisMedia, r.dosisMediaBaja, r.dosisMediaAlta,
                )
                h.barra.visibility = View.VISIBLE
                h.barra.progress = r.dosisMaxima.coerceIn(0.0, 100.0).toInt()
                // Barra en el color de error si algún día llegó al límite; si no, en el color principal.
                val color = if (r.diasSobreLimite > 0) {
                    MaterialColors.getColor(h.barra, androidx.appcompat.R.attr.colorError, 0xFFB3261E.toInt())
                } else {
                    MaterialColors.getColor(h.barra, androidx.appcompat.R.attr.colorPrimary, 0xFF6750A4.toInt())
                }
                h.barra.progressTintList = android.content.res.ColorStateList.valueOf(color)
                h.detalle.visibility = View.VISIBLE
                h.detalle.text = ctx.getString(R.string.resumen_detalle_fmt, r.diasConDatos, r.jornadas, Fmt.duration(ctx, r.duracionS))
                // En un solo día, "día más alto" repite la cifra de arriba: se muestra solo en semanas y meses.
                h.extremos.visibility = if (r.periodo == Periodo.DIA) View.GONE else View.VISIBLE
                h.extremos.text = ctx.getString(R.string.resumen_extremos_fmt, r.dosisMaxima, r.diasSobreMitad, r.diasSobreLimite)
            }
            h.aviso.visibility = if (r.jornadasInsuficientes > 0) View.VISIBLE else View.GONE
            h.aviso.text = ctx.getString(R.string.resumen_insuficientes_fmt, r.jornadasInsuficientes)
        }
    }

    private class JornadaAdapter : RecyclerView.Adapter<JornadaAdapter.Holder>() {
        private var rows: List<JornadaEntity> = emptyList()
        private var registered = false
        private var purgedBeforeMs = 0L
        private val dateFormat = SimpleDateFormat("EEE d MMM, HH:mm", Locale.forLanguageTag("es"))

        fun submit(newRows: List<JornadaEntity>, registered: Boolean, purgedBeforeMs: Long) {
            rows = newRows
            this.registered = registered
            this.purgedBeforeMs = purgedBeforeMs
            notifyDataSetChanged()
        }

        class Holder(v: View) : RecyclerView.ViewHolder(v) {
            val whenTv: TextView = v.findViewById(R.id.tvWhen)
            val dose: TextView = v.findViewById(R.id.tvDose)
            val detail: TextView = v.findViewById(R.id.tvDetail)
            val flags: TextView = v.findViewById(R.id.tvFlags)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_jornada, parent, false))

        override fun getItemCount() = rows.size

        override fun onBindViewHolder(h: Holder, position: Int) {
            val j = rows[position]
            val ctx = h.itemView.context
            h.whenTv.text = dateFormat.format(Date(j.inicioMs)).replaceFirstChar { it.uppercase() }
            h.dose.text = ctx.getString(R.string.jornada_dosis_fmt, j.dosis, j.dosisLow, j.dosisHigh)
            h.detail.text = ctx.getString(
                R.string.jornada_detalle_fmt,
                Fmt.duration(ctx, j.duracionS),
                Fmt.level(ctx, j.laeqDb),
                Fmt.level(ctx, j.maxDb),
            )
            val flags = mutableListOf<String>()
            // Con dosis casi nula el TWA da números sin sentido (incluso negativos): se muestra solo si es creíble.
            j.twaDb?.takeIf { it >= LEVEL_FLOOR_DBA }?.let { flags += ctx.getString(R.string.jornada_twa_fmt, it) }
            if (j.sinCalibrar) flags += ctx.getString(R.string.sin_calibrar)
            if (j.estado == "insufficient_data") flags += ctx.getString(R.string.datos_insuficientes)
            if (j.nBolsillo > 0) flags += ctx.getString(R.string.jornada_bolsillo_fmt, Fmt.duration(ctx, j.nBolsillo.toLong()))
            if (!j.cerrada) flags += ctx.getString(R.string.jornada_en_curso)
            when {
                // Terminó antes del último borrado en el servidor: ahí ya no está.
                j.sincronizada && j.finMs <= purgedBeforeMs -> flags += ctx.getString(R.string.jornada_solo_telefono)
                j.sincronizada -> flags += ctx.getString(R.string.jornada_enviada)
                registered -> flags += ctx.getString(R.string.jornada_no_sincronizada)
            }
            h.flags.text = flags.joinToString(" · ")
            h.itemView.setOnClickListener { ctx.startActivity(Intent(ctx, DetailActivity::class.java).putExtra(DetailActivity.EXTRA_UUID, j.clientUuid)) }
        }
    }
}
