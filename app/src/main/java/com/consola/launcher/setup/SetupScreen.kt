package com.consola.launcher.setup

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.consola.launcher.R
import com.consola.launcher.keys.HomeEnvironment
import com.consola.launcher.settings.SettingsRow
import com.consola.launcher.ui.TvSafeArea

/** Lee lo que la tele tiene configurado. Se vuelve a leer cada vez que volvés al asistente desde los ajustes de la tele. */
internal fun readDeviceState(context: Context): DeviceState {
    val environment = HomeEnvironment(context)
    return DeviceState(
        consolaIsDefaultHome = environment.consolaIsDefaultHome(),
        homeServiceOn = environment.homeServiceOn(),
        musicAccess = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName),
        musicScreenExists = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).resolveActivity(context.packageManager) != null,
    )
}

/**
 * La configuración inicial en la tele, SIN PC: cada paso dice si ya está y abre la pantalla de la tele donde se activa.
 * Aparece sola la primera vez (mientras falte lo esencial) y se vuelve a abrir desde Ajustes → Sistema.
 */
@Composable
fun SetupScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(readDeviceState(context)) }
    // Al volver de los ajustes de la tele (donde activaste algo), se ve el tilde sin tener que salir.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { state = readDeviceState(context) }
    val steps = SetupSteps.of(state)
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(Color(0xFF0B1030), Color(0xFF1B0F33), Color(0xFF07070C)))),
    ) {
        Column(
            Modifier
                .align(Alignment.Center)
                .widthIn(max = 720.dp)
                .padding(horizontal = TvSafeArea.Horizontal, vertical = TvSafeArea.Vertical),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.setup_subtitle), style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.height(8.dp))

            val home = steps.first { it.id == StepId.Home }
            SettingsRow(
                icon = if (home.status == StepStatus.Done) Icons.Default.Check else Icons.Default.Home,
                title = stringResource(R.string.setup_home_title),
                description = stringResource(if (home.status == StepStatus.Done) R.string.setup_home_done else R.string.setup_home_desc),
                onClick = { openSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                modifier = Modifier.focusRequester(firstFocus),
            )
            val music = steps.first { it.id == StepId.Music }
            SettingsRow(
                icon = if (music.status == StepStatus.Done) Icons.Default.Check else Icons.Default.PlayArrow,
                title = stringResource(R.string.setup_music_title),
                description = stringResource(
                    when (music.status) {
                        StepStatus.Done -> R.string.setup_music_done
                        StepStatus.Unavailable -> R.string.setup_music_unavailable
                        StepStatus.Pending -> R.string.setup_music_desc
                    },
                ),
                onClick = { openSettings(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
            )
            SettingsRow(
                icon = Icons.Default.Info,
                title = stringResource(R.string.setup_pc_title),
                description = stringResource(R.string.setup_pc_desc),
                onClick = {},
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsRow(
                    title = stringResource(if (SetupSteps.isEssentialDone(state)) R.string.setup_finish else R.string.setup_later),
                    onClick = onDone,
                    modifier = Modifier.width(260.dp),
                )
            }
        }
    }
}

private fun openSettings(context: Context, action: String) {
    runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
