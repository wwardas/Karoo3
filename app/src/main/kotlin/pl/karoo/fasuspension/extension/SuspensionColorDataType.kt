package pl.karoo.fasuspension.extension

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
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
import io.hammerhead.karooext.models.OnStreamState
import io.hammerhead.karooext.models.StreamState
import io.hammerhead.karooext.models.UpdateGraphicConfig
import io.hammerhead.karooext.models.ViewConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Pole danych, które czyta natywny strumień Karoo z pozycją Flight Attendant
 * (Karoo sam łączy się z FA przez AXS) i rysuje całe pole w kolorze pozycji.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
class SuspensionColorDataType(
    private val karooSystem: KarooSystemService,
    extension: String,
    typeId: String,
    private val sourceType: String,
    private val sourceField: String,
) : DataTypeImpl(extension, typeId) {

    private val glance = GlanceRemoteViews()

    private companion object {
        const val MIN_VIEW_INTERVAL_MS = 1000L
    }

    /** Surowa wartość pozycji (null = brak danych z FA). */
    private fun rawStateFlow(): Flow<Int?> =
        karooSystem.streamDataFlow(sourceType)
            .map { state ->
                (state as? StreamState.Streaming)?.dataPoint?.values?.let { values ->
                    (values[sourceField] ?: values[DataType.Field.SINGLE])?.toInt()
                }
            }
            .distinctUntilChanged()

    /**
     * Strumień danych pola (np. do zapisu). Przekazujemy dalej surową wartość.
     */
    override fun startStream(emitter: Emitter<StreamState>) {
        val job = CoroutineScope(Dispatchers.IO).launch {
            rawStateFlow().collect { raw ->
                emitter.onNext(
                    if (raw == null) {
                        StreamState.NotAvailable
                    } else {
                        StreamState.Streaming(
                            DataPoint(dataTypeId, values = mapOf(DataType.Field.SINGLE to raw.toDouble())),
                        )
                    },
                )
            }
        }
        emitter.setCancellable { job.cancel() }
    }

    /**
     * Widok pola: kolorowe tło + napis OPEN / PEDAL / LOCK.
     */
    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        // Małe pole: bez nagłówka (ikony i nazwy), żeby kolor zajął całą powierzchnię
        emitter.onNext(UpdateGraphicConfig(showHeader = false))

        val job = CoroutineScope(Dispatchers.IO).launch {
            if (config.preview) {
                // W edytorze strony danych pokaż przykładowy kolor
                render(context, config, emitter, SuspensionState.PEDAL, raw = null)
                return@launch
            }
            // SDK odrzuca updateView() częściej niż ~1 Hz (zmiana byłaby zgubiona).
            // StateFlow trzyma tylko najnowszą wartość, a pętla rysuje maks. raz na sekundę,
            // więc po przerwie zawsze pokazuje aktualną pozycję, nie starą.
            val latest = MutableStateFlow<Int?>(null)
            launch { rawStateFlow().collect { latest.value = it } }
            latest.collect { raw ->
                Log.d(FaSuspensionExtension.TAG, "$dataTypeId raw=$raw")
                render(context, config, emitter, SuspensionState.fromRaw(raw), raw)
                delay(MIN_VIEW_INTERVAL_MS)
            }
        }
        emitter.setCancellable { job.cancel() }
    }

    private suspend fun render(
        context: Context,
        config: ViewConfig,
        emitter: ViewEmitter,
        state: SuspensionState,
        raw: Int?,
    ) {
        val result = glance.compose(context, DpSize.Unspecified) {
            SuspensionCell(state, raw, config.textSize)
        }
        emitter.updateView(result.remoteViews)
    }
}

@Composable
private fun SuspensionCell(state: SuspensionState, raw: Int?, textSizeSp: Int) {
    Box(
        modifier = GlanceModifier.fillMaxSize().background(ColorProvider(state.background)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = state.label,
            style = TextStyle(
                color = ColorProvider(state.text),
                fontSize = (textSizeSp * 0.6f).coerceAtLeast(14f).sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        if (SuspensionState.SHOW_RAW_VALUE && raw != null) {
            Box(
                modifier = GlanceModifier.fillMaxSize().padding(4.dp),
                contentAlignment = Alignment.BottomEnd,
            ) {
                Text(
                    text = raw.toString(),
                    style = TextStyle(color = ColorProvider(state.text), fontSize = 10.sp),
                )
            }
        }
    }
}

/** Subskrypcja dowolnego strumienia danych Karoo jako Flow (wzór z przykładowej aplikacji SDK). */
fun KarooSystemService.streamDataFlow(dataTypeId: String): Flow<StreamState> = callbackFlow {
    val listenerId = addConsumer(OnStreamState.StartStreaming(dataTypeId)) { event: OnStreamState ->
        trySendBlocking(event.state)
    }
    awaitClose { removeConsumer(listenerId) }
}
