package comedorapp

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

/** Launcher de escritorio para pruebas rápidas. */
fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "ComedorApp") {
        App()
    }
}
