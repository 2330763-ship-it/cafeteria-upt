package comedorapp

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import comedorapp.di.initKoin

/** Launcher de escritorio para pruebas rápidas. */
fun main() {
    initKoin("http://localhost:8080")
    application {
        Window(onCloseRequest = ::exitApplication, title = "ComedorApp") {
            App()
        }
    }
}
