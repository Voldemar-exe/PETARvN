package org.example.project

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.example.project.backend.LocalRuntimeBackend
import org.example.project.ui.ProcessorApp
import org.example.project.ui.ProcessorController
import java.awt.Dimension

fun main() = application {
    val backend = remember { LocalRuntimeBackend() }
    val controller = remember { ProcessorController(backend = backend) }

    DisposableEffect(Unit) {
        onDispose(controller::close)
    }

    Window(
        onCloseRequest = {
            controller.close()
            exitApplication()
        },
        title = "Вариант 10 — Двухадресная фон-Неймана",
        state = rememberWindowState(width = 1440.dp, height = 900.dp),
    ) {
        LaunchedEffect(window) {
            window.minimumSize = Dimension(1180, 760)
        }
        ProcessorApp(controller)
    }
}