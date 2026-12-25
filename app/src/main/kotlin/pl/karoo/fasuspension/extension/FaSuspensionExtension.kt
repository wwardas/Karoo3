package pl.karoo.fasuspension.extension

import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.extension.KarooExtension
import io.hammerhead.karooext.models.DataType

/**
 * Rozszerzenie Karoo. ID "wwext" musi być takie samo jak w res/xml/extension_info.xml.
 */
class FaSuspensionExtension : KarooExtension("wwext", "1.0") {

    private val karooSystem by lazy { KarooSystemService(applicationContext) }

    override val types by lazy {
        listOf(
            ElevationGradeDataType(karooSystem, extension, "ww-elev-grade"),
            // Pole łączone: widelec + damper, kolory pozycji i liczba zmian
            SuspensionPanelDataType(karooSystem, extension, "fa-color-panel", PanelMode.AUTO),
            SuspensionPanelDataType(karooSystem, extension, "fa-color-panel-small", PanelMode.SMALL),
            SuspensionPanelDataType(karooSystem, extension, "fa-color-panel-large", PanelMode.LARGE),
            SuspensionColorDataType(
                karooSystem = karooSystem,
                extension = extension,
                typeId = "fa-color-front",
                sourceType = DataType.Type.SUSPENSION_STATE_FRONT,
                sourceField = DataType.Field.SUSPENSION_STATE_FRONT,
            ),
            SuspensionColorDataType(
                karooSystem = karooSystem,
                extension = extension,
                typeId = "fa-color-rear",
                sourceType = DataType.Type.SUSPENSION_STATE_REAR,
                sourceField = DataType.Field.SUSPENSION_STATE_REAR,
            ),
        )
    }

    override fun onCreate() {
        super.onCreate()
        karooSystem.connect { connected ->
            android.util.Log.i(TAG, "Karoo system connected: $connected")
        }
    }

    override fun onDestroy() {
        karooSystem.disconnect()
        super.onDestroy()
    }

    companion object {
        const val TAG = "FaColor"
    }
}
