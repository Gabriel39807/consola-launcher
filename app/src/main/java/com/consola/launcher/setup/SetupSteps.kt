package com.consola.launcher.setup

/** Lo que el asistente necesita saber de la tele. Se lee cada vez que volvés a la pantalla (por si activaste algo). */
data class DeviceState(
    /** Consola es el inicio de verdad: se configuró con la PC (debloat.ps1). */
    val consolaIsDefaultHome: Boolean,
    /** El servicio de accesibilidad de Consola está prendido: atrapa Home sin PC. */
    val homeServiceOn: Boolean,
    /** Acceso a notificaciones: para ver qué está sonando. */
    val musicAccess: Boolean,
    /** Algunas teles no tienen la pantalla para dar ese acceso (se da por PC). */
    val musicScreenExists: Boolean,
)

enum class StepId { Home, Music }
enum class StepStatus { Pending, Done, Unavailable }

data class SetupStep(val id: StepId, val status: StepStatus)

/** Los pasos de la configuración inicial y cuándo mostrarla. Puro: se testea sin Android. */
object SetupSteps {

    fun of(state: DeviceState): List<SetupStep> = listOf(
        SetupStep(StepId.Home, if (isEssentialDone(state)) StepStatus.Done else StepStatus.Pending),
        SetupStep(
            StepId.Music,
            when {
                state.musicAccess -> StepStatus.Done
                !state.musicScreenExists -> StepStatus.Unavailable
                else -> StepStatus.Pending
            },
        ),
    )

    /** Lo único imprescindible: que el botón Home lleve a Consola (sin PC con el servicio, o con PC). */
    fun isEssentialDone(state: DeviceState): Boolean = state.consolaIsDefaultHome || state.homeServiceOn

    /** Se muestra al abrir Consola mientras falte lo esencial, hasta que lo termines o lo saltees. */
    fun shouldShowOnStart(setupDismissed: Boolean, state: DeviceState): Boolean = !setupDismissed && !isEssentialDone(state)
}
