package pl.karoo.fasuspension.extension

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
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
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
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
import io.hammerhead.karooext.internal.Emitter
import io.hammerhead.karooext.internal.ViewEmitter
import io.hammerhead.karooext.models.DataPoint
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.StreamState
import io.hammerhead.karooext.models.UpdateGraphicConfig
import io.hammerhead.karooext.models.ViewConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import pl.karoo.fasuspension.R

/** Cyfry jak w natywnych polach Karoo: Roboto Condensed (systemowa rodzina "sans-serif-condensed"). */
private val KAROO_DIGITS = FontFamily("sans-serif-condensed")

/** Stan obu zawieszeń w jednej chwili. null = brak danych z Karoo. */
data class PanelState(
    val frontRaw: Int?,
    val rearRaw: Int?,
    val frontCount: Int?,
    val rearCount: Int?,
)

/**
 * Pole łączone, wzorowane na natywnym polu Karoo z liczbą zmian pozycji widelca i dampera:
 * dwie kolorowe kratki (widelec | damper), w każdej ikona, liczba zmian w tym treningu
 * i (gdy jest miejsce) nazwa pozycji. Kolor kratki = aktualna pozycja:
 * zielony OPEN, pomarańczowy PEDAL, czerwony LOCK.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
class SuspensionPanelDataType(
    private val karooSystem: KarooSystemService,
    extension: String,
    typeId: String,
    private val mode: PanelMode,
) : DataTypeImpl(extension, typeId) {

    private val glance = GlanceRemoteViews()

    /** Jedno pole z jednego natywnego strumienia Karoo. Emituje null, gdy brak danych. */
    private fun fieldFlow(type: String, field: String): Flow<Int?> =
        karooSystem.streamDataFlow(type)
            .map { state ->
                (state as? StreamState.Streaming)?.dataPoint?.values?.let { v ->
                    (v[field] ?: v[DataType.Field.SINGLE])?.toInt()
                }
            }
            .onStart { emit(null) } // żeby combine() ruszył od razu, zanim przyjdą dane
            .distinctUntilChanged()

    private fun panelFlow(): Flow<PanelState> = combine(
        fieldFlow(DataType.Type.SUSPENSION_STATE_FRONT, DataType.Field.SUSPENSION_STATE_FRONT),
        fieldFlow(DataType.Type.SUSPENSION_STATE_REAR, DataType.Field.SUSPENSION_STATE_REAR),
        fieldFlow(DataType.Type.SUSPENSION_STATE_COUNT_FRONT, DataType.Field.SUSPENSION_STATE_COUNT_FRONT),
        fieldFlow(DataType.Type.SUSPENSION_STATE_COUNT_REAR, DataType.Field.SUSPENSION_STATE_COUNT_REAR),
    ) { front, rear, frontCount, rearCount ->
        PanelState(front, rear, frontCount, rearCount)
    }.distinctUntilChanged()

    /** Wartość liczbowa pola: suma zmian obu zawieszeń (dla zapisu / widoku numerycznego). */
    override fun startStream(emitter: Emitter<StreamState>) {
        val job = CoroutineScope(Dispatchers.IO).launch {
            panelFlow().collect { s ->
                val total = listOfNotNull(s.frontCount, s.rearCount).takeIf { it.isNotEmpty() }?.sum()
                emitter.onNext(
                    if (total == null) {
                        StreamState.NotAvailable
                    } else {
                        StreamState.Streaming(
                            DataPoint(dataTypeId, values = mapOf(DataType.Field.SINGLE to total.toDouble())),
                        )
                    },
                )
            }
        }
        emitter.setCancellable { job.cancel() }
    }

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        emitter.onNext(UpdateGraphicConfig(showHeader = false))
        val layout = PanelLayout.from(context, config, mode)

        val job = CoroutineScope(Dispatchers.IO).launch {
            if (config.preview) {
                render(context, emitter, layout, PREVIEW_STATE)
                return@launch
            }
            // SDK odrzuca updateView() częściej niż ~1 Hz: trzymamy tylko najnowszy stan
            // i rysujemy maks. raz na sekundę, więc nie zgubimy ostatniej zmiany.
            val latest = MutableStateFlow(PanelState(null, null, null, null))
            launch { panelFlow().collect { latest.value = it } }
            latest.collect { s ->
                Log.d(FaSuspensionExtension.TAG, "panel $s")
                render(context, emitter, layout, s)
                delay(1000L)
            }
        }
        emitter.setCancellable { job.cancel() }
    }

    private suspend fun render(context: Context, emitter: ViewEmitter, layout: PanelLayout, s: PanelState) {
        val result = glance.compose(context, DpSize.Unspecified) { SuspensionPanel(context, s, layout) }
        emitter.updateView(result.remoteViews)
    }

    companion object {
        private val PREVIEW_STATE = PanelState(frontRaw = 0, rearRaw = 1, frontCount = 12, rearCount = 9)
    }
}

/** Ikony sylwetek (res/drawable) i ich proporcje szerokość/wysokość. */
object Icons {
    data class Icon(val res: Int, val aspect: Float)

    val FORK = Icon(R.drawable.ic_fork, 0.318f)
    val SHOCK = Icon(R.drawable.ic_shock, 0.396f)
    val MAX_ASPECT = maxOf(FORK.aspect, SHOCK.aspect)
}

/** Rozmiary elementów liczone z wielkości pola na stronie danych. */
/** Wariant pola wybierany na liście pól Karoo. */
enum class PanelMode {
    /** Sam dobiera: mała forma w polu węższym niż cały ekran albo niskim, duża w pełnej szerokości. */
    AUTO,

    /** Zawsze mała forma: ikona + licznik. */
    SMALL,

    /** Zawsze duża forma: ikona + licznik + nazwa pozycji (jeśli się zmieści). */
    LARGE,
}

/** Rozmiary elementów liczone z wielkości pola na stronie danych. */
data class PanelLayout(
    val horizontal: Boolean,
    /** Wysokość ikony; szerokość = wysokość × proporcje danej ikony (patrz [Icons]). */
    val iconHeight: Dp,
    val countSize: TextUnit,
    val showLabel: Boolean,
) {
    companion object {
        private const val GAP_DP = 3f
        private const val GRID = 60f // Karoo dzieli stronę danych na siatkę 60 × 60

        fun from(context: Context, config: ViewConfig, mode: PanelMode): PanelLayout {
            val dm = context.resources.displayMetrics
            val density = dm.density
            val (cols, rows) = config.gridSize

            // Rozmiar pola: z viewSize, ale nie większy niż wynika z części siatki, którą pole zajmuje.
            // Chroni przed sytuacją, gdy pole 1/2 szerokości dostaje rozmiar całego ekranu.
            var wPx = config.viewSize.first.toFloat()
            var hPx = config.viewSize.second.toFloat()
            if (cols in 1..59) wPx = minOf(wPx.takeIf { it > 0 } ?: Float.MAX_VALUE, dm.widthPixels * cols / GRID)
            if (rows in 1..59) hPx = minOf(hPx.takeIf { it > 0 } ?: Float.MAX_VALUE, dm.heightPixels * rows / GRID)
            val w = wPx / density
            val h = hPx / density

            Log.i(
                FaSuspensionExtension.TAG,
                "layout mode=$mode grid=$cols×$rows viewSize=${config.viewSize} screen=${dm.widthPixels}×${dm.heightPixels} " +
                    "density=$density → ${w.toInt()}×${h.toInt()} dp",
            )

            // Szerokie pole → kratki obok siebie; wąskie i wysokie → jedna nad drugą
            val horizontal = w >= h
            val tileW = if (horizontal) (w - GAP_DP) / 2 else w
            val tileH = if (horizontal) h else (h - GAP_DP) / 2

            val showLabel = when (mode) {
                PanelMode.SMALL -> false
                PanelMode.LARGE -> tileH >= 44f
                // Auto: duża forma tylko w polu na całą szerokość i odpowiednio wysokim
                PanelMode.AUTO -> cols >= 60 && tileH >= 64f
            }

            // Ikony są wąskie i wysokie, więc mogą zająć prawie całą wysokość kratki
            val iconShare = if (showLabel) 0.35f else 0.28f
            val icon = minOf(tileH - 8f, tileW * iconShare / Icons.MAX_ASPECT).coerceIn(14f, 80f)
            val count = minOf(
                config.textSize * if (showLabel) 0.75f else 0.6f,
                tileH * if (showLabel) 0.4f else 0.55f,
                tileW * 0.22f, // 2 cyfry + ikona muszą się zmieścić w szerokości kratki
            ).coerceIn(11f, 48f)
            return PanelLayout(
                horizontal = horizontal,
                iconHeight = icon.dp,
                countSize = count.sp,
                showLabel = showLabel,
            )
        }
    }
}

@Composable
private fun SuspensionPanel(context: Context, s: PanelState, layout: PanelLayout) {
    val front = SuspensionState.fromRaw(s.frontRaw)
    val rear = SuspensionState.fromRaw(s.rearRaw)
    if (layout.horizontal) {
        Row(modifier = GlanceModifier.fillMaxSize()) {
            Tile(context, Icons.FORK, "Widelec", front, s.frontRaw, s.frontCount, layout,
                GlanceModifier.defaultWeight().fillMaxHeight())
            Spacer(GlanceModifier.width(3.dp))
            Tile(context, Icons.SHOCK, "Damper", rear, s.rearRaw, s.rearCount, layout,
                GlanceModifier.defaultWeight().fillMaxHeight())
        }
    } else {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            Tile(context, Icons.FORK, "Widelec", front, s.frontRaw, s.frontCount, layout,
                GlanceModifier.defaultWeight().fillMaxWidth())
            Spacer(GlanceModifier.height(3.dp))
            Tile(context, Icons.SHOCK, "Damper", rear, s.rearRaw, s.rearCount, layout,
                GlanceModifier.defaultWeight().fillMaxWidth())
        }
    }
}

@Composable
private fun Tile(
    context: Context,
    icon: Icons.Icon,
    description: String,
    state: SuspensionState,
    raw: Int?,
    count: Int?,
    layout: PanelLayout,
    modifier: GlanceModifier,
) {
    val fg = ColorProvider(state.text)
    Box(
        modifier = modifier.background(ColorProvider(state.background)).cornerRadius(6.dp).padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                provider = ImageProvider(icon.res),
                contentDescription = description,
                modifier = GlanceModifier
                    .height(layout.iconHeight)
                    .width(layout.iconHeight * icon.aspect),
                colorFilter = ColorFilter.tint(fg),
            )
            Spacer(GlanceModifier.width(6.dp))
            Column(horizontalAlignment = Alignment.Start) {
                // Cyfry jak w natywnych polach Karoo: Roboto Condensed (systemowa), Regular
                Text(
                    text = count?.toString() ?: "–",
                    style = TextStyle(
                        color = fg,
                        fontSize = layout.countSize,
                        fontWeight = FontWeight.Normal,
                        fontFamily = KAROO_DIGITS,
                    ),
                    maxLines = 1,
                )
                if (layout.showLabel) {
                    // Etykieta jak nazwy pól Karoo: IBM Plex Sans
                    PlexText(context, listOf(TextPart(state.label, 11f, PlexFont.medium(context))), fg, state.label)
                }
            }
        }
        if (SuspensionState.SHOW_RAW_VALUE && raw != null) {
            Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                Text(text = raw.toString(), style = TextStyle(color = fg, fontSize = 9.sp))
            }
        }
    }
}
