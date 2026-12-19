param(
    [string]$Version
)

$msixVersion = "$Version.0"

# Find the built executable directly in the Rust target release directory
# (bunx tauri build places the main binary here, not in NSIS bundle)
$releaseDir = "$(Get-Location)/desktop/src-tauri/target/x86_64-pc-windows-msvc/release"
if (-not (Test-Path $releaseDir)) {
    $releaseDir = "$(Get-Location)/desktop/src-tauri/target/release"
}
if (-not (Test-Path $releaseDir)) {
    Write-Error "Could not find release directory"
    exit 1
}

# Find the main executable (excluding setup/uninstall)
$exeFiles = Get-ChildItem $releaseDir -Filter "*.exe" -ErrorAction SilentlyContinue | Where-Object { 
    $_.Name -notmatch 'setup' -and $_.Name -notmatch 'uninstall' -and $_.Name -notmatch 'install' 
} | Select-Object -First 1

if (-not $exeFiles) {
    Write-Error "Could not find main executable in $releaseDir"
    Get-ChildItem $releaseDir -Filter "*.exe" -ErrorAction SilentlyContinue | Write-Host
    exit 1
}
Write-Host "Found main executable: $($exeFiles.Name)"

# Create MSIX staging directory
$stagingDir = "$(Get-Location)/msix_staging"
if (Test-Path $stagingDir) { Remove-Item $stagingDir -Recurse -Force }
New-Item -ItemType Directory -Force -Path $stagingDir | Out-Null
New-Item -ItemType Directory -Force -Path "$stagingDir/Assets" | Out-Null

# Copy main executable (rename to Spitify.exe if needed)
$targetExe = "$stagingDir/Spitify.exe"
Copy-Item $exeFiles.FullName -Destination $targetExe -Force
Write-Host "Copied main executable as Spitify.exe"

# Copy any DLLs and resource files from release directory
Get-ChildItem $releaseDir -Filter "*.dll" -ErrorAction SilentlyContinue | ForEach-Object {
    Copy-Item $_.FullName -Destination "$stagingDir/$($_.Name)" -Force
}
Get-ChildItem $releaseDir -Filter "*.dat" -ErrorAction SilentlyContinue | ForEach-Object {
    Copy-Item $_.FullName -Destination "$stagingDir/$($_.Name)" -Force
}
Get-ChildItem $releaseDir -Filter "*.pdb" -ErrorAction SilentlyContinue | ForEach-Object {
    Copy-Item $_.FullName -Destination "$stagingDir/$($_.Name)" -Force
}
Write-Host "Copied DLLs and resources"

# Copy required assets (Windows Store icons)
Copy-Item "$(Get-Location)/desktop/src-tauri/icons/StoreLogo.png" "$stagingDir/Assets/StoreLogo.png" -Force
Copy-Item "$(Get-Location)/desktop/src-tauri/icons/Square44x44Logo.png" "$stagingDir/Assets/Square44x44Logo.png" -Force
Copy-Item "$(Get-Location)/desktop/src-tauri/icons/Square150x150Logo.png" "$stagingDir/Assets/Square150x150Logo.png" -Force
Copy-Item "$(Get-Location)/desktop/src-tauri/icons/Square310x310Logo.png" "$stagingDir/Assets/Wide310x150Logo.png" -Force
Write-Host "Copied Store assets"

# Create AppxManifest.xml
$manifest = @"
<?xml version="1.0" encoding="utf-8"?>
<Package xmlns="http://schemas.microsoft.com/appx/manifest/foundation/windows10"
         xmlns:uap="http://schemas.microsoft.com/appx/manifest/uap/windows10"
         xmlns:uap3="http://schemas.microsoft.com/appx/manifest/uap/windows10/3"
         xmlns:uap5="http://schemas.microsoft.com/appx/manifest/uap/windows10/5"
         xmlns:rescap="http://schemas.microsoft.com/appx/manifest/foundation/windows10/restrictedcapabilities"
         IgnorableNamespaces="uap uap3 uap5 rescap">
  <Identity Name="Gabribu.Spitify"
            Publisher="CN=4E98D693-01D1-43C3-A811-270CB729AAF8"
            Version="$msixVersion"
            ProcessorArchitecture="x64" />
  <Properties>
    <DisplayName>Spitify</DisplayName>
    <PublisherDisplayName>Gabribu</PublisherDisplayName>
    <Description>Spitify desktop music player - YouTube Music client with Liquid Glass UI, Bit-Perfect USB DAC, Parametric EQ, AutoEQ, Automix</Description>
    <Logo>Assets\StoreLogo.png</Logo>
  </Properties>
  <Resources>
    <Resource Language="en-us" />
    <Resource Language="it-it" />
  </Resources>
  <Dependencies>
    <TargetDeviceFamily Name="Windows.Desktop" MinVersion="10.0.17763.0" MaxVersionTested="10.0.26100.0" />
  </Dependencies>
  <Capabilities>
    <Capability Name="internetClient" />
    <Capability Name="internetClientServer" />
    <Capability Name="privateNetworkClientServer" />
    <rescap:Capability Name="runFullTrust" />
  </Capabilities>
  <Applications>
    <Application Id="Spitify"
                 Executable="Spitify.exe"
                 EntryPoint="Windows.FullTrustApplication">
      <uap:VisualElements DisplayName="Spitify"
                          Square150x150Logo="Assets\Square150x150Logo.png"
                          Square44x44Logo="Assets\Square44x44Logo.png"
                          Description="Spitify desktop music player"
                          BackgroundColor="#10B981"
                          AppListEntry="default">
        <uap:DefaultTile Wide310x150Logo="Assets\Wide310x150Logo.png" />
        <uap:SplashScreen Image="Assets\StoreLogo.png" />
      </uap:VisualElements>
      <Extensions>
        <uap5:Extension Category="windows.protocol">
          <uap5:Protocol Name="spitify">
            <uap5:DisplayName>Spitify Protocol</uap5:DisplayName>
          </uap5:Protocol>
        </uap5:Extension>
      </Extensions>
    </Application>
  </Applications>
</Package>
"@
$manifest | Out-File -FilePath "$stagingDir/AppxManifest.xml" -Encoding utf8
Write-Host "Created AppxManifest.xml"

# Find makeappx.exe - try multiple locations
$makeappx = $null
$searchPaths = @(
    "C:\Program Files (x86)\Windows Kits\10\bin\*\x64\makeappx.exe",
    "C:\Program Files\Windows Kits\10\bin\*\x64\makeappx.exe",
    "C:\Program Files (x86)\Windows Kits\10\bin\10.0.*\x64\makeappx.exe"
)
foreach ($path in $searchPaths) {
    $found = Get-ChildItem $path -ErrorAction SilentlyContinue | Select-Object -Last 1
    if ($found) {
        $makeappx = $found
        break
    }
}
if (-not $makeappx) {
    Write-Error "makeappx.exe not found in Windows SDK"
    exit 1
}
Write-Host "Using makeappx.exe: $($makeappx.FullName)"

# Create MSIX package
$artifactDir = "$(Get-Location)/artifacts-windows"
New-Item -ItemType Directory -Force -Path $artifactDir | Out-Null
$msixPath = "$artifactDir/Spitify-v$Version-MicrosoftStore-x64.msix"

& $makeappx.FullName pack /d $stagingDir /p $msixPath /o /v
if ($LASTEXITCODE -ne 0) {
    Write-Error "makeappx.exe failed with exit code $LASTEXITCODE"
    exit 1
}
Write-Host "Created MSIX: $msixPath"

# Verify MSIX
$msixInfo = & $makeappx.FullName info /p $msixPath
Write-Host "MSIX Info: $msixInfo"

echo "msix=$msixPath" >> $env:GITHUB_OUTPUT