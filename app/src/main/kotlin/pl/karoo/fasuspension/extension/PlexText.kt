package pl.karoo.fasuspension.extension

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.layout.height
import androidx.glance.layout.width
import androidx.glance.unit.ColorProvider
import pl.karoo.fasuspension.R
import kotlin.math.ceil

/**
 * Tekst w czcionce IBM Plex Sans – Karoo używa jej w nazwach pól (ELEVATION, GRADE…).
 * Cyfry w polach Karoo są w Roboto (systemowej), więc dla wartości wystarcza zwykły Text.
 *
 * Widoki pól (RemoteViews) nie przyjmują własnych czcionek, więc tekst rysujemy
 * na bitmapie (biały na przezroczystym tle) i barwimy przez tint, tak jak ikony.
 * Czcionka: res/font, licencja SIL OFL 1.1 (fonts/IBM-Plex-OFL-LICENSE.txt).
 */
object PlexFont {
    @Volatile private var medium: Typeface? = null

    fun medium(context: Context): Typeface = medium
        ?: (runCatching { ResourcesCompat.getFont(context, R.font.ibm_plex_sans_medium) }.getOrNull() ?: Typeface.DEFAULT_BOLD)
            .also { medium = it }
}

/** Fragment tekstu: treść, rozmiar w sp, krój i poziome ściśnięcie (1 = bez zmian). */
data class TextPart(val text: String, val sizeSp: Float, val typeface: Typeface, val scaleX: Float = 1f)

/** Roboto Condensed – systemowa czcionka cyfr w polach Karoo. */
val KAROO_DIGITS_TYPEFACE: Typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL)

/** Rysuje fragmenty obok siebie na wspólnej linii bazowej (np. "245" + " m"). */
fun renderTextBitmap(context: Context, parts: List<TextPart>): Bitmap {
    val dm = context.resources.displayMetrics
    val paints = parts.map { p ->
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = p.typeface
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, p.sizeSp, dm)
            color = AColor.WHITE
            textScaleX = p.scaleX
        }
    }
    // Wysokość wg cyfr (bez zapasu na litery z ogonkami), żeby tekst był optycznie wyśrodkowany
    val ascent = paints.maxOf { -it.fontMetrics.ascent * 0.78f }
    val descent = paints.maxOf { it.fontMetrics.descent * 0.35f }
    val widths = parts.mapIndexed { i, p -> paints[i].measureText(p.text) }
    val w = ceil(widths.sum()).toInt().coerceAtLeast(1) + 2
    val h = ceil(ascent + descent).toInt().coerceAtLeast(1) + 2
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    var x = 1f
    parts.forEachIndexed { i, p ->
        canvas.drawText(p.text, x, 1f + ascent, paints[i])
        x += widths[i]
    }
    return bmp
}

/** Tekst Plex jako obraz w kolorze [color]. */
@Composable
fun PlexText(context: Context, parts: List<TextPart>, color: ColorProvider, description: String) {
    val bmp = renderTextBitmap(context, parts)
    val density = context.resources.displayMetrics.density
    Image(
        provider = ImageProvider(bmp),
        contentDescription = description,
        modifier = GlanceModifier.width((bmp.width / density).dp).height((bmp.height / density).dp),
        colorFilter = ColorFilter.tint(color),
    )
}
