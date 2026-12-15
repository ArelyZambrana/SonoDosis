package com.arely.dosisruido.ui

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.arely.dosisruido.R
import com.arely.dosisruido.data.AlertaEntity
import com.arely.dosisruido.data.AppDatabase
import com.arely.dosisruido.data.JornadaEntity
import com.arely.dosisruido.domain.LEVEL_FLOOR_DBA
import com.arely.dosisruido.domain.NTS_002_17
import com.arely.dosisruido.domain.TimelinePoint
import com.arely.dosisruido.domain.summarize
import com.arely.dosisruido.net.SyncSettings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Detalle de una jornada (RF06): cifras del resumen y gráficos por minuto de nivel y de dosis acumulada.
 * Todo se lee del teléfono; el detalle por minuto nunca se envía al servidor.
 */
class DetailActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_detail)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        val uuid = intent.getStringExtra(EXTRA_UUID) ?: return finish()
        val db = AppDatabase.get(this)
        val dao = db.puntos()
        AppDatabase.io.execute {
            val jornada = dao.jornada(uuid)
            val points = dao.deJornada(uuid).map { it.toPoint() }
            val alertas = db.alertas().deJornada(uuid)
            runOnUiThread { if (jornada == null) finish() else show(jornada, points, alertas) }
        }
    }

    private fun show(j: JornadaEntity, points: List<TimelinePoint>, alertas: List<AlertaEntity>) {
        val dateFormat = SimpleDateFormat("EEEE d 'de' MMMM, HH:mm", Locale.forLanguageTag("es"))
        findViewById<TextView>(R.id.tvWhen).text = dateFormat.format(Date(j.inicioMs)).replaceFirstChar { it.uppercase() }
        findViewById<TextView>(R.id.tvDose).text = getString(R.string.dosis_fmt, j.dosis)
        findViewById<TextView>(R.id.tvRange).text = getString(R.string.rango_fmt, j.dosisLow, j.dosisHigh)

        val stats = mutableListOf(
            getString(R.string.detalle_duracion_fmt, Fmt.duration(this, j.duracionS)),
            getString(R.string.detalle_laeq_fmt, Fmt.level(this, j.laeqDb)),
            getString(R.string.detalle_max_fmt, Fmt.level(this, j.maxDb)),
        )
        // Con dosis casi nula el TWA da números sin sentido: se muestra solo si es creíble.
        j.twaDb?.takeIf { it >= LEVEL_FLOOR_DBA }?.let { stats += getString(R.string.detalle_twa_fmt, it) }
        if (j.nBolsillo > 0) stats += getString(R.string.detalle_bolsillo_fmt, Fmt.duration(this, j.nBolsillo.toLong()))
        // Alertas guardadas (entidad Alerta): a qué hora se llegó al 50 % y al 100 %.
        if (alertas.isNotEmpty()) {
            val clock = SimpleDateFormat("HH:mm", Locale.forLanguageTag("es"))
            val items = alertas.joinToString(" · ") { getString(R.string.detalle_aviso_item_fmt, it.umbral, clock.format(Date(it.horaMs))) }
            stats += getString(R.string.detalle_avisos_fmt, items)
        }
        findViewById<TextView>(R.id.tvStats).text = stats.joinToString("\n")

        val flags = mutableListOf<String>()
        flags += getString(if (j.sinCalibrar) R.string.sin_calibrar else R.string.detalle_calibrada)
        if (j.estado == "insufficient_data") flags += getString(R.string.datos_insuficientes)
        if (!j.cerrada) flags += getString(R.string.jornada_en_curso)
        val settings = SyncSettings(this)
        when {
            j.sincronizada && j.finMs <= settings.purgedBeforeMs -> flags += getString(R.string.jornada_solo_telefono)
            j.sincronizada -> flags += getString(R.string.jornada_enviada)
            settings.registered -> flags += getString(R.string.jornada_no_sincronizada)
        }
        findViewById<TextView>(R.id.tvFlags).text = flags.joinToString(" · ")

        if (points.isEmpty()) {
            findViewById<View>(R.id.tvNoDetail).visibility = View.VISIBLE
            findViewById<View>(R.id.charts).visibility = View.GONE
            return
        }

        val level = findViewById<TimelineChartView>(R.id.chartLevel)
        level.mode = TimelineChartView.Mode.LEVEL
        level.setPoints(points)
        val dose = findViewById<TimelineChartView>(R.id.chartDose)
        dose.mode = TimelineChartView.Mode.DOSE
        dose.setPoints(points)
        findViewById<View>(R.id.tvPocketNote).visibility = if (points.any { it.mostlyInPocket }) View.VISIBLE else View.GONE

        val s = summarize(points)
        val loudest = s.loudest!!
        val clock = SimpleDateFormat("HH:mm", Locale.forLanguageTag("es"))
        val loudestAt = clock.format(Date(j.inicioMs + loudest.minute * 60_000L))
        level.contentDescription = getString(R.string.grafico_nivel_desc_fmt, points.size, Fmt.level(this, loudest.laeqDb), loudestAt)
        dose.contentDescription = getString(R.string.grafico_dosis_desc_fmt, points.last().dosePct)
        findViewById<TextView>(R.id.tvHighlights).text = listOf(
            getString(R.string.detalle_mas_ruidoso_fmt, loudestAt, Fmt.level(this, loudest.laeqDb)),
            getString(R.string.detalle_sobre_criterio_fmt, NTS_002_17.criterionDb, Fmt.duration(this, s.secondsAtOrAboveCriterion.toLong())),
        ).joinToString("\n")
    }

    companion object {
        const val EXTRA_UUID = "uuid"
    }
}
