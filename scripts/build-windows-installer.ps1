<#
.SYNOPSIS
    Compila MangaTL y prepara un paquete de prueba para Windows con jpackage.

.DESCRIPTION
    Genera primero el JAR sombreado con Maven y despues crea uno de estos
    artefactos en app/dist:
      - app-image: carpeta ejecutable portable (no requiere WiX).
      - exe o msi: instalador nativo (requiere WiX Toolset en el PATH).

    El paquete incluye el JAR de la aplicacion, los archivos Python de Flask
    (sin venv ni caches) y la documentacion de usuario. No incluye modelos de
    IA, Python ni dependencias opcionales de OCR/inpainting: el equipo destino
    debe configurar flask.python (o tener Python con Flask en el PATH).

.PARAMETER Type
    Tipo de artefacto jpackage: app-image, exe o msi.

.PARAMETER Maven
    Comando de Maven a usar. Por defecto "mvn" del PATH.

.PARAMETER Jpackage
    Ruta explicita a jpackage.exe. Si se omite se busca en JAVA_HOME y el PATH.

.PARAMETER SkipTests
    Omite las pruebas durante el empaquetado (solo para pruebas rapidas locales).

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts\build-windows-installer.ps1
#>
param(
    [ValidateSet('app-image', 'exe', 'msi')]
    [string]$Type = 'app-image',
    [string]$Maven = 'mvn',
    [string]$Jpackage = '',
    [switch]$SkipTests
)

$ErrorActionPreference = 'Stop'

# Resolvemos rutas relativas a la raiz del repositorio
$root = Split-Path -Parent $PSScriptRoot
$appDir = Join-Path $root 'app'
$pom = Join-Path $appDir 'pom.xml'

# Localizamos jpackage: parametro explicito, JAVA_HOME o PATH
if (-not $Jpackage) {
    if ($env:JAVA_HOME) {
        $candidate = Join-Path $env:JAVA_HOME 'bin\jpackage.exe'
        if (Test-Path $candidate) {
            $Jpackage = $candidate
        }
    }
}
if (-not $Jpackage) {
    $found = Get-Command jpackage -ErrorAction SilentlyContinue
    if ($found) {
        $Jpackage = $found.Source
    }
}
if (-not $Jpackage -or -not (Test-Path $Jpackage)) {
    throw 'No se encontro jpackage.exe. Instala un JDK 21 con jpackage o pasa -Jpackage <ruta>.'
}

# Compilamos y ejecutamos las pruebas (salvo que se pida omitirlas)
$mavenArgs = @('-f', $pom, 'clean', 'package')
if ($SkipTests) {
    $mavenArgs += '-DskipTests'
}
& $Maven @mavenArgs
if ($LASTEXITCODE -ne 0) {
    throw "Maven fallo con codigo $LASTEXITCODE."
}

$jar = Get-ChildItem (Join-Path $appDir 'target') -Filter 'mangatl-*.jar' |
    Where-Object { $_.Name -notmatch 'original' } |
    Select-Object -First 1
if (-not $jar) {
    throw 'No se encontro el JAR sombreado de MangaTL en app\target.'
}

# Preparamos la entrada de jpackage: JAR, Flask y documentacion
$inputDir = Join-Path $appDir 'target\jpackage-input'
if (Test-Path $inputDir) {
    Remove-Item -Recurse -Force $inputDir
}
New-Item -ItemType Directory -Path $inputDir | Out-Null
Copy-Item $jar.FullName (Join-Path $inputDir $jar.Name)

$flaskDest = Join-Path $inputDir 'flask'
New-Item -ItemType Directory -Path $flaskDest | Out-Null
$flaskFiles = @('app.py', 'ocr_engine.py', 'inpainting.py', '_png.py',
    'requirements.txt', 'requirements-ocr.txt', 'AGENTS.md')
foreach ($file in $flaskFiles) {
    $source = Join-Path $root "flask\$file"
    if (Test-Path $source) {
        Copy-Item $source (Join-Path $flaskDest $file)
    }
}

$docsDest = Join-Path $inputDir 'docs'
$docSources = @(
    @{ Source = Join-Path $root 'README.md'; Target = 'README.md' },
    @{ Source = Join-Path $root 'docs\user-guide.md'; Target = 'user-guide.md' },
    @{ Source = Join-Path $root 'docs\installation.md'; Target = 'installation.md' },
    @{ Source = Join-Path $root 'docs\troubleshooting.md'; Target = 'troubleshooting.md' },
    @{ Source = Join-Path $root 'docs\model-requirements.md'; Target = 'model-requirements.md' }
)
$existingDocs = @($docSources | Where-Object { Test-Path $_.Source })
if ($existingDocs.Count -gt 0) {
    New-Item -ItemType Directory -Path $docsDest | Out-Null
    foreach ($doc in $existingDocs) {
        Copy-Item $doc.Source (Join-Path $docsDest $doc.Target)
    }
}

$destDir = Join-Path $appDir 'dist'
New-Item -ItemType Directory -Force -Path $destDir | Out-Null

$jpackageArgs = @(
    '--type', $Type,
    '--name', 'MangaTL',
    '--app-version', '1.0.0',
    '--input', $inputDir,
    '--main-jar', $jar.Name,
    '--main-class', 'com.mangatl.Main',
    '--dest', $destDir,
    '--java-options', '-Dfile.encoding=UTF-8'
)
if ($Type -ne 'app-image') {
    $jpackageArgs += @('--win-menu', '--win-shortcut', '--win-dir-chooser', '--win-per-user-install')
}

& $Jpackage @jpackageArgs
if ($LASTEXITCODE -ne 0) {
    if ($Type -ne 'app-image') {
        throw "jpackage fallo (codigo $LASTEXITCODE). Los tipos exe/msi requieren WiX Toolset 3.x en el PATH; usa -Type app-image como alternativa portable."
    }
    throw "jpackage fallo con codigo $LASTEXITCODE."
}

if ($Type -eq 'app-image') {
    Write-Host "Paquete portable creado en: $(Join-Path $destDir 'MangaTL')"
} else {
    Write-Host "Instalador creado en: $destDir"
}
