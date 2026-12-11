package comedorapp

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

/** Launcher de escritorio solo para validar compilación en Fase 1. */
fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "ComedorApp") {
        App()
    }
}
