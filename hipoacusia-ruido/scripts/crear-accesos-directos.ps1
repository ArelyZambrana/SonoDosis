# Crea en el escritorio los accesos directos de SonoDosis para la exposición.
# Se puede volver a ejecutar: reemplaza los accesos que ya existan con el mismo nombre.
$scripts = Split-Path -Parent $MyInvocation.MyCommand.Path
$icono = Join-Path $scripts 'sonodosis.ico'
$escritorio = [Environment]::GetFolderPath('Desktop')
$shell = New-Object -ComObject WScript.Shell

function New-AccesoBat($nombre, $bat, $descripcion) {
    $lnk = $shell.CreateShortcut((Join-Path $escritorio "$nombre.lnk"))
    $lnk.TargetPath = Join-Path $scripts $bat
    $lnk.WorkingDirectory = $scripts
    $lnk.IconLocation = "$icono,0"
    $lnk.Description = $descripcion
    $lnk.Save()
}

function New-AccesoWeb($nombre, $url) {
    $texto = "[InternetShortcut]`r`nURL=$url`r`nIconFile=$icono`r`nIconIndex=0`r`n"
    [IO.File]::WriteAllText((Join-Path $escritorio "$nombre.url"), $texto)
}

New-AccesoBat 'Iniciar servidor' 'iniciar-servidor.bat' 'Enciende el servidor y el panel de SonoDosis (no borra datos)'
New-AccesoBat 'Restaurar datos de demostración' 'restaurar-demo.bat' 'Vuelve a dejar la organización de ejemplo, sin borrar las mediciones reales'
New-AccesoWeb 'Panel de organización' 'http://localhost:4200/login?correo=sindicato@demo.local'
New-AccesoWeb 'Panel de administración' 'http://localhost:4200/login?correo=admin@demo.local'
Write-Output "Accesos directos creados en: $escritorio"
