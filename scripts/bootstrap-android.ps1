$ErrorActionPreference = "Stop"

$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$toolingRoot = [IO.Path]::GetFullPath((Join-Path $repositoryRoot ".tooling"))
$downloadsRoot = Join-Path $toolingRoot "downloads"
$sdkRoot = Join-Path $toolingRoot "android-sdk"
$commandLineToolsRoot = Join-Path $sdkRoot "cmdline-tools"
$latestToolsRoot = Join-Path $commandLineToolsRoot "latest"
$gradleRoot = Join-Path $toolingRoot "gradle-9.5.0"

function Assert-ToolingPath {
    param([Parameter(Mandatory = $true)][string]$Path)

    $absolutePath = [IO.Path]::GetFullPath($Path)
    $toolingPrefix = $toolingRoot.TrimEnd([IO.Path]::DirectorySeparatorChar, [IO.Path]::AltDirectorySeparatorChar) + [IO.Path]::DirectorySeparatorChar
    if (-not $absolutePath.StartsWith($toolingPrefix, [StringComparison]::OrdinalIgnoreCase)) {
        throw "Refusing to replace a path outside repository-local .tooling: $absolutePath"
    }
    return $absolutePath
}

function Remove-ToolingPath {
    param([Parameter(Mandatory = $true)][string]$Path)

    $safePath = Assert-ToolingPath $Path
    if (Test-Path -LiteralPath $safePath) {
        Remove-Item -LiteralPath $safePath -Recurse -Force
    }
}

function Get-Jdk21Home {
    $candidates = [Collections.Generic.List[string]]::new()
    if ($env:JAVA_HOME) {
        $candidates.Add((Join-Path $env:JAVA_HOME "bin\javac.exe"))
    }
    Get-Command javac.exe -All -ErrorAction SilentlyContinue | ForEach-Object {
        $candidates.Add($_.Source)
    }
    foreach ($root in @(
        (Join-Path $env:LOCALAPPDATA "Programs\Eclipse Adoptium"),
        "C:\Program Files\Eclipse Adoptium"
    )) {
        if (Test-Path -LiteralPath $root) {
            Get-ChildItem -LiteralPath $root -Filter javac.exe -File -Recurse -ErrorAction SilentlyContinue | ForEach-Object {
                $candidates.Add($_.FullName)
            }
        }
    }

    foreach ($candidate in $candidates | Select-Object -Unique) {
        if (-not (Test-Path -LiteralPath $candidate)) { continue }
        $version = (& $candidate -version 2>&1 | Out-String).Trim()
        if ($version -match "javac 21(\.|$)") {
            return (Resolve-Path (Split-Path (Split-Path $candidate -Parent) -Parent)).Path
        }
    }
    throw "JDK 21 was not found from javac.exe. Install a JDK 21 distribution and run this script again."
}

function Download-File {
    param(
        [Parameter(Mandatory = $true)][string]$Uri,
        [Parameter(Mandatory = $true)][string]$Destination
    )

    $safeDestination = Assert-ToolingPath $Destination
    if ((Test-Path -LiteralPath $safeDestination) -and (Get-Item -LiteralPath $safeDestination).Length -gt 0) {
        return
    }
    if (Test-Path -LiteralPath $safeDestination) {
        Remove-Item -LiteralPath $safeDestination -Force
    }
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    Invoke-WebRequest -Uri $Uri -OutFile $safeDestination
    if ((Get-Item -LiteralPath $safeDestination).Length -eq 0) {
        throw "Download produced an empty file: $safeDestination"
    }
}

function Invoke-SdkManagerInstall {
    param([Parameter(Mandatory = $true)][string[]]$Packages)

    $process = Start-Process -FilePath $sdkManager -ArgumentList (@("--sdk_root=$sdkRoot") + $Packages) -PassThru -WindowStyle Hidden
    if (-not $process.WaitForExit(120000)) {
        Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue
        Write-Warning "sdkmanager timed out installing $($Packages -join ', ')."
        return $false
    }
    return $process.ExitCode -eq 0
}

function Install-BuildToolsFallback {
    $archive = Join-Path $downloadsRoot "build-tools_r36_windows.zip"
    $stagingRoot = Join-Path $toolingRoot "build-tools-36.0.0-staging"
    $target = Join-Path $sdkRoot "build-tools\36.0.0"

    Download-File "https://dl.google.com/android/repository/build-tools_r36_windows.zip" $archive
    $archiveItem = Get-Item -LiteralPath $archive
    if ($archiveItem.Length -ne 58699878) {
        throw "Build-tools fallback archive has size $($archiveItem.Length), expected 58699878."
    }
    $archiveHash = (Get-FileHash -LiteralPath $archive -Algorithm SHA1).Hash.ToLowerInvariant()
    if ($archiveHash -ne "f16ccffd34de8790dede813a6c7d8e2c11a27b50") {
        throw "Build-tools fallback archive SHA-1 does not match the official repository metadata."
    }

    Remove-ToolingPath $stagingRoot
    New-Item -ItemType Directory -Force -Path $stagingRoot | Out-Null
    Expand-Archive -LiteralPath $archive -DestinationPath $stagingRoot -Force
    $candidates = @(Get-ChildItem -LiteralPath $stagingRoot -Filter source.properties -File -Recurse | Where-Object {
        (Get-Content -LiteralPath $_.FullName -Raw) -match "Pkg.Revision=36.0.0"
    } | ForEach-Object { $_.Directory.FullName })
    if ($candidates.Count -ne 1) {
        throw "Expected exactly one build-tools 36.0.0 directory in the verified fallback archive."
    }
    $candidate = Assert-ToolingPath $candidates[0]
    if (-not (Test-Path -LiteralPath (Join-Path $candidate "aapt2.exe"))) {
        throw "Verified fallback archive does not contain aapt2.exe."
    }

    # Candidate and target are repository-local paths on the same volume; this is an atomic directory rename.
    Remove-ToolingPath $target
    Move-Item -LiteralPath $candidate -Destination (Assert-ToolingPath $target)
    Remove-ToolingPath $stagingRoot
}
function Install-Platform37Fallback {
    $archive = Join-Path $downloadsRoot "platform-37.0_r02.zip"
    $stagingRoot = Join-Path $toolingRoot "platform-37.0-staging"
    $target = Join-Path $sdkRoot "platforms\android-37.0"

    Download-File "https://dl.google.com/android/repository/platform-37.0_r02.zip" $archive
    $archiveItem = Get-Item -LiteralPath $archive
    if ($archiveItem.Length -ne 67281901) {
        throw "Platform fallback archive has size $($archiveItem.Length), expected 67281901."
    }
    $archiveHash = (Get-FileHash -LiteralPath $archive -Algorithm SHA1).Hash.ToLowerInvariant()
    if ($archiveHash -ne "ed8ebf7f8822a4de5686d427f237d2fa30ff7410") {
        throw "Platform fallback archive SHA-1 does not match the official repository metadata."
    }

    Remove-ToolingPath $stagingRoot
    New-Item -ItemType Directory -Force -Path $stagingRoot | Out-Null
    Expand-Archive -LiteralPath $archive -DestinationPath $stagingRoot -Force
    $candidates = @(Get-ChildItem -LiteralPath $stagingRoot -Filter source.properties -File -Recurse | Where-Object {
        (Get-Content -LiteralPath $_.FullName -Raw) -match "AndroidVersion.ApiLevel=37"
    } | ForEach-Object { $_.Directory.FullName })
    if ($candidates.Count -ne 1) {
        throw "Expected exactly one Android SDK Platform 37.0 directory in the verified fallback archive."
    }
    $candidate = Assert-ToolingPath $candidates[0]
    if (-not (Test-Path -LiteralPath (Join-Path $candidate "android.jar"))) {
        throw "Verified platform fallback archive does not contain android.jar."
    }
    $packageXml = @"
<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<ns2:repository xmlns:ns2="http://schemas.android.com/repository/android/generic/02" xmlns:ns3="http://schemas.android.com/sdk/android/repo/repository2/03" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
  <localPackage path="platforms;android-37.0">
    <type-details xsi:type="ns3:platformDetailsType">
      <api-level>37</api-level>
      <layoutlib api="15"/>
    </type-details>
    <revision><major>2</major></revision>
    <display-name>Android SDK Platform 37.0</display-name>
  </localPackage>
</ns2:repository>
"@
    [IO.File]::WriteAllText((Join-Path $candidate "package.xml"), $packageXml, [Text.UTF8Encoding]::new($false))

    # Candidate and target are repository-local paths on the same volume; this is an atomic directory rename.
    Remove-ToolingPath $target
    Move-Item -LiteralPath $candidate -Destination (Assert-ToolingPath $target)
    Remove-ToolingPath $stagingRoot
}
New-Item -ItemType Directory -Force -Path $downloadsRoot, $commandLineToolsRoot | Out-Null
$jdkHome = Get-Jdk21Home
$env:JAVA_HOME = $jdkHome
$env:PATH = (Join-Path $jdkHome "bin") + [IO.Path]::PathSeparator + $env:PATH

$commandLineToolsZip = Join-Path $downloadsRoot "commandlinetools-win-14742923_latest.zip"
Download-File "https://dl.google.com/android/repository/commandlinetools-win-14742923_latest.zip" $commandLineToolsZip
if (-not (Test-Path -LiteralPath (Join-Path $latestToolsRoot "bin\sdkmanager.bat"))) {
    $toolsStaging = Join-Path $toolingRoot "command-line-tools-staging"
    Remove-ToolingPath $toolsStaging
    New-Item -ItemType Directory -Force -Path $toolsStaging | Out-Null
    Expand-Archive -LiteralPath $commandLineToolsZip -DestinationPath $toolsStaging -Force
    Remove-ToolingPath $latestToolsRoot
    Move-Item -LiteralPath (Assert-ToolingPath (Join-Path $toolsStaging "cmdline-tools")) -Destination (Assert-ToolingPath $latestToolsRoot)
    Remove-ToolingPath $toolsStaging
}

$env:ANDROID_SDK_ROOT = $sdkRoot
$env:ANDROID_HOME = $sdkRoot
$sdkManager = Join-Path $latestToolsRoot "bin\sdkmanager.bat"
(1..100 | ForEach-Object { "y" }) | & $sdkManager "--sdk_root=$sdkRoot" --licenses | Out-Host
& $sdkManager "--sdk_root=$sdkRoot" "platforms;android-37"
$api37PlatformDirectories = @(
    (Join-Path $sdkRoot "platforms\android-37"),
    (Join-Path $sdkRoot "platforms\android-37.0"),
    (Join-Path $sdkRoot "platforms\android-37.1")
)
$hasApi37Platform = @($api37PlatformDirectories | Where-Object { (Test-Path -LiteralPath (Join-Path $_ "android.jar")) -and (Test-Path -LiteralPath (Join-Path $_ "package.xml")) }).Count -gt 0
if (-not $hasApi37Platform) {
    # Android 17 preview is currently published as android-37.0, while AGP still uses compileSdk = 37.
    $android37PreviewPackage = "platforms;android-37.0"
    $sdkManagerSucceeded = Invoke-SdkManagerInstall @($android37PreviewPackage)
    $hasApi37Platform = @($api37PlatformDirectories | Where-Object { (Test-Path -LiteralPath (Join-Path $_ "android.jar")) -and (Test-Path -LiteralPath (Join-Path $_ "package.xml")) }).Count -gt 0
    if (-not $hasApi37Platform) {
        Write-Warning "sdkmanager did not install Android SDK Platform 37.0 (success: $sdkManagerSucceeded); using verified official fallback archive."
        Install-Platform37Fallback
        $hasApi37Platform = (Test-Path -LiteralPath (Join-Path $sdkRoot "platforms\android-37.0\android.jar")) -and (Test-Path -LiteralPath (Join-Path $sdkRoot "platforms\android-37.0\package.xml"))
    }
}
if (-not $hasApi37Platform) {
    throw "Android SDK Platform 37 could not be installed from platforms;android-37, platforms;android-37.0, or platforms;android-37.1."
}
$buildToolsDirectory = Join-Path $sdkRoot "build-tools\36.0.0"
$buildToolsInstalled = Test-Path -LiteralPath (Join-Path $buildToolsDirectory "aapt2.exe")
if (-not $buildToolsInstalled) {
    $sdkManagerSucceeded = Invoke-SdkManagerInstall @("build-tools;36.0.0")
    $buildToolsInstalled = Test-Path -LiteralPath (Join-Path $buildToolsDirectory "aapt2.exe")
    if (-not $buildToolsInstalled) {
        Write-Warning "sdkmanager did not install build-tools 36.0.0 (success: $sdkManagerSucceeded); using verified official fallback archive."
        Install-BuildToolsFallback
    }
}
$platformToolsAdb = Join-Path $sdkRoot "platform-tools\adb.exe"
if (-not (Test-Path -LiteralPath $platformToolsAdb)) {
    $platformToolsInstalled = Invoke-SdkManagerInstall @("platform-tools")
    if (-not (Test-Path -LiteralPath $platformToolsAdb)) {
        throw "Android platform-tools could not be installed (sdkmanager success: $platformToolsInstalled)."
    }
}
if (-not (Test-Path -LiteralPath (Join-Path $buildToolsDirectory "aapt2.exe"))) {
    throw "Android build-tools 36.0.0 could not be installed."
}

$gradleZip = Join-Path $downloadsRoot "gradle-9.5.0-bin.zip"
Download-File "https://services.gradle.org/distributions/gradle-9.5.0-bin.zip" $gradleZip
$gradleBat = Join-Path $gradleRoot "bin\gradle.bat"
if (-not (Test-Path -LiteralPath $gradleBat)) {
    $gradleStaging = Join-Path $toolingRoot "gradle-staging"
    Remove-ToolingPath $gradleStaging
    New-Item -ItemType Directory -Force -Path $gradleStaging | Out-Null
    Expand-Archive -LiteralPath $gradleZip -DestinationPath $gradleStaging -Force
    Remove-ToolingPath $gradleRoot
    Move-Item -LiteralPath (Assert-ToolingPath (Join-Path $gradleStaging "gradle-9.5.0")) -Destination (Assert-ToolingPath $gradleRoot)
    Remove-ToolingPath $gradleStaging
}

$escapedSdkRoot = $sdkRoot.Replace('\', '\\').Replace(':', '\:')
[IO.File]::WriteAllText((Join-Path $repositoryRoot "local.properties"), "sdk.dir=$escapedSdkRoot`r`n", [Text.UTF8Encoding]::new($false))

if (-not (Test-Path -LiteralPath (Join-Path $repositoryRoot "gradlew.bat"))) {
    Push-Location $repositoryRoot
    try {
        & $gradleBat wrapper --gradle-version 9.5.0 --distribution-type bin
        if ($LASTEXITCODE -ne 0) {
            throw "Gradle wrapper generation failed with exit code $LASTEXITCODE."
        }
    }
    finally {
        Pop-Location
    }
}

$jdkVersion = (& (Join-Path $jdkHome "bin\javac.exe") -version 2>&1 | Out-String).Trim()
$sdkVersion = (& $sdkManager --version | Out-String).Trim()
$gradleVersion = (& $gradleBat --version | Select-String "Gradle " | Select-Object -First 1).ToString().Trim()
Write-Host "Resolved JDK: $jdkHome ($jdkVersion)"
Write-Host "Resolved Android SDK: $sdkRoot (cmdline-tools $sdkVersion)"
Write-Host "Resolved Gradle: $gradleRoot ($gradleVersion)"
