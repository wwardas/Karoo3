package pl.karoo.fasuspension

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/** Minimalny ekran aplikacji. Całe działanie jest w FaSuspensionExtension. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(
            TextView(this).apply {
                gravity = Gravity.CENTER
                textSize = 18f
                text = "FA Suspension Color\n\nDodaj pole \"FA Widelec (kolor)\" na stronie danych w profilu jazdy."
            },
        )
    }
}
