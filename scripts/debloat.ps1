<#
.SYNOPSIS
    Deja Consola como el inicio de la tele, en cualquier Google TV / Android TV (Google, Sony, TCL, Xiaomi...).

.DESCRIPTION
    Pregunta a la tele qué app gana el botón Home y la desactiva, hasta que gane Consola. No hace falta saber
    cómo se llama el inicio de cada marca. Usa "pm disable-user", que es REVERSIBLE: no borra nada, y anota lo
    que desactivó para que restore.ps1 lo vuelva a activar. Probá primero con -WhatIf.

    ¿Sin PC? No hace falta este script: Consola también funciona como inicio con el asistente de la tele
    (Ajustes → Sistema → Asistente de configuración). La PC sirve para que el inicio de fábrica no se asome nunca.

.EXAMPLE
    .\debloat.ps1 -Device 192.168.1.50:5555 -WhatIf
    .\debloat.ps1 -Device 192.168.1.50:5555
    .\debloat.ps1 -Device 192.168.1.50:5555 -KeepGoogleScreensaver
#>
[CmdletBinding(SupportsShouldProcess)]
param(
    [Parameter(Mandatory)] [string] $Device,

    # Desactiva el protector de pantalla de Google (el que muestra recomendaciones).
    [switch] $IncludeAmbientMode,

    # No cambia el protector de pantalla (igual se puede activar después desde Ajustes → Sistema).
    [switch] $KeepGoogleScreensaver
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\common.ps1"

Assert-DeviceConnected

# Si desactivás el home de Google SIN tener otro instalado, la tele no tiene a dónde volver: pantalla negra.
if (-not (Test-PackageInstalled $LauncherPackage)) {
    throw "Consola no está instalado en la tele. Instalalo primero: adb install consola-launcher.apk"
}

# Android elige el Home por PRIORIDAD antes que por preferencia: el inicio de fábrica (y a veces el asistente de
# configuración) le gana a Consola aunque se lo marque como preferido. Desactivamos al que gane, de a uno, hasta que
# gane Consola. Así funciona en cualquier marca, sin una lista de nombres.
$stateFile = Get-StateFile
for ($round = 1; $round -le 5; $round++) {
    $winner = Get-HomeWinner
    if (-not $winner -or $winner -eq $LauncherPackage) { break }
    if ($winner -eq 'com.android.tv.settings') {
        Write-Warning "El Home cae en el respaldo de Ajustes: no lo toco. Probá apretar Home y elegir Consola."
        break
    }
    if (-not $PSCmdlet.ShouldProcess($winner, 'pm disable-user (le gana el botón Home a Consola)')) { break }
    Invoke-Adb shell pm disable-user '--user' 0 $winner | Out-Null
    Add-Content -Path $stateFile -Value $winner
    Write-Host "Desactivado: $winner (le ganaba el botón Home a Consola)" -ForegroundColor Green
}

if ($IncludeAmbientMode -and (Test-PackageInstalled $AmbientMode) -and $PSCmdlet.ShouldProcess($AmbientMode, 'pm disable-user')) {
    Invoke-Adb shell pm disable-user '--user' 0 $AmbientMode | Out-Null
    Add-Content -Path $stateFile -Value $AmbientMode
    Write-Host "Desactivado: $AmbientMode" -ForegroundColor Green
}

# Google TV no tiene pantalla para elegir el protector. Con este permiso, Consola lo cambia desde
# Ajustes → Sistema. Es un permiso que solo se puede dar por ADB: por eso va acá.
if ($PSCmdlet.ShouldProcess($LauncherPackage, 'pm grant WRITE_SECURE_SETTINGS')) {
    Invoke-Adb shell pm grant $LauncherPackage android.permission.WRITE_SECURE_SETTINGS | Out-Null
    Write-Host "Permiso para elegir el protector de pantalla: concedido" -ForegroundColor Green
}
# El widget "Reproduciendo ahora" necesita ver las sesiones de medios (también se puede dar desde la tele).
if ($PSCmdlet.ShouldProcess($MediaListenerComponent, 'cmd notification allow_listener')) {
    Invoke-Adb shell cmd notification allow_listener $MediaListenerComponent | Out-Null
    Write-Host "Widget de música: habilitado" -ForegroundColor Green
}
# El servicio del control: el botón Ajustes (el panel nativo vive dentro del inicio de fábrica, que acabamos de
# apagar) y los botones que solo atendía ese inicio.
if ($PSCmdlet.ShouldProcess($SettingsKeyComponent, 'activar servicio de accesibilidad')) {
    $services = Get-SecureList 'enabled_accessibility_services'
    if ($services -notcontains $SettingsKeyComponent) {
        Set-SecureList 'enabled_accessibility_services' ($services + $SettingsKeyComponent)
    }
    Invoke-Adb shell settings put secure accessibility_enabled 1 | Out-Null
    Write-Host "Botones del control: habilitados" -ForegroundColor Green
}
if (-not $KeepGoogleScreensaver -and $PSCmdlet.ShouldProcess($DreamComponent, 'protector de pantalla')) {
    Invoke-Adb shell settings put secure screensaver_components $DreamComponent | Out-Null
    Write-Host "Protector de pantalla: tu fondo con la hora" -ForegroundColor Green
}

# Compila Consola por adelantado: sin esto, las primeras veces Android la interpreta y el panel y las
# animaciones se sienten trabados hasta que "entra en calor".
if ($PSCmdlet.ShouldProcess($LauncherPackage, 'cmd package compile -m speed')) {
    Invoke-Adb shell cmd package compile -m speed -f $LauncherPackage | Out-Null
    Write-Host "Consola compilada para que vaya fluida" -ForegroundColor Green
}

if ($PSCmdlet.ShouldProcess($LauncherComponent, 'cmd package set-home-activity')) {
    Invoke-Adb shell cmd package set-home-activity $LauncherComponent | Out-Null
    Invoke-Adb shell input keyevent KEYCODE_HOME | Out-Null
    Write-Host "Listo. Apretá Home en el control: tendría que abrir Consola." -ForegroundColor Cyan
    Write-Host "Si algo salió mal: .\restore.ps1 -Device $Device"
}
