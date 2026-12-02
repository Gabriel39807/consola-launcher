package com.consola.launcher.keys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTakeoverTest {

    private val own = "com.consola.launcher"
    private val googleTv = HomeCandidate("com.google.android.apps.tv.launcherx", "com.google.android.apps.tv.launcherx.home.HomeActivity", 2)
    private val setupWizard = HomeCandidate("com.google.android.tungsten.setupwraith", "com.google.android.tungsten.setupwraith.RecoveryActivity", 1)
    private val consola = HomeCandidate(own, "com.consola.launcher.MainActivity", 0)
    private val fallback = HomeCandidate("com.android.tv.settings", "com.android.tv.settings.system.FallbackHome", -1000)

    @Test
    fun `los rivales son los inicios que le ganan a Consola, en cualquier marca`() {
        val rivals = HomeTakeover.rivals(listOf(googleTv, setupWizard, consola, fallback), own)
        assertEquals(listOf(googleTv, setupWizard), rivals)
    }

    @Test
    fun `el respaldo de Ajustes no es un rival aunque sea un inicio`() {
        assertTrue(HomeTakeover.rivals(listOf(consola, fallback), own).isEmpty())
    }

    @Test
    fun `sin PC el boton Home se atrapa y abre Consola`() {
        assertTrue(HomeTakeover.interceptsHome(consolaIsDefault = false))
    }

    @Test
    fun `con Consola de inicio de verdad Home sigue su camino`() {
        assertFalse(HomeTakeover.interceptsHome(consolaIsDefault = true))
    }

    @Test
    fun `cuando aparece la pantalla de inicio de fabrica, Consola la tapa`() {
        val rivals = listOf(googleTv)
        assertTrue(HomeTakeover.coversWindow(googleTv.packageName, googleTv.activity, rivals, consolaIsDefault = false, msSinceLastCover = 10_000))
    }

    @Test
    fun `otras pantallas del inicio de Google, como su panel de ajustes, no se tapan`() {
        val panel = "com.google.android.apps.tv.launcherx.dashboard.DashboardHandler"
        assertFalse(HomeTakeover.coversWindow(googleTv.packageName, panel, listOf(googleTv), consolaIsDefault = false, msSinceLastCover = 10_000))
    }

    @Test
    fun `no se tapa dos veces seguidas, para no entrar en un ida y vuelta`() {
        assertFalse(HomeTakeover.coversWindow(googleTv.packageName, googleTv.activity, listOf(googleTv), consolaIsDefault = false, msSinceLastCover = 300))
    }

    @Test
    fun `si Consola ya es el inicio no hace falta tapar nada`() {
        assertFalse(HomeTakeover.coversWindow(googleTv.packageName, googleTv.activity, listOf(googleTv), consolaIsDefault = true, msSinceLastCover = 10_000))
    }

    @Test
    fun `el boton Ajustes abre el panel nativo si existe y el de Consola si no`() {
        assertEquals(PanelTarget.System, QuickPanelChoice.Auto.target(systemPanelAvailable = true))
        assertEquals(PanelTarget.Consola, QuickPanelChoice.Auto.target(systemPanelAvailable = false))
        assertEquals(PanelTarget.Consola, QuickPanelChoice.Consola.target(systemPanelAvailable = true))
        // Si elegiste el de la tele pero no existe, igual tiene que abrir algo.
        assertEquals(PanelTarget.Consola, QuickPanelChoice.System.target(systemPanelAvailable = false))
    }
}
