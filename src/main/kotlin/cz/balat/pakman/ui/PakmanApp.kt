package cz.balat.pakman.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

/** Otevře okno hry; blokuje, dokud uživatel okno nezavře. */
fun runUi() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Pakman",
        state = rememberWindowState(width = 600.dp, height = 700.dp),
    ) {
        MaterialTheme {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Pakman — herní plocha přibude ve fázi 3")
            }
        }
    }
}
