# Funciones compartidas. Se carga con: . "$PSScriptRoot\common.ps1"
# Requiere que el script que lo carga tenga un parámetro $Device (ej: 192.168.1.50:5555).

$LauncherPackage = 'com.consola.launcher'
$LauncherComponent = "$LauncherPackage/.MainActivity"
$DreamComponent = "$LauncherPackage/.dream.BackgroundDream"
$MediaListenerComponent = "$LauncherPackage/com.consola.launcher.widgets.MediaListener"
$SettingsKeyComponent = "$LauncherPackage/com.consola.launcher.keys.SettingsKeyService"

# Paquetes que se pueden desactivar. TODOS son reversibles con restore.ps1.
$GoogleHome = 'com.google.android.apps.tv.launcherx'        # El inicio de Google TV: recomendaciones y publicidad
$SetupWraith = 'com.google.android.tungsten.setupwraith'    # En algunos firmwares, el Home cae acá si falta launcherx
$AmbientMode = 'com.google.android.apps.tv.dreamx'          # Protector de pantalla de Google con recomendaciones

function Invoke-Adb {
    # En Windows PowerShell 5.1, si adb escribe en stderr y la preferencia es 'Stop', el script se corta
    # aunque adb haya terminado bien. Por eso decidimos por el código de salida, no por stderr.
    $ErrorActionPreference = 'Continue'
    $output = & adb -s $Device @args 2>&1 | ForEach-Object { "$_".Trim() }
    if ($LASTEXITCODE -ne 0) {
        throw "adb $($args -join ' ') falló:`n$($output -join "`n")"
    }
    $output
}

# Android guarda los servicios de accesibilidad activos como "a/b:c/d". Agregamos o sacamos el nuestro
# SIN pisar los que ya tenga la tele (un lector de pantalla, por ejemplo).
function Get-SecureList([string] $Key) {
    $value = @(Invoke-Adb shell settings get secure $Key)[0]
    if (-not $value -or $value -eq 'null') { return @() }
    return @($value -split ':' | Where-Object { $_ })
}

function Set-SecureList([string] $Key, [string[]] $Items) {
    if ($Items.Count -eq 0) {
        Invoke-Adb shell settings delete secure $Key | Out-Null
    } else {
        Invoke-Adb shell settings put secure $Key ($Items -join ':') | Out-Null
    }
}

# Qué app gana HOY el botón Home (la que Android abriría). Cada marca tiene su inicio: no hace falta conocerlo.
function Get-HomeWinner {
    $resolved = @(Invoke-Adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME)
    $component = ($resolved | Where-Object { $_ -match '/' } | Select-Object -Last 1)
    if (-not $component) { return $null }
    return ($component -split '/')[0].Trim()
}

# Lo que desactivó debloat.ps1 en cada tele, para que restore.ps1 lo vuelva a activar aunque sea de otra marca.
function Get-StateFile {
    $folder = Join-Path $env:LOCALAPPDATA 'ConsolaLauncher'
    New-Item -ItemType Directory -Force -Path $folder | Out-Null
    return Join-Path $folder ("disabled-" + ($Device -replace '[^\w.-]', '_') + ".txt")
}

function Test-PackageInstalled([string] $Package) {
    $packages = Invoke-Adb shell pm list packages $Package
    return @($packages) -contains "package:$Package"
}

function Assert-DeviceConnected {
    $devices = & adb devices | Select-String -SimpleMatch $Device
    if (-not $devices) {
        throw "No veo la tele $Device. Corré primero: adb connect $Device"
    }
}
