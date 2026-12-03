@echo off
setlocal DisableDelayedExpansion
set "EMBER_SETUP_FILE=%~f0"
powershell.exe -NoLogo -NoProfile -Command "$s=[IO.File]::ReadAllText($env:EMBER_SETUP_FILE); & ([ScriptBlock]::Create($s.Substring($s.LastIndexOf('# === PowerShell ===')+'# === PowerShell ==='.Length)))"
set "result=%errorlevel%"
if /i not "%~1"=="--no-pause" pause
exit /b %result%
# === PowerShell ===
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetDirectoryName($env:EMBER_SETUP_FILE)
$utf8 = New-Object Text.UTF8Encoding($false)

function Read-JsonFile($path) {
    if ([IO.File]::Exists($path)) {
        try { return ([IO.File]::ReadAllText($path) | ConvertFrom-Json) }
        catch { throw "无法读取 JSON 文件 $path。$($_.Exception.Message)" }
    }
}

function Set-Field($obj, $name, $value) {
    $obj | Add-Member -NotePropertyName $name -NotePropertyValue $value -Force
}

function Save-Settings($path, $obj, $previous) {
    $json = ConvertTo-Json $obj -Depth 100
    if ($json -ceq $previous) { return '已是最新' }
    $dir = [IO.Path]::GetDirectoryName($path)
    [void][IO.Directory]::CreateDirectory($dir)
    $tmp = Join-Path $dir ([IO.Path]::GetRandomFileName())
    try {
        [IO.File]::WriteAllText($tmp, $json + [Environment]::NewLine, $utf8)
        if ([IO.File]::Exists($path)) {
            $backup = "$path.emberbridge-$(Get-Date -Format 'yyyyMMdd-HHmmssfff').bak"
            [IO.File]::Replace($tmp, $path, $backup)
        } else {
            [IO.File]::Move($tmp, $path)
        }
    } finally { if ([IO.File]::Exists($tmp)) { [IO.File]::Delete($tmp) } }
    return '设置完成'
}

function Test-Forge1122($name, $versions) {
    $seen = @{}
    $minecraft = $null
    $forge = $false
    while ($name -and $versions.ContainsKey($name) -and !$seen.ContainsKey($name)) {
        $seen[$name] = $true
        $v = $versions[$name]
        foreach ($p in $v.patches) {
            if ($p.id -eq 'game' -and !$minecraft) { $minecraft = $p.version }
            if ($p.id -eq 'forge') { $forge = $true }
        }
        if (!$minecraft) { $minecraft = $v.clientVersion }
        foreach ($lib in $v.libraries) {
            if ($lib.name -match '^net\.minecraftforge:forge:(\d+\.\d+(?:\.\d+)?)-') {
                $forge = $true
                if (!$minecraft) { $minecraft = $Matches[1] }
                break
            }
        }
        if (!$minecraft -and $name -match '^\d+\.\d+(?:\.\d+)?$') { $minecraft = $name }
        $name = $v.inheritsFrom
        if (!$minecraft -and $name -eq '1.12.2') { $minecraft = $name }
    }
    return ($forge -and $minecraft -eq '1.12.2')
}

function Update-Agent([string]$options, $jar) {
    $agent = '"-javaagent:' + $jar.Replace('\','/') + '"'
    # Preserve quoted arguments and their internal whitespace.
    $pattern = '\s*(?:[^\s"'']+|"[^"]*"|''[^'']*'')+'
    $remaining = [regex]::Replace($options, $pattern, {
        param($m)
        $token = $m.Value.Trim().Replace('"','').Replace("'","") -replace '\p{Cf}', ''
        if ($token -match '^-javaagent:(?:.*[/\\])?emberbridge(?:-[^/\\=]*)?\.jar(?:=.*)?$') { return '' }
        return $m.Value
    }).Trim()
    if ($remaining) { return "$remaining $agent" }
    return $agent
}

function Test-Java25($jdk) {
    if (!$jdk -or ![IO.File]::Exists("$jdk\bin\javaw.exe") -or ![IO.File]::Exists("$jdk\release")) { return $false }
    $release = [IO.File]::ReadAllText("$jdk\release")
    return ($release -match '(?m)^JAVA_VERSION="25(?:[.+-]|")' -and $release -match '(?m)^OS_ARCH="(?:x86_64|amd64)"')
}

function Find-Java25 {
    $portable = Join-Path $env:LOCALAPPDATA 'Programs\OpenJDK\jdk-25.0.2'
    $candidates = @($portable, $env:JAVA_HOME)
    foreach ($cmd in @(Get-Command java.exe -All -ErrorAction SilentlyContinue)) {
        $candidates += [IO.Path]::GetDirectoryName([IO.Path]::GetDirectoryName($cmd.Source))
    }
    $dirs = @($root, "$env:ProgramFiles\Java", "$env:ProgramFiles\Eclipse Adoptium",
        "$env:LOCALAPPDATA\Programs\OpenJDK", "$env:USERPROFILE\.jdks",
        "$root\.hmcl\java\windows-x86_64", "$env:APPDATA\.hmcl\java\windows-x86_64")
    foreach ($dir in $dirs) {
        if ([IO.Directory]::Exists($dir)) {
            $candidates += [IO.Directory]::GetDirectories($dir)
        }
    }
    foreach ($candidate in $candidates) { if (Test-Java25 $candidate) { return $candidate } }
    if (![Environment]::Is64BitOperatingSystem) { throw '需要 64 位 Windows。' }

    Write-Host '正在下载 OpenJDK 25.0.2（Windows x64，约 211 MiB）...'
    $url = 'https://download.java.net/java/GA/jdk25.0.2/b1e0dfa218384cb9959bdcb897162d4e/10/GPL/openjdk-25.0.2_windows-x64_bin.zip'
    $hash = '74784a0c07258f32d36e9224dd79187c566d831c30d47dc06888d4212087331d'
    $parent = [IO.Path]::GetDirectoryName($portable)
    $work = Join-Path $parent ([Guid]::NewGuid().ToString('N'))
    [void][IO.Directory]::CreateDirectory($work)
    try {
        $zip = Join-Path $work 'jdk.zip'
        [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
        $client = New-Object Net.WebClient
        try { $client.DownloadFile($url, $zip) } finally { $client.Dispose() }
        $sha = [Security.Cryptography.SHA256]::Create()
        $stream = [IO.File]::OpenRead($zip)
        try { $actual = [BitConverter]::ToString($sha.ComputeHash($stream)).Replace('-', '') }
        finally { $stream.Dispose(); $sha.Dispose() }
        if ($actual -ne $hash) { throw 'JDK 下载校验失败，请重试。' }
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        [IO.Compression.ZipFile]::ExtractToDirectory($zip, $work)
        if (!(Test-Java25 "$work\jdk-25.0.2")) { throw 'JDK 解压校验失败。' }
        if (!(Test-Java25 $portable)) { [IO.Directory]::Move("$work\jdk-25.0.2", $portable) }
    } finally {
        if ([IO.Path]::GetDirectoryName([IO.Path]::GetFullPath($work)) -eq [IO.Path]::GetFullPath($parent)) {
            [IO.Directory]::Delete($work, $true)
        }
    }
    return $portable
}

try {
    $jars = @(Get-ChildItem -LiteralPath $root -File | Where-Object { $_.Name -match '^emberbridge(?:-\d[\w.-]*)?\.jar$' })
    if ($jars.Count -ne 1) { throw '请将一个 EmberBridge 发布版 JAR 和本脚本放到 HMCL 启动器旁，再运行。' }
    $jar = $jars[0].FullName
    $local = Join-Path $root '.hmcl'
    $legacy = Read-JsonFile "$local\hmcl.json"
    if (!$legacy) { $legacy = Read-JsonFile "$root\hmcl.json" }
    $launcher = Read-JsonFile "$local\config\launcher-settings.json"
    $directories = (Read-JsonFile "$local\config\game-directories.json").directories
    if ($launcher.selectedGameDirectory) {
        $userDirs = (Read-JsonFile "$env:APPDATA\.hmcl\config\user-game-directories.json").directories
    }
    $profiles = @($legacy.configurations.psobject.Properties | Where-Object { $_.Name } | ForEach-Object { $_.Value })
    $selected = @($directories) + @($userDirs) | Where-Object { $_.id -eq $launcher.selectedGameDirectory } | Select-Object -First 1
    $legacyActive = if ($legacy.last) { $legacy.configurations.($legacy.last) }

    # Use the launcher's selected game directory, then its adjacent portable installation.
    $roots = @($selected.path, $legacyActive.gameDir, '.minecraft')
    if (!$selected -and !$legacyActive) { $roots += "$env:APPDATA\.minecraft" }
    $game = $null
    foreach ($location in $roots) {
        if (!$location) { continue }
        $candidate = [IO.Path]::GetFullPath([IO.Path]::Combine($root, $location))
        if ([IO.Directory]::Exists("$candidate\versions")) { $game = $candidate; break }
    }
    if (!$game) { throw '未找到 HMCL 游戏目录。请先用该启动器安装或导入 Forge 1.12.2 整合包。' }
    $profile = $profiles | Where-Object {
        $_.gameDir -and [IO.Path]::GetFullPath([IO.Path]::Combine($root, $_.gameDir)).TrimEnd('\') -eq $game.TrimEnd('\')
    } | Select-Object -First 1
    $presetStore = Read-JsonFile "$local\config\game-settings.json"
    $modern = $null -ne $launcher -or $null -ne $directories -or $null -ne $presetStore
    $versions = @{}
    foreach ($dir in Get-ChildItem -LiteralPath "$game\versions" -Directory) {
        $manifest = Read-JsonFile (Join-Path $dir.FullName ($dir.Name + '.json'))
        if ($manifest) { $versions[$dir.Name] = $manifest }
    }
    $targets = @($versions.Keys | Where-Object { Test-Forge1122 $_ $versions } | Sort-Object)
    if (!$targets.Count) { throw "在 $game 中没有找到 Forge 1.12.2 实例。" }
    Write-Host "游戏目录  $game"
    $jdk = Find-Java25
    $java = Join-Path $jdk 'bin\javaw.exe'
    Write-Host "Java  $java"
    # Verify Windows can open this exact agent path before writing any launcher settings.
    $probe = Start-Process -FilePath "$jdk\bin\java.exe" -ArgumentList ('"-javaagent:' + $jar + '" -version') -WindowStyle Hidden -PassThru -Wait
    if ($probe.ExitCode -ne 0) { throw "Java 加载薪桥失败，请检查 JAR 文件和路径：$jar" }

    foreach ($id in $targets) {
        $dir = Join-Path "$game\versions" $id
        $oldFile = Join-Path $dir 'hmclversion.cfg'
        $newFile = Join-Path $dir '.hmcl\config\instance-game-settings.json'
        if ([IO.File]::Exists($newFile) -or ($modern -and ![IO.File]::Exists($oldFile))) {
            $path = $newFile
            $cfg = Read-JsonFile $path
            $previous = ConvertTo-Json $cfg -Depth 100
            if (!$cfg) { $cfg = [pscustomobject]@{'$schema'='https://schemas.glavo.site/hmcl/instance-game-settings/1.0.1'} }
            $overrides = @($cfg.overrideProperties | Where-Object { $_ })
            $options = $cfg.jvmOptions
            if ('jvmOptions' -notin $overrides) {
                $parentId = $cfg.parent
                if (!$parentId) { $parentId = $launcher.defaultGameSettingsPreset }
                $preset = $presetStore.presets | Where-Object { $_.id -eq $parentId } | Select-Object -First 1
                if (!$preset) { $preset = $presetStore.presets | Select-Object -First 1 }
                $options = $preset.jvmOptions
            }
            foreach ($name in 'jvmOptions','javaType','customJavaPath','notCheckJVM') {
                if ($name -notin $overrides) { $overrides += $name }
            }
            Set-Field $cfg 'overrideProperties' $overrides
            Set-Field $cfg 'javaType' 'CUSTOM'
            Set-Field $cfg 'customJavaPath' $java
            Set-Field $cfg 'notCheckJVM' $true
            Set-Field $cfg 'jvmOptions' (Update-Agent $options $jar)
        } else {
            $path = $oldFile
            $cfg = Read-JsonFile $path
            $previous = ConvertTo-Json $cfg -Depth 100
            if (!$cfg -or $cfg.usesGlobal -ne $false) {
                if ($profile.global) { $cfg = ($profile.global | ConvertTo-Json -Depth 100 | ConvertFrom-Json) }
                elseif (!$cfg) { $cfg = [pscustomobject]@{} }
            }
            Set-Field $cfg 'usesGlobal' $false
            Set-Field $cfg 'javaVersionType' 'CUSTOM'
            Set-Field $cfg 'java' 'Custom'
            Set-Field $cfg 'javaDir' $java
            Set-Field $cfg 'defaultJavaPath' ''
            Set-Field $cfg 'notCheckJVM' $true
            Set-Field $cfg 'javaArgs' (Update-Agent $cfg.javaArgs $jar)
        }
        $status = Save-Settings $path $cfg $previous
        Write-Host "[$status] $id"
    }
    Write-Host '完成。打开 HMCL 即可启动上面列出的实例。'
    exit 0
} catch {
    Write-Host ("设置失败：" + $_.Exception.Message) -ForegroundColor Red
    exit 1
}
