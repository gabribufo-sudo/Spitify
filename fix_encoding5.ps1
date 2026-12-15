$files = Get-ChildItem -Recurse -File -Path "C:\Users\gabri\StudioProjects\Spitify\app\src" -Include "*.kt" | Where-Object { $_.FullName -notmatch "\\build\\" }

$replacements = @{
    [string]::Join("", [char]0xE2, [char]0x80, [char]0xBA) = [char]0x203A  # ›
    [string]::Join("", [char]0xE2, [char]0x80, [char]0xB9) = [char]0x2039  # ‹
    [string]::Join("", [char]0xE2, [char]0x80, [char]0x93) = [char]0x2013  # –
    [string]::Join("", [char]0xE2, [char]0x80, [char]0x94) = [char]0x2014  # —
    [string]::Join("", [char]0xE2, [char]0x80, [char]0x93) = "-"         # -
    [string]::Join("", [char]0xE2, [char]0x80, [char]0xA2) = [char]0x2022  # •
    [string]::Join("", [char]0xE2, [char]0x80, [char]0x99) = [char]0x2019  # '
    [string]::Join("", [char]0xE2, [char]0x80, [char]0x98) = [char]0x2018  # '
    [string]::Join("", [char]0xE2, [char]0x80, [char]0x9C) = '"'          # "
    [string]::Join("", [char]0xE2, [char]0x80, [char]0x9D) = '"'          # "
    [string]::Join("", [char]0xE2, [char]0x80, [char]0xA6) = [char]0x2026  # …
    [string]::Join("", [char]0xE2, [char]0x80, [char]0xB0) = [char]0x2030  # ‰
    [string]::Join("", [char]0xE2, [char]0x80, [char]0x99) = [char]0x2122  # ™
    [string]::Join("", [char]0xE2, [char]0x80, [char]0x98) = [char]0x2018  # '
    [string]::Join("", [char]0xE2, [char]0x80, [char]0x9C) = '"'          # "
    [string]::Join("", [char]0xC2, [char]0xAB) = [char]0x00AB            # «
    [string]::Join("", [char]0xC2, [char]0xBB) = [char]0x00BB            # »
    [string]::Join("", [char]0xC2, [char]0xB7) = [char]0x00B7            # ·
}

foreach ($file in $files) {
    $content = Get-Content $file.FullName -Raw
    $newContent = $content
    foreach ($kvp in $replacements.GetEnumerator()) {
        $newContent = $newContent.Replace($kvp.Key, $kvp.Value)
    }
    if ($content -ne $newContent) {
        Set-Content -Path $file.FullName -Value $newContent -Encoding UTF8
        Write-Host "Updated: $($file.FullName)"
    }
}