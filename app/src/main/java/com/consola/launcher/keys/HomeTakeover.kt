package com.consola.launcher.keys

/** Una app que se ofrece como pantalla de inicio (lo que Android lista para el botón Home). */
data class HomeCandidate(val packageName: String, val activity: String, val priority: Int)

/**
 * El modo "sin PC": en cualquier Google TV / Android TV, Consola hace de inicio sin desactivar el de fábrica.
 *
 * Android elige el inicio por PRIORIDAD: el de fábrica (Google TV, Android TV, el de cada marca) le gana a cualquier
 * app instalada, y solo se puede apagar por ADB. Sin PC, el servicio de accesibilidad hace dos cosas: atrapa el botón
 * Home, y cuando la pantalla de inicio de fábrica aparece igual (al prender la tele o al salir de una app), la tapa
 * abriendo Consola. No hay una lista de marcas: los rivales son los que Android dice que son inicios. Puro: se testea
 * sin Android.
 */
object HomeTakeover {
    // El "inicio de emergencia" de Ajustes (prioridad -1000): no es un rival, es la red por si no hay ninguno.
    private const val SETTINGS_FALLBACK = "com.android.tv.settings"

    // Después de tapar el inicio, ignoramos sus ventanas un rato: al abrir Consola puede asomar de nuevo.
    private const val COVER_COOLDOWN_MS = 1_500L

    fun rivals(candidates: List<HomeCandidate>, own: String): List<HomeCandidate> =
        candidates.filter { it.packageName != own && it.packageName != SETTINGS_FALLBACK && it.priority >= 0 }

    /** Si Consola ya es el inicio de verdad (se configuró con PC), Home sigue su camino solo. */
    fun interceptsHome(consolaIsDefault: Boolean): Boolean = !consolaIsDefault

    /**
     * ¿Tapamos esta ventana con Consola? Solo si es la PANTALLA DE INICIO de un rival (no sus otras pantallas, como el
     * panel de ajustes de Google TV) y no acabamos de tapar.
     */
    fun coversWindow(
        packageName: String,
        className: String,
        rivals: List<HomeCandidate>,
        consolaIsDefault: Boolean,
        msSinceLastCover: Long,
    ): Boolean {
        if (consolaIsDefault || msSinceLastCover < COVER_COOLDOWN_MS) return false
        return rivals.any { it.packageName == packageName && it.activity == className }
    }
}

/** Qué panel abre el botón Ajustes. Auto: el de la tele si existe (Google TV prendido), si no el de Consola. */
enum class QuickPanelChoice {
    Auto, Consola, System;

    fun target(systemPanelAvailable: Boolean): PanelTarget = when {
        this == Consola -> PanelTarget.Consola
        systemPanelAvailable -> PanelTarget.System
        // Elegiste el de la tele pero esta tele no lo tiene (inicio de Google apagado): el botón no puede quedar muerto.
        else -> PanelTarget.Consola
    }
}

enum class PanelTarget { System, Consola }
