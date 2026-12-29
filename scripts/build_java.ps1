<#
.SYNOPSIS
    Deterministic KnoxQuest Phase 1 build, pure-Java unit tests, and offline ZombieBuddy 2.3.4 weave check.
.DESCRIPTION
    Resolves PZ_INSTALL_DIR and ZOMBIEBUDDY_JAR from parameters, environment variables, or gitignored
    gradle.properties (never hardcodes personal paths). Compiles with --release 21, packages a
    deterministic JAR (zero quest JSON inside), runs pure-Java CoreUnitTests, runs real offline
    PatchEngine.applyPatches weaving against local projectzomboid.jar + ZombieBuddy.jar, and prints SHA-256.
#>
[CmdletBinding()]
param(
    [string]$PzInstallDir = '',
    [string]$ZombieBuddyJar = '',
    [switch]$SkipWeaveTest,
    [switch]$TestImGuiIsolation
)

$ErrorActionPreference = 'Stop'
$RepoRoot = Split-Path -Parent $PSScriptRoot
$JavaRoot = Join-Path $RepoRoot 'java'
$BuildDir = Join-Path $JavaRoot 'build'
$MainClasses = Join-Path $BuildDir 'classes\main'
$CoreClasses = Join-Path $BuildDir 'classes\core'
$TestClasses = Join-Path $BuildDir 'classes\test'
$AgentDir = Join-Path $BuildDir 'agent'
$AgentJar = Join-Path $BuildDir 'test-agent.jar'
$OutJarDir = Join-Path $RepoRoot 'mod\42\media\java\client'
$OutJar = Join-Path $OutJarDir 'KnoxQuest_Client.jar'

function Read-GradleProps([string]$PropsPath) {
    $map = @{}
    if (Test-Path $PropsPath) {
        foreach ($line in Get-Content -Path $PropsPath -Encoding UTF8) {
            $trim = $line.Trim()
            if (-not $trim -or $trim.StartsWith('#') -or -not $trim.Contains('=')) { continue }
            $parts = $trim.Split('=', 2)
            $map[$parts[0].Trim()] = $parts[1].Trim()
        }
    }
    return $map
}

$props = Read-GradleProps (Join-Path $RepoRoot 'gradle.properties')
if (-not $PzInstallDir) {
    if ($env:PZ_INSTALL_DIR) { $PzInstallDir = $env:PZ_INSTALL_DIR }
    elseif ($props.ContainsKey('pzInstallDir')) { $PzInstallDir = $props['pzInstallDir'] }
}
if (-not $ZombieBuddyJar) {
    if ($env:ZOMBIEBUDDY_JAR) { $ZombieBuddyJar = $env:ZOMBIEBUDDY_JAR }
    elseif ($props.ContainsKey('zombieBuddyJar')) { $ZombieBuddyJar = $props['zombieBuddyJar'] }
    elseif ($PzInstallDir) { $ZombieBuddyJar = Join-Path $PzInstallDir 'ZombieBuddy.jar' }
}

$PzJar = if ($PzInstallDir) { Join-Path $PzInstallDir 'projectzomboid.jar' } else { '' }

foreach ($d in @($MainClasses, $CoreClasses, $TestClasses, $AgentDir, $OutJarDir)) {
    if (Test-Path $d) {
        if ($d -ne $OutJarDir) { Remove-Item -Path $d -Recurse -Force }
    }
    New-Item -ItemType Directory -Path $d -Force | Out-Null
}

# 1. Compile & run pure-Java CoreUnitTests (requires ZERO PZ/ZB JARs)
Write-Host "=== [1/4] Pure Java CoreUnitTests (no PZ JARs) ==="
$coreSrc = Get-ChildItem -Path (Join-Path $JavaRoot 'src\main\java\io\github\xhthc\knoxquest\core') -Filter '*.java' | Select-Object -ExpandProperty FullName
$coreSrc += Get-ChildItem -Path (Join-Path $JavaRoot 'src\main\java\io\github\xhthc\knoxquest\editor') -Filter '*.java' | Select-Object -ExpandProperty FullName
$coreSrc += Join-Path $JavaRoot 'src\main\java\io\github\xhthc\knoxquest\runtime\RecipeIndex.java'
$coreSrc += Get-ChildItem (Join-Path $JavaRoot 'src\main\java\io\github\xhthc\knoxquest\ui\fx') -Filter '*.java' | Where-Object Name -ne 'ImGuiFx.java' | Select-Object -ExpandProperty FullName
$coreSrc += Join-Path $JavaRoot 'src\test\java\io\github\xhthc\knoxquest\MotionFxTests.java'
$coreSrc += Join-Path $JavaRoot 'src\test\java\io\github\xhthc\knoxquest\EditorBacklogTests.java'
$coreTestSrc = Join-Path $JavaRoot 'src\test\java\io\github\xhthc\knoxquest\CoreUnitTests.java'
& javac --release 21 -encoding UTF-8 -d $CoreClasses @coreSrc $coreTestSrc
if ($LASTEXITCODE -ne 0) { throw "CoreUnitTests compilation failed (exit $LASTEXITCODE)" }
& java "-Djava.io.tmpdir=$BuildDir" "-Dknoxquest.mod.dir=$(Join-Path $RepoRoot 'mod\42')" "-Dknoxquest.tests=$(Join-Path $RepoRoot 'tests')" -cp $CoreClasses io.github.xhthc.knoxquest.CoreUnitTests
if ($LASTEXITCODE -ne 0) { throw "CoreUnitTests failed (exit $LASTEXITCODE)" }
& java "-Djava.io.tmpdir=$BuildDir" "-Dknoxquest.mod.dir=$(Join-Path $RepoRoot 'mod\42')" "-Dknoxquest.tests=$(Join-Path $RepoRoot 'tests')" -cp $CoreClasses io.github.xhthc.knoxquest.EditorBacklogTests
if ($LASTEXITCODE -ne 0) { throw 'EditorBacklogTests failed' }
& java -cp $CoreClasses io.github.xhthc.knoxquest.MotionFxTests
if ($LASTEXITCODE -ne 0) { throw 'MotionFxTests failed' }

if (-not $PzJar -or -not (Test-Path $PzJar)) {
    throw "Missing projectzomboid.jar. Set -PzInstallDir, PZ_INSTALL_DIR env var, or gitignored gradle.properties."
}
if (-not $ZombieBuddyJar -or -not (Test-Path $ZombieBuddyJar)) {
    throw "Missing ZombieBuddy.jar. Set -ZombieBuddyJar, ZOMBIEBUDDY_JAR env var, or gitignored gradle.properties."
}

Push-Location $RepoRoot
try {
    & java "-Djava.io.tmpdir=$BuildDir" "-Duser.home=$BuildDir" -cp $PzJar scripts/ServerLuaTests.java $PzInstallDir
    if ($LASTEXITCODE -ne 0) { throw 'Kahlua server tests failed' }
} finally { Pop-Location }

# 2. Compile full client module with --release 21
Write-Host "=== [2/4] Compile KnoxQuest Client (--release 21) ==="
$mainSrc = Get-ChildItem -Path (Join-Path $JavaRoot 'src\main\java') -Recurse -Filter '*.java' | Sort-Object FullName | Select-Object -ExpandProperty FullName
$compileCp = "$PzJar;$ZombieBuddyJar"
& javac --release 21 -encoding UTF-8 -Xlint:unchecked -cp $compileCp -d $MainClasses @mainSrc
if ($LASTEXITCODE -ne 0) { throw "Client compilation failed (exit $LASTEXITCODE)" }

# 3. Create deterministic JAR (strictly .class files only, zero JSON data inside JAR)
Write-Host "=== [3/4] Package Deterministic KnoxQuest_Client.jar ==="
if (Test-Path $OutJar) { Remove-Item -Path $OutJar -Force }
& jar --create --date=2026-01-01T00:00:00Z --file $OutJar -C $MainClasses .
if ($LASTEXITCODE -ne 0) { throw "JAR packaging failed (exit $LASTEXITCODE)" }

$jarEntries = & jar tf $OutJar
$jsonInside = $jarEntries | Where-Object { $_ -like '*.json' }
if ($jsonInside) {
    throw "INVARIANT VIOLATION: JSON files packed inside KnoxQuest_Client.jar: $($jsonInside -join ', ')"
}

$jarInfo = Get-Item -Path $OutJar
$sha256 = (Get-FileHash -Path $OutJar -Algorithm SHA256).Hash.ToLowerInvariant()
Write-Host "Built JAR: $($jarInfo.FullName)"
Write-Host "Size: $($jarInfo.Length) bytes"
Write-Host "SHA-256: $sha256"

# 4. Full-classpath hardening and real offline ZombieBuddy 2.3.4 weaving tests
$testSrc = Get-ChildItem -Path (Join-Path $JavaRoot 'src\test\java') -Recurse -Filter '*.java' | Sort-Object FullName | Select-Object -ExpandProperty FullName
& javac --release 21 -encoding UTF-8 -cp "$OutJar;$compileCp" -d $TestClasses @testSrc
if ($LASTEXITCODE -ne 0) { throw "Test compilation failed (exit $LASTEXITCODE)" }
& java "-Djava.io.tmpdir=$BuildDir" "-Duser.home=$BuildDir" "-Dknoxquest.mod.dir=$(Join-Path $RepoRoot 'mod\42')" -cp "$TestClasses;$OutJar;$compileCp" io.github.xhthc.knoxquest.HardeningTests
if ($LASTEXITCODE -ne 0) { throw 'HardeningTests failed' }
if (-not $SkipWeaveTest -or $TestImGuiIsolation) {
    & java "-Djava.io.tmpdir=$BuildDir" "-Duser.home=$BuildDir" -cp "$TestClasses;$OutJar;$compileCp" io.github.xhthc.knoxquest.RecipeRegressionTests
    if ($LASTEXITCODE -ne 0) { throw 'RecipeRegressionTests failed' }
}
if (-not $SkipWeaveTest) {
    Write-Host "=== [4/4] Offline ZombieBuddy 2.3.4 Weaving Verification ==="

    $manifestPath = Join-Path $AgentDir 'MANIFEST.MF'
    @(
        'Manifest-Version: 1.0'
        'Premain-Class: io.github.xhthc.knoxquest.TestAgent'
        'Can-Redefine-Classes: true'
        'Can-Retransform-Classes: true'
        ''
    ) | Set-Content -Path $manifestPath -Encoding ASCII

    if (Test-Path $AgentJar) { Remove-Item -Path $AgentJar -Force }
    & jar --create --date=2026-01-01T00:00:00Z --manifest $manifestPath --file $AgentJar -C $TestClasses io/github/xhthc/knoxquest/TestAgent.class
    if ($LASTEXITCODE -ne 0) { throw "Test agent JAR creation failed (exit $LASTEXITCODE)" }

    & java `
        "-javaagent:$AgentJar" `
        "-Djava.io.tmpdir=$BuildDir" "-Duser.home=$BuildDir" `
        --add-opens=java.base/java.lang=ALL-UNNAMED `
        -cp "$TestClasses;$OutJar;$compileCp" `
        io.github.xhthc.knoxquest.OfflineWeaveSmokeTest
    if ($LASTEXITCODE -ne 0) { throw "Offline ZombieBuddy weaving smoke test FAILED (exit $LASTEXITCODE)" }
}

if ($TestImGuiIsolation) {
    Write-Host '=== Native ImGui isolation (hidden GLFW window) ==='
    foreach ($order in @('knox-first', 'viewpoint-first')) {
        & java --enable-native-access=ALL-UNNAMED "-Djava.io.tmpdir=$BuildDir" "-Duser.home=$BuildDir" "-XX:ErrorFile=$BuildDir/hs_err_pid%p.log" `
            "-Djava.library.path=$PzInstallDir" "-Dimgui.library.path=$PzInstallDir" -cp "$TestClasses;$OutJar;$compileCp" `
            io.github.xhthc.knoxquest.ImGuiIsolationTest (Join-Path $RepoRoot 'mod\42') $order
        if ($LASTEXITCODE -ne 0) { throw "Native ImGui isolation failed ($order, exit $LASTEXITCODE)" }
    }
}

Write-Host "=== BUILD & VERIFICATION PASSED ==="
