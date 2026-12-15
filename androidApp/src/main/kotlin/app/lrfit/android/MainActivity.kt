package app.lrfit.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.lrfit.android.ui.LrFitTheme
import app.lrfit.android.ui.inicio.TelaInicio

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LrFitTheme {
                TelaInicio()
            }
        }
    }
}
