package com.consola.launcher.keys

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.consola.launcher.ConsolaApp
import com.consola.launcher.MainActivity
import com.consola.launcher.home.Destination
import com.consola.launcher.home.SystemActions
import com.consola.launcher.quickpanel.QuickPanelOverlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * El servicio del control remoto. Hace que Consola funcione como inicio en CUALQUIER Google TV / Android TV:
 *
 * - **Botón Home (modo sin PC):** si el inicio de fábrica sigue prendido, Home abre Consola. Y cuando la pantalla de
 *   inicio de fábrica aparece igual (al prender la tele, al salir de una app), Consola la tapa. Con la PC
 *   (debloat.ps1) Consola ya es el inicio de verdad y Home sigue su camino.
 * - **Botón Ajustes:** el panel nativo de la tele si existe; si no (inicio de Google apagado), el de Consola. Un toque
 *   abre el panel; mantenerlo 3 segundos, los ajustes completos.
 * - **Botones huérfanos:** los que solo atendía el inicio de Google, cuando está apagado.
 *
 * Solo mira esas teclas y, para tapar el inicio de fábrica, el NOMBRE de la pantalla que se abre en las apps de inicio
 * (nada de otras apps ni de lo que hay en pantalla).
 */
class SettingsKeyService : AccessibilityService() {

    private val button = SettingsButton()
    private val handler = Handler(Looper.getMainLooper())
    // Los tiempos de KeyEvent están en la misma base que uptimeMillis.
    private val holdCheck = Runnable { button.onHoldCheck(SystemClock.uptimeMillis())?.let(::perform) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var environment: HomeEnvironment
    private var panel: QuickPanelOverlay? = null
    private var panelChoice = QuickPanelChoice.Auto

    // Lo que la tele dice de sí misma. Se vuelve a leer cuando se instala/desactiva una app (el inicio de fábrica,
    // por ejemplo, con el script de la PC).
    private var rivals: List<HomeCandidate> = emptyList()
    private var consolaIsDefault = false
    private var systemPanel = false
    private var lastCoverAt = 0L
    // Home se atrapa al apretar: al soltar abrimos Consola. Así no queda "medio" Home en el sistema.
    private var homePressed = false

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            panel?.close(animated = false)
        }
    }

    private val packagesChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refreshEnvironment()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        environment = HomeEnvironment(this)
        // La capa se arma YA, escondida: el primer toque del botón no tiene que esperar a que se cree.
        panel = QuickPanelOverlay(this).also { it.attach() }
        ContextCompat.registerReceiver(this, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        val packages = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, packagesChanged, packages, ContextCompat.RECEIVER_NOT_EXPORTED)
        refreshEnvironment()
        scope.launch {
            (application as ConsolaApp).graph.settings.settings.map { it.quickPanel }.distinctUntilChanged().collect { panelChoice = it }
        }
    }

    private fun refreshEnvironment() {
        rivals = environment.rivals()
        consolaIsDefault = environment.consolaIsDefaultHome()
        systemPanel = environment.systemPanelAvailable()
        // Para tapar el inicio de fábrica solo escuchamos las ventanas de las apps de inicio (y solo si hace falta).
        serviceInfo = serviceInfo?.apply {
            val watch = if (consolaIsDefault) emptyList() else rivals.map { it.packageName }.distinct()
            packageNames = (watch.ifEmpty { listOf(packageName) }).toTypedArray()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val now = SystemClock.elapsedRealtime()
        val covers = HomeTakeover.coversWindow(
            packageName = event.packageName?.toString().orEmpty(),
            className = event.className?.toString().orEmpty(),
            rivals = rivals,
            consolaIsDefault = consolaIsDefault,
            msSinceLastCover = now - lastCoverAt,
        )
        if (covers) openConsolaHome()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_HOME) return onHome(event)

        // Botones que solo atendía el inicio de Google (al soltarlos, como cualquier botón).
        RemoteKeys.shortcutFor(event.keyCode)?.let { shortcut ->
            if (!RemoteKeys.handles(shortcut, systemPanel)) return false
            if (event.action == KeyEvent.ACTION_UP && event.repeatCount == 0) run(shortcut)
            return true
        }

        if (!RemoteKeys.isSettingsKey(event.keyCode)) return false
        // Con el panel nativo disponible (y elegido), el botón Ajustes es de la tele: lo dejamos pasar entero.
        if (panelChoice.target(systemPanel) == PanelTarget.System) return false
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (button.onDown(event.eventTime, event.repeatCount)) {
                handler.removeCallbacks(holdCheck)
                handler.postDelayed(holdCheck, SettingsButton.HOLD_MS)
            }
            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(holdCheck)
                button.onUp(event.eventTime)?.let(::perform)
            }
        }
        // Apretar y soltar se atrapan siempre: si dejáramos pasar alguno, Android buscaría el panel de Google.
        return true
    }

    private fun onHome(event: KeyEvent): Boolean {
        panel?.close(animated = false)
        if (!HomeTakeover.interceptsHome(consolaIsDefault)) return false
        when (event.action) {
            KeyEvent.ACTION_DOWN -> homePressed = true
            KeyEvent.ACTION_UP -> if (homePressed) {
                homePressed = false
                openConsolaHome()
            }
        }
        return true
    }

    /** Consola al frente, en la pestaña Inicio (MainActivity lo trata como un Home de verdad). */
    private fun openConsolaHome() {
        lastCoverAt = SystemClock.elapsedRealtime()
        val intent = Intent(this, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        // Los servicios de accesibilidad pueden abrir pantallas aunque no estén a la vista.
        runCatching { startActivity(intent) }
    }

    private fun run(shortcut: RemoteShortcut) {
        when (shortcut) {
            RemoteShortcut.QuickPanel -> panel?.toggle()
            RemoteShortcut.AllApps -> {
                panel?.close(animated = false)
                startActivity(MainActivity.open(this, Destination.Apps).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            RemoteShortcut.LiveTv -> {
                panel?.close(animated = false)
                SystemActions.openLiveTv(this)
            }
        }
    }

    private fun perform(action: ButtonAction) {
        when (action) {
            ButtonAction.QuickPanel -> panel?.toggle()
            ButtonAction.FullSettings -> {
                panel?.close(animated = false)
                SystemActions.openTvSettings(this)
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(screenOff) }
        runCatching { unregisterReceiver(packagesChanged) }
        scope.cancel()
        panel?.destroy()
        panel = null
        super.onDestroy()
    }

    override fun onInterrupt() = Unit
}
