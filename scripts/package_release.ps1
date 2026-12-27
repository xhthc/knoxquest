<#
.SYNOPSIS
Build the client and stage release archives. No installation or network access.
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$FontsDir,
    [string]$PzInstallDir = '',
    [string]$ZombieBuddyJar = ''
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
Add-Type -AssemblyName System.IO.Compression
$root = Split-Path -Parent $PSScriptRoot
$out = Join-Path $root 'build/release'
$mod = Join-Path $root 'mod/42'
$info = [IO.File]::ReadAllText((Join-Path $mod 'mod.info'))
if ($info -notmatch '(?m)^modversion=(\d+\.\d+\.\d+)\r?$') { throw 'Expected a release modversion' }
$version = $Matches[1]
$fonts = @{}
foreach ($line in Get-Content (Join-Path $PSScriptRoot 'fonts.sha256')) {
    if ($line -cnotmatch '^([a-f0-9]{64})  ([A-Za-z0-9_-]+\.(?:ttf|txt))$') { throw 'Invalid font manifest' }
    $name = $Matches[2]
    $path = Join-Path $FontsDir $name
    if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -ne $Matches[1]) { throw "Font or OFL mismatch: $name" }
    $fonts["media/fonts/$name"] = (Resolve-Path -LiteralPath $path).Path
}
if ($fonts.Count -ne 13) { throw 'Expected eight fonts and five licenses' }
& python (Join-Path $PSScriptRoot 'validate_all.py')
if ($LASTEXITCODE) { throw 'Repository validation failed' }
& (Join-Path $PSScriptRoot 'build_java.ps1') -PzInstallDir $PzInstallDir -ZombieBuddyJar $ZombieBuddyJar -TestImGuiIsolation
if ($LASTEXITCODE) { throw 'Client build failed' }
$shared = @{}
foreach ($file in (git -C $root ls-files -- mod/42/media)) {
    if ($file -cmatch '^mod/42/(media/(?:data/[^:]+\.json|lua/[^:]+\.(?:lua|json)|scripts/knoxquest_items\.txt))$') {
        $shared[$Matches[1]] = Join-Path $root $file
    }
}
if ($LASTEXITCODE -or !$shared.ContainsKey('media/data/packs/index.json') -or !$shared.ContainsKey('media/lua/shared/KnoxQuest_Data.lua')) {
    throw 'Missing tracked mod files'
}
$jar = 'media/java/client/KnoxQuest_Client.jar'
$fonts[$jar] = Join-Path $mod $jar
$shared['mod.info'] = Join-Path $mod 'mod.info'
$shared['LICENSE'] = Join-Path $root 'LICENSE'
$serverInfo = $info -replace '(?im)^(?:javaJarFile|javaPkgName|ZBVersionMin)=.*(?:\n|$)', ''
New-Item -ItemType Directory -Force -Path $out | Out-Null
$sums = foreach ($kind in 'client','server-lua-only') {
    $server = $kind -eq 'server-lua-only'
    $files = if ($server) { $shared } else { $shared + $fonts }
    $name = "KnoxQuest-$kind-v$version.zip"
    $dest = Join-Path $out $name
    $temp = Join-Path $out ([IO.Path]::GetRandomFileName())
    try {
        $archive = [IO.Compression.ZipFile]::Open($temp,'Create')
        try {
            foreach ($key in ($files.Keys | Sort-Object)) {
                $entry = $archive.CreateEntry("KnoxQuest/42/$key")
                $entry.LastWriteTime = [DateTimeOffset]::new(2026,1,1,0,0,0,[TimeSpan]::Zero)
                $stream = $entry.Open()
                try {
                    if ($server -and $key -eq 'mod.info') { $bytes = [Text.Encoding]::UTF8.GetBytes($serverInfo) }
                    else { $bytes = [IO.File]::ReadAllBytes($files[$key]) }
                    $stream.Write($bytes,0,$bytes.Length)
                } finally { $stream.Dispose() }
            }
        } finally { $archive.Dispose() }
        $archive = [IO.Compression.ZipFile]::OpenRead($temp)
        try {
            if ($archive.Entries.Count -ne $files.Count -or !$archive.GetEntry('KnoxQuest/42/LICENSE') -or
                    ($null -eq $archive.GetEntry("KnoxQuest/42/$jar")) -ne $server) { throw "Invalid archive: $name" }
            if ($server -and ($serverInfo -match '(?im)^(?:java|zbversion)' -or ($archive.Entries.FullName -match '/(fonts|java)/'))) { throw 'Unexpected server runtime' }
        } finally { $archive.Dispose() }
        Move-Item -LiteralPath $temp -Destination $dest -Force
        "$((Get-FileHash -LiteralPath $dest -Algorithm SHA256).Hash.ToLowerInvariant())  $name"
    } finally { if (Test-Path -LiteralPath $temp) { Remove-Item -LiteralPath $temp } }
}
[IO.File]::WriteAllText((Join-Path $out 'SHA256SUMS.txt'),($sums -join "`n")+"`n",[Text.Encoding]::ASCII)
$sums
