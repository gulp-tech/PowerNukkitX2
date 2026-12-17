$ErrorActionPreference = 'Stop'
$Root = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..')).Path
$Rg = Join-Path $Root 'region-guard'
$Java = Join-Path $env:JAVA_HOME 'bin\java.exe'
$JarTool = Join-Path $env:JAVA_HOME 'bin\jar.exe'
$Ecj = Join-Path $Root 'tools\ecj\ecj.jar'
$Fast = Join-Path $Root 'experimental-jars\FastEdit-1.3.2-protected-experimental.jar'
$Pnx = Join-Path $Rg 'powernukkitx.jar'
$Diag = Join-Path $Root 'test-result.txt'
if ($env:PNX_JAR) { $Pnx = $env:PNX_JAR }
foreach ($file in @($Java,$JarTool,$Ecj,$Fast,$Pnx)) {
    if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw "Missing file: $file" }
}
$answer = Read-Host 'This creates a NEW isolated server and accepts the Minecraft EULA for it. Type YES to continue'
if ($answer -cne 'YES') { throw 'Test cancelled; EULA was not accepted.' }
$RunName = 'ClaimTest-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [guid]::NewGuid().ToString('N').Substring(0,6)
$Work = Join-Path $Root $RunName
New-Item -ItemType Directory -Path $Work | Out-Null
$Classes = Join-Path $Work 'rg-classes'
$TestClasses = Join-Path $Work 'test-classes'
New-Item -ItemType Directory -Path $Classes,$TestClasses | Out-Null
Set-Location -LiteralPath $Rg
try {
    $SourceDir = (Resolve-Path 'src\main\java').Path
    $Files = @(Get-ChildItem -LiteralPath $SourceDir -Filter '*.java' -File -Recurse)
    if ($Files.Count -eq 0) { throw 'No plugin sources found' }
    $SourceLines = foreach ($f in $Files) { '"' + $f.FullName.Substring($Rg.Length + 1).Replace('\','/') + '"' }
    $SourceFile = Join-Path $Work 'sources.txt'
    # These source paths are ASCII and relative, so a Cyrillic parent path is safe.
    [IO.File]::WriteAllLines($SourceFile,$SourceLines,[Text.Encoding]::ASCII)
    & $Java -jar $Ecj -21 -encoding UTF-8 -cp "$Pnx;$Fast" -d $Classes "@$SourceFile"
    if ($LASTEXITCODE -ne 0) { throw "RegionGuard compile failed: $LASTEXITCODE" }
    foreach ($f in $Files) {
        $relative = $f.FullName.Substring($SourceDir.Length + 1) -replace '\.java$', '.class'
        if (!(Test-Path -LiteralPath (Join-Path $Classes $relative))) { throw "Compiler omitted: $relative" }
    }
    Copy-Item -Path 'src\main\resources\*' -Destination $Classes -Recurse -Force
    $RgJar=Join-Path $Work 'RegionGuard.jar'
    & $JarTool --create --file $RgJar -C $Classes .
    if ($LASTEXITCODE -ne 0) { throw 'Could not package RegionGuard' }
    $TestSource='tests/windows-local/src/dev/kubix/claimtest/ClaimLocalTest.java'
    & $Java -jar $Ecj -21 -encoding UTF-8 -cp "$Pnx;$RgJar;$Fast" -d $TestClasses $TestSource
    if ($LASTEXITCODE -ne 0 -or !(Test-Path -LiteralPath (Join-Path $TestClasses 'dev\kubix\claimtest\ClaimLocalTest.class'))) { throw 'Could not compile test plugin' }
    Copy-Item 'tests\windows-local\plugin.yml' $TestClasses
    $TestJar=Join-Path $Work 'ClaimLocalTest.jar'
    & $JarTool --create --file $TestJar -C $TestClasses .
    if ($LASTEXITCODE -ne 0) { throw 'Could not package test plugin' }
    $Plugins=Join-Path $Work 'plugins'
    New-Item -ItemType Directory -Path $Plugins | Out-Null
    Copy-Item -LiteralPath $Pnx -Destination (Join-Path $Work 'server.jar')
    Copy-Item -LiteralPath $Fast -Destination (Join-Path $Plugins 'FastEdit.jar')
    Copy-Item -LiteralPath $RgJar -Destination (Join-Path $Plugins 'RegionGuard.jar')
    Copy-Item -LiteralPath $TestJar -Destination (Join-Path $Plugins 'ClaimLocalTest.jar')
    [IO.File]::WriteAllText((Join-Path $Work 'eula.txt'), "eula=true`n", [Text.Encoding]::ASCII)
    $port=Get-Random -Minimum 30000 -Maximum 60000
    [IO.File]::WriteAllText((Join-Path $Work 'server.properties'), "server-ip=127.0.0.1`nserver-port=$port`nlevel-name=world`nlevel-type=FLAT`nmax-players=4`nenable-query=false`nenable-rcon=false`n", [Text.Encoding]::ASCII)
    $Out=Join-Path $Work 'server-output.log'; $Err=Join-Path $Work 'server-error.log'
    Write-Host 'Starting isolated server. Please wait up to 3 minutes...'
    $proc=Start-Process -FilePath $Java -ArgumentList @('-Xmx1G','-Dstdout.encoding=UTF-8','-jar','server.jar') -WorkingDirectory $Work -RedirectStandardOutput $Out -RedirectStandardError $Err -PassThru
    if (!$proc.WaitForExit(180000)) {
        Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue
        Write-Host 'The server timed out and was stopped.'
    }
    $stdout=if (Test-Path $Out) { Get-Content -LiteralPath $Out -Raw -ErrorAction SilentlyContinue } else { '' }
    $stderr=if (Test-Path $Err) { Get-Content -LiteralPath $Err -Raw -ErrorAction SilentlyContinue } else { '' }
    [IO.File]::WriteAllText($Diag, "=== STDOUT ===`r`n$stdout`r`n=== STDERR ===`r`n$stderr", [Text.Encoding]::UTF8)
    if ($stdout -match 'CLAIM_TEST_PASSED') { Write-Host 'CLAIM_TEST_PASSED: simulated event checks passed.' }
    elseif ($stdout -match 'CLAIM_TEST_FAILED') { Write-Host 'CLAIM_TEST_FAILED: see test-result.txt.' }
    else { Write-Host 'No test result marker: see test-result.txt.' }
    Write-Host "Share this file: $Diag"
    Write-Host 'The temporary server is separate and has not touched your existing server.'
} finally { Set-Location -LiteralPath $Root }
