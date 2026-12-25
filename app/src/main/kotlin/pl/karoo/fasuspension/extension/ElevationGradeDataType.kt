package pl.karoo.fasuspension.extension

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.extension.DataTypeImpl
import io.hammerhead.karooext.internal.ViewEmitter
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.StreamState
import io.hammerhead.karooext.models.UpdateGraphicConfig
import io.hammerhead.karooext.models.UserProfile
import io.hammerhead.karooext.models.ViewConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import pl.karoo.fasuspension.R
import kotlin.math.roundToInt

/** Wysokość [m] i nachylenie [%] z natywnych strumieni Karoo. null = brak danych. */
data class ElevGrade(val elevationM: Double?, val gradePct: Double?, val imperial: Boolean)

/**
 * Małe pole (do układu 1/2): natywne Elevation i Grade obok siebie, z ikonami, bez kolorowania.
 * Wysokość w jednostkach z profilu użytkownika (m / ft), nachylenie zawsze w %.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
class ElevationGradeDataType(
    private val karooSystem: KarooSystemService,
    extension: String,
    typeId: String,
) : DataTypeImpl(extension, typeId) {

    private val glance = GlanceRemoteViews()

    private fun fieldFlow(type: String, field: String): Flow<Double?> =
        karooSystem.streamDataFlow(type)
            .map { state ->
                (state as? StreamState.Streaming)?.dataPoint?.values?.let { v -> v[field] ?: v[DataType.Field.SINGLE] }
            }
            .onStart { emit(null) }
            .distinctUntilChanged()

    /** true, gdy użytkownik ma ustawioną wysokość w stopach. */
    private fun imperialFlow(): Flow<Boolean> = callbackFlow {
        val id = karooSystem.addConsumer<UserProfile> { profile ->
            trySend(profile.preferredUnit.elevation == UserProfile.PreferredUnit.UnitType.IMPERIAL)
        }
        awaitClose { karooSystem.removeConsumer(id) }
    }.onStart { emit(false) }.distinctUntilChanged()

    private fun dataFlow(): Flow<ElevGrade> = combine(
        fieldFlow(DataType.Type.PRESSURE_ELEVATION_CORRECTION, DataType.Field.PRESSURE_ELEVATION),
        fieldFlow(DataType.Type.ELEVATION_GRADE, DataType.Field.ELEVATION_GRADE),
        imperialFlow(),
    ) { elev, grade, imperial -> ElevGrade(elev, grade, imperial) }

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        emitter.onNext(UpdateGraphicConfig(showHeader = false))
        val layout = ElevGradeLayout.from(context, config)

        val job = CoroutineScope(Dispatchers.IO).launch {
            if (config.preview) {
                render(context, emitter, layout, ElevGrade(245.0, 5.3, false))
                return@launch
            }
            // Najnowszy stan, rysowany maks. raz na sekundę (limit updateView w SDK)
            val latest = MutableStateFlow(ElevGrade(null, null, false))
            launch { dataFlow().collect { latest.value = it } }
            latest.collect { d ->
                render(context, emitter, layout, d)
                delay(1000L)
            }
        }
        emitter.setCancellable { job.cancel() }
    }

    private suspend fun render(context: Context, emitter: ViewEmitter, layout: ElevGradeLayout, d: ElevGrade) {
        val result = glance.compose(context, DpSize.Unspecified) { ElevGradeCell(d, layout) }
        emitter.updateView(result.remoteViews)
    }
}

/** Formatowanie wartości: wysokość bez miejsc po przecinku, nachylenie z jednym miejscem i znakiem %. */
object ElevGradeFormat {
    fun elevation(d: ElevGrade): Pair<String, String> {
        val m = d.elevationM ?: return "--" to (if (d.imperial) "ft" else "m")
        return if (d.imperial) (m * 3.28084).roundToInt().toString() to "ft" else m.roundToInt().toString() to "m"
    }

    fun grade(d: ElevGrade): String {
        val g = d.gradePct ?: return "--%"
        val rounded = (g * 10).roundToInt() / 10.0
        return String.format(java.util.Locale.US, "%.1f%%", if (rounded == 0.0) 0.0 else rounded) // bez "-0.0"
    }
}

/** Rozmiary w polu (dp / sp). Wielkość cyfr liczona przy każdym rysowaniu – patrz [ElevGradeCell]. */
data class ElevGradeLayout(
    val iconSize: Dp,
    /** Maksymalny rozmiar cyfr wynikający z wysokości pola [sp]. */
    val maxValueSp: Float,
    /** Szerokość całego pola dostępna na tekst [dp]. */
    val widthDp: Float,
) {
    companion object {
        private const val GRID = 60f

        fun from(context: Context, config: ViewConfig): ElevGradeLayout {
            val dm = context.resources.displayMetrics
            val (cols, rows) = config.gridSize
            var wPx = config.viewSize.first.toFloat()
            var hPx = config.viewSize.second.toFloat()
            if (cols in 1..59) wPx = minOf(wPx.takeIf { it > 0 } ?: Float.MAX_VALUE, dm.widthPixels * cols / GRID)
            if (rows in 1..59) hPx = minOf(hPx.takeIf { it > 0 } ?: Float.MAX_VALUE, dm.heightPixels * rows / GRID)
            val w = wPx / dm.density
            val h = hPx / dm.density
            Log.i(FaSuspensionExtension.TAG, "elev-grade grid=$cols×$rows → ${w.toInt()}×${h.toInt()} dp")

            // Mała ikona przy górnej krawędzi (~24% wysokości), reszta pola na cyfry
            val icon = (h * 0.24f).coerceIn(12f, 24f)
            // Wiersz tekstu ma ok. 1.17 rozmiaru czcionki (Roboto: wznoszenie 0.93 + zejście 0.24)
            val maxValue = ((h - icon - 6f) / 1.17f).coerceIn(14f, 80f)
            return ElevGradeLayout(icon.dp, maxValue, w - 8f)
        }
    }
}

/** Szerokości znaków Roboto Condensed Regular w ułamkach rozmiaru czcionki (em). */
private object RobotoWidth {
    fun em(text: String): Float = text.sumOf { c ->
        when (c) {
            in '0'..'9' -> 0.494
            '.' -> 0.264
            '-' -> 0.248
            ' ' -> 0.229
            '%' -> 0.633
            'm' -> 0.753
            'f' -> 0.316
            't' -> 0.296
            else -> 0.55
        }
    }.toFloat()
}

/** Jednostka "m"/"ft": 45% wielkości cyfr. */
private const val UNIT_SCALE = 0.45f

/** Znak %: tak mały, żeby miał wysokość litery "m" jednostki (wys. "m" 0.53 em, wys. "%" 0.71 em). */
private const val PERCENT_SCALE = UNIT_SCALE * 0.53f / 0.71f

/** Odstęp między wartościami (em). */
private const val GAP_EM = 0.6f

/**
 * Bez kolorowego tła. Tekst czarny w trybie dziennym i biały w nocnym (jak natywne pola);
 * gdyby Karoo nie przełączało trybu nocnego w ten sposób, ustaw tu jeden stały kolor.
 */
private val FG: ColorProvider = androidx.glance.color.ColorProvider(day = Color.Black, night = Color.White)

/** Morski odcień ikon z natywnych pól Karoo (dobrany ze zdjęcia ekranu). */
private val ICON_TEAL: ColorProvider = ColorProvider(Color(0xFF2E8B7D))

/**
 * Cyfry w natywnych polach Karoo to Roboto Condensed (węższe, „wyciągnięte w górę” Roboto),
 * wbudowane w Androida jako rodzina "sans-serif-condensed" – grubość Regular.
 */
val KAROO_DIGITS = FontFamily("sans-serif-condensed")

private fun valueStyle(sp: Float) =
    TextStyle(color = FG, fontSize = sp.sp, fontWeight = FontWeight.Normal, fontFamily = KAROO_DIGITS)

/** Mały dopisek ("m", "%") wyrównany do linii bazowej dużych cyfr. */
@Composable
private fun Suffix(text: String, valueSp: Float, scale: Float) {
    val sp = valueSp * scale
    Text(
        text = text,
        style = TextStyle(color = FG, fontSize = sp.sp, fontWeight = FontWeight.Normal, fontFamily = KAROO_DIGITS),
        maxLines = 1,
        // Wiersz dużej czcionki ma głębsze zejście pod linię bazową – podnosimy mały tekst o różnicę
        modifier = GlanceModifier.padding(bottom = ((valueSp - sp) * 0.25f).dp),
    )
}

@Composable
private fun ElevGradeCell(d: ElevGrade, layout: ElevGradeLayout) {
    val (elev, unit) = ElevGradeFormat.elevation(d)
    val gradeNum = ElevGradeFormat.grade(d).removeSuffix("%")

    // Szerokość obu wartości w em – na tej podstawie wspólna wielkość cyfr i podział szerokości pola
    val elevEm = RobotoWidth.em(elev) + RobotoWidth.em(" $unit") * UNIT_SCALE
    val gradeEm = RobotoWidth.em(gradeNum) + RobotoWidth.em("%") * PERCENT_SCALE
    val totalEm = elevEm + gradeEm + GAP_EM
    val valueSp = minOf(layout.maxValueSp, layout.widthDp * 0.96f / totalEm).coerceAtLeast(12f)
    val elevW = layout.widthDp * (elevEm + GAP_EM / 2) / totalEm

    Row(modifier = GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Half(R.drawable.ic_elevation, "Wysokość", layout, GlanceModifier.width(elevW.dp).fillMaxHeight()) {
            Text(text = elev, style = valueStyle(valueSp), maxLines = 1)
            Suffix(" $unit", valueSp, UNIT_SCALE)
        }
        Half(R.drawable.ic_grade, "Nachylenie", layout, GlanceModifier.defaultWeight().fillMaxHeight()) {
            Text(text = gradeNum, style = valueStyle(valueSp), maxLines = 1)
            Suffix("%", valueSp, PERCENT_SCALE)
        }
    }
}

@Composable
private fun Half(
    iconRes: Int,
    description: String,
    layout: ElevGradeLayout,
    modifier: GlanceModifier,
    content: @Composable () -> Unit,
) {
    // Ikona przy górnej krawędzi, pod nią wartość wyśrodkowana w pozostałym miejscu
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(GlanceModifier.height(3.dp))
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = description,
            modifier = GlanceModifier.width(layout.iconSize).height(layout.iconSize),
            colorFilter = ColorFilter.tint(ICON_TEAL),
        )
        Box(
            modifier = GlanceModifier.defaultWeight().fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.Bottom) { content() }
        }
    }
}
