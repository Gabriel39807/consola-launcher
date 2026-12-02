package com.consola.launcher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.consola.launcher.home.Destination
import com.consola.launcher.home.HomeScreen
import com.consola.launcher.settings.FontChoice
import com.consola.launcher.setup.SetupScreen
import com.consola.launcher.setup.SetupSteps
import com.consola.launcher.setup.readDeviceState
import com.consola.launcher.ui.ConsolaTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    // "Personalizar" del panel rápido pide abrir directo en Ajustes; el botón "Todas las apps", en Apps. Como es
    // singleTask, puede llegar con la app ya abierta (onNewIntent): es un pedido que la pantalla atiende y después baja.
    private val openRequest = MutableStateFlow<Destination?>(null)
    // Ajustes → Sistema → "Asistente de configuración" lo vuelve a abrir.
    private val setupRequested = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            openRequest.value = intent.destination()
            setupRequested.value = intent.getBooleanExtra(EXTRA_SETUP, false)
        }
        val graph = (application as ConsolaApp).graph
        val fonts = graph.settings.settings.map { it.font }
        setContent {
            // La letra se elige en Ajustes → Temas: al cambiarla, toda la app se redibuja con la nueva.
            val font by fonts.collectAsStateWithLifecycle(initialValue = FontChoice.System)
            val open by openRequest.collectAsStateWithLifecycle()
            val requested by setupRequested.collectAsStateWithLifecycle()
            val settings by graph.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            // La primera vez en una tele nueva: si falta lo esencial (que Home abra Consola), primero el asistente.
            // Se decide UNA vez, al leer los ajustes: después de "Ahora no" no vuelve a aparecer solo.
            var firstRun by remember { mutableStateOf<Boolean?>(null) }
            LaunchedEffect(settings != null) {
                val loaded = settings ?: return@LaunchedEffect
                if (firstRun == null) firstRun = SetupSteps.shouldShowOnStart(loaded.setupDismissed, readDeviceState(this@MainActivity))
            }
            ConsolaTheme(font) {
                if (requested || firstRun == true) {
                    SetupScreen(onDone = {
                        firstRun = false
                        setupRequested.value = false
                        lifecycleScope.launch { graph.settings.update { it.copy(setupDismissed = true) } }
                    })
                } else {
                    HomeScreen(openRequest = open, onOpenHandled = { openRequest.value = null })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_SETUP, false)) setupRequested.value = true
        // Home con Consola ya abierta (en Ajustes, en Apps...): volvés al Inicio, como en cualquier tele.
        val requested = intent.destination() ?: Destination.Home.takeIf { intent.hasCategory(Intent.CATEGORY_HOME) }
        requested?.let { openRequest.value = it }
    }

    private fun Intent.destination(): Destination? =
        getStringExtra(EXTRA_DESTINATION)?.let { name -> Destination.entries.firstOrNull { it.name == name } }

    companion object {
        private const val EXTRA_DESTINATION = "destination"
        private const val EXTRA_SETUP = "setup"

        fun open(context: Context, destination: Destination): Intent =
            Intent(context, MainActivity::class.java).putExtra(EXTRA_DESTINATION, destination.name)

        fun openSetup(context: Context): Intent =
            Intent(context, MainActivity::class.java).putExtra(EXTRA_SETUP, true)
    }
}
