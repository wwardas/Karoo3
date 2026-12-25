package pl.karoo.fasuspension.extension

import androidx.compose.ui.graphics.Color

/**
 * Pozycja tłumienia Flight Attendant i jej kolor.
 *
 * Kolory "szare" (UNKNOWN / NO_DATA) oznaczają: brak połączenia z FA albo wartość,
 * której mapowanie poniżej jeszcze nie zna.
 */
enum class SuspensionState(val label: String, val background: Color, val text: Color) {
    OPEN("OPEN", Color(0xFF2E7D32), Color.White),   // zielony
    PEDAL("PEDAL", Color(0xFFF57C00), Color.Black), // pomarańczowy
    LOCK("LOCK", Color(0xFFC62828), Color.White),   // czerwony
    UNKNOWN("?", Color(0xFF616161), Color.White),
    NO_DATA("--", Color(0xFF303030), Color.White),
    ;

    companion object {
        /**
         * ⚠️ DO SPRAWDZENIA NA URZĄDZENIU.
         *
         * SDK (karoo-ext) zwraca pozycję jako liczbę całkowitą (FIELD_SUSPENSION_STATE_*),
         * ale nie dokumentuje, która liczba to Open, Pedal, a która Lock.
         * Poniższe przypisanie to założenie. Po pierwszej instalacji pole pokazuje
         * surową liczbę (SHOW_RAW_VALUE = true): porównaj ją z natywnym polem
         * "Fork Position" Karoo i popraw tu cyfry, jeśli trzeba.
         */
        fun fromRaw(raw: Int?): SuspensionState = when (raw) {
            null -> NO_DATA
            0 -> OPEN
            1 -> PEDAL
            2 -> LOCK
            else -> UNKNOWN
        }

        /** Pokazuj surową liczbę w rogu pola. Wyłącz po sprawdzeniu mapowania. */
        const val SHOW_RAW_VALUE = true
    }
}
