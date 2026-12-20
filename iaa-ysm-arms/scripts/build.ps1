param(
    [string]$MinecraftHome = $env:MINECRAFT_HOME,
    [string]$PackRoot = $env:PACK_ROOT,
    [string]$JavaHome = $env:JAVA_HOME
)

$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($MinecraftHome)) { throw 'Missing -MinecraftHome (or MINECRAFT_HOME).' }
if ([string]::IsNullOrWhiteSpace($PackRoot)) { throw 'Missing -PackRoot (or PACK_ROOT).' }
if ([string]::IsNullOrWhiteSpace($JavaHome)) { throw 'Missing -JavaHome (or JAVA_HOME).' }

$project = Split-Path -Parent $PSScriptRoot
$javac = Join-Path $JavaHome 'bin\javac.exe'
$jarTool = Join-Path $JavaHome 'bin\jar.exe'
$build = Join-Path $project 'build'
$classes = Join-Path $build 'classes'
$dist = Join-Path $project 'dist'
$jarPath = Join-Path $dist 'iaa_ysm_arms-1.0.0.jar'

$mods = Join-Path $PackRoot 'mods'
$libraries = Join-Path $MinecraftHome 'libraries'
$neoforgeClient = Join-Path $libraries 'net\neoforged\neoforge\21.1.268\neoforge-21.1.268-client.jar'
$neoforgeUniversal = Join-Path $libraries 'net\neoforged\neoforge\21.1.268\neoforge-21.1.268-universal.jar'
$minecraftClient = Join-Path $libraries 'net\minecraft\client\1.21.1-20240808.144430\client-1.21.1-20240808.144430-srg.jar'
$loader = Join-Path $libraries 'net\neoforged\fancymodloader\loader\4.0.45\loader-4.0.45.jar'
$bus = Join-Path $libraries 'net\neoforged\bus\8.0.5\bus-8.0.5.jar'
$gson = Join-Path $libraries 'com\google\code\gson\gson\2.10.1\gson-2.10.1.jar'
$joml = Join-Path $libraries 'org\joml\joml\1.10.5\joml-1.10.5.jar'
$mergeTool = Join-Path $libraries 'net\neoforged\mergetool\2.0.0\mergetool-2.0.0-api.jar'
$mixin = Join-Path $libraries 'net\fabricmc\sponge-mixin\0.16.4+mixin.0.8.7\sponge-mixin-0.16.4+mixin.0.8.7.jar'
$asm = Join-Path $libraries 'org\ow2\asm\asm\9.7.1\asm-9.7.1.jar'
$asmTree = Join-Path $libraries 'org\ow2\asm\asm-tree\9.7.1\asm-tree-9.7.1.jar'
$geckolib = Join-Path $mods 'geckolib-neoforge-1.21.1-4.9.6.jar'
$iaa = Join-Path $mods '[Iron的武备与巧械] irons_artifice-1.21.1-1.2.0.jar'

foreach ($required in @($javac, $jarTool, $neoforgeClient, $neoforgeUniversal, $minecraftClient, $loader, $bus, $gson, $joml, $mergeTool, $mixin, $asm, $asmTree, $geckolib, $iaa)) {
    if (-not (Test-Path -LiteralPath $required -PathType Leaf)) {
        throw "Missing build input: $required"
    }
}

$projectFull = [IO.Path]::GetFullPath($project)
foreach ($clean in @($build, $dist)) {
    $cleanFull = [IO.Path]::GetFullPath($clean)
    if (-not $cleanFull.StartsWith($projectFull + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
        throw "Refusing to clean outside the project: $cleanFull"
    }
    if (Test-Path -LiteralPath $cleanFull) {
        Remove-Item -LiteralPath $cleanFull -Recurse -Force
    }
}

New-Item -ItemType Directory -Force -Path $classes, $dist | Out-Null
$compileClasspath = @($neoforgeClient, $neoforgeUniversal, $minecraftClient, $loader, $bus, $gson, $joml, $mergeTool, $mixin, $asm, $asmTree, $geckolib, $iaa) -join ';'

$mainSources = @(Get-ChildItem -LiteralPath (Join-Path $project 'src\main\java') -Recurse -File -Filter '*.java' | Select-Object -ExpandProperty FullName)
if ($mainSources.Count -eq 0) {
    throw 'No main Java sources found.'
}
& $javac '-encoding' 'UTF-8' '--release' '21' '-proc:none' '-d' $classes '-cp' $compileClasspath @mainSources
if ($LASTEXITCODE -ne 0) {
    throw "Main compilation failed with exit code $LASTEXITCODE"
}

Copy-Item -Path (Join-Path $project 'src\main\resources\*') -Destination $classes -Recurse -Force

& $jarTool '--create' '--file' $jarPath '--date=2026-01-01T00:00:00Z' '-C' $classes '.'
if ($LASTEXITCODE -ne 0) {
    throw "JAR packaging failed with exit code $LASTEXITCODE"
}

Write-Output "Built: $jarPath"
Get-FileHash -LiteralPath $jarPath -Algorithm SHA256 | Select-Object Hash, Path
