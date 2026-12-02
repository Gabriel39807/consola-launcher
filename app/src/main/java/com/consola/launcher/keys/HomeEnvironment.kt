package com.consola.launcher.keys

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * Lo que la tele dice de sí misma: qué apps se ofrecen como inicio, cuál gana, y si su panel de ajustes nativo existe.
 * Lo usan el servicio (para decidir qué atrapar) y el asistente de configuración (para mostrar qué falta).
 */
class HomeEnvironment(context: Context) {

    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

    val ownPackage: String = appContext.packageName

    /** Todas las apps que se ofrecen como inicio, con su prioridad (la que usa Android para elegir). */
    fun candidates(): List<HomeCandidate> =
        packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY).map {
            HomeCandidate(it.activityInfo.packageName, it.activityInfo.name, it.priority)
        }

    fun rivals(): List<HomeCandidate> = HomeTakeover.rivals(candidates(), ownPackage)

    /** Consola es el inicio de VERDAD (se desactivó el de fábrica con la PC). */
    fun consolaIsDefaultHome(): Boolean =
        packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == ownPackage

    /**
     * ¿Existe el panel de ajustes de la tele? En Google TV lo da su inicio: si está prendido (modo sin PC), el botón
     * Ajustes puede seguir abriendo ese panel.
     */
    fun systemPanelAvailable(): Boolean =
        packageManager.resolveActivity(Intent(ACTION_SYSTEM_PANEL), 0) != null

    /** El servicio de accesibilidad de Consola está prendido (modo sin PC). */
    fun homeServiceOn(): Boolean {
        val enabled = Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val service = ComponentName(appContext, SettingsKeyService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == service }
    }

    private companion object {
        const val ACTION_SYSTEM_PANEL = "android.app.action.TOGGLE_NOTIFICATION_HANDLER_PANEL"
    }
}
