package com.consola.launcher.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupStepsTest {

    private val nothing = DeviceState(consolaIsDefaultHome = false, homeServiceOn = false, musicAccess = false, musicScreenExists = true)

    @Test
    fun `de entrada falta hacer a Consola el inicio`() {
        val steps = SetupSteps.of(nothing)
        assertEquals(StepStatus.Pending, steps.first { it.id == StepId.Home }.status)
        assertFalse(SetupSteps.isEssentialDone(nothing))
    }

    @Test
    fun `el inicio queda listo con el servicio prendido o con Consola de inicio por PC`() {
        assertTrue(SetupSteps.isEssentialDone(nothing.copy(homeServiceOn = true)))
        assertTrue(SetupSteps.isEssentialDone(nothing.copy(consolaIsDefaultHome = true)))
    }

    @Test
    fun `si la tele no tiene la pantalla de acceso a notificaciones, la musica se marca como no disponible`() {
        val steps = SetupSteps.of(nothing.copy(musicScreenExists = false))
        assertEquals(StepStatus.Unavailable, steps.first { it.id == StepId.Music }.status)
    }

    @Test
    fun `cada paso hecho se marca hecho`() {
        val steps = SetupSteps.of(DeviceState(consolaIsDefaultHome = true, homeServiceOn = true, musicAccess = true, musicScreenExists = true))
        assertTrue(steps.all { it.status == StepStatus.Done })
    }

    @Test
    fun `el asistente aparece solo la primera vez y si falta lo esencial`() {
        assertTrue(SetupSteps.shouldShowOnStart(setupDismissed = false, state = nothing))
        assertFalse(SetupSteps.shouldShowOnStart(setupDismissed = true, state = nothing))
        assertFalse(SetupSteps.shouldShowOnStart(setupDismissed = false, state = nothing.copy(consolaIsDefaultHome = true)))
    }
}
