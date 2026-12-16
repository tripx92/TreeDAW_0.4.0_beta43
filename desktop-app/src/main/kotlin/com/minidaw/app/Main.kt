package com.minidaw.app

import android.content.Context
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

/** Точка входа TreeDAW Desktop (Compose Multiplatform): окно 1440x900, нативная библиотека libminidaw (-Djava.library.path), состояние в ~/.treedaw. */
fun main() {
    // beta43: Dispatchers.Main init
    if (System.getenv("SKIKO_RENDER_API").isNullOrBlank()) runCatching { System.setProperty("skiko.renderApi", "SOFTWARE") }
    runCatching {
        val lc = Class.forName("kotlinx.coroutines.internal.MainDispatcherLoader")
        val f = lc.getDeclaredField("dispatcher").apply { isAccessible = true }
        val mf = java.lang.reflect.Field::class.java.getDeclaredField("modifiers").apply { isAccessible = true }
        mf.setInt(f, f.modifiers and java.lang.reflect.Modifier.FINAL.inv())
        f.set(null, compat.SwingMainDispatcher(false))
    }
    // Принудительная инициализация Dispatchers.Main для Swing без ServiceLoader
    runCatching {
        val loaderClass = Class.forName("kotlinx.coroutines.internal.MainDispatcherLoader")
        val field = loaderClass.getDeclaredField("dispatcher")
        field.isAccessible = true
        val modifiers = java.lang.reflect.Field::class.java.getDeclaredField("modifiers")
        modifiers.isAccessible = true
        modifiers.setInt(field, field.modifiers and java.lang.reflect.Modifier.FINAL.inv())
        field.set(null, compat.SwingMainDispatcher(false))
    }
    application {
        val ui = remember { UiState(Context()) }
        LaunchedEffect(Unit) { ui.start(true); ui.startAutosave(); ui.resumeInput() }
        val shutdown = {
            runCatching { ui.autosave() }; runCatching { ui.browserStopPreview() }; runCatching { ui.midi.stop() }; runCatching { Native.nativeStop() }
        }
        Window(onCloseRequest = { shutdown(); exitApplication() }, title = "TreeDAW", state = rememberWindowState(size = DpSize(1440.dp, 900.dp)),
            onKeyEvent = { e ->
                // onKeyEvent: срабатывает, только если текстовое поле не забрало клавишу (в редакторах Space и Ctrl+Z остаются их)
                if (e.type != KeyEventType.KeyDown) false
                else if (e.isCtrlPressed || e.isMetaPressed) when (e.key) {
                    Key.Z -> { if (e.isShiftPressed) ui.redo() else ui.undo(); true }
                    Key.Y -> { ui.redo(); true }
                    Key.F -> { ui.showBrowser = true; true }
                    else -> false
                } else when (e.key) {
                    Key.Spacebar -> { ui.togglePlay(); true }
                    Key.F1 -> { Help.on = !Help.on; true }
                    else -> false
                }
            }) {
            BoxWithConstraints {
                CompositionLocalProvider(LocalConfiguration provides Configuration(maxWidth.value.toInt(), maxHeight.value.toInt())) { TreeTheme { Root(ui) } }
            }
        }
    }
}
