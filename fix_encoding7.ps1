$files = Get-ChildItem -Recurse -File -Path "C:\Users\gabri\StudioProjects\Spitify\app\src" -Include "*.kt" | Where-Object { $_.FullName -notmatch "\\build\\" }

$oldChars = @(
    [char]0xE2 + [char]0x80 + [char]0xBA,  # ›
    [char]0xE2 + [char]0x80 + [char]0xB9,  # ‹
    [char]0xE2 + [char]0x80 + [char]0x93,  # –
    [char]0xE2 + [char]0x80 + [char]0x94,  # —
    [char]0xE2 + [char]0x80 + [char]0xA2,  # •
    [char]0xE2 + [char]0x80 + [char]0x99,  # '
    [char]0xE2 + [char]0x80 + [char]0x98,  # '
    [char]0xE2 + [char]0x80 + [char]0x9C,  # "
    [char]0xE2 + [char]0x80 + [char]0x9D,  # "
    [char]0xE2 + [char]0x80 + [char]0xA6,  # …
    [char]0xE2 + [char]0x80 + [char]0xB0,  # ‰
    [char]0xE2 + [char]0x80 + [char]0x99,  # ™
    [char]0xE2 + [char]0x80 + [char]0x98,  # '
    [char]0xE2 + [char]0x80 + [char]0x9C,  # "
    [char]0xC2 + [char]0xAB,               # «
    [char]0xC2 + [char]0xBB,               # »
    [char]0xC2 + [char]0xB7                # ·
)

$newChars = @(
    [char]0x203A,  # ›
    [char]0x2039,  # ‹
    [char]0x2013,  # –
    [char]0x2014,  # —
    [char]0x2022,  # •
    [char]0x2019,  # '
    [char]0x2018,  # '
    [char]0x201C,  # "
    [char]0x201D,  # "
    [char]0x2026,  # …
    [char]0x2030,  # ‰
    [char]0x2122,  # ™
    [char]0x2018,  # '
    [char]0x201C,  # "
    [char]0x00AB,  # «
    [char]0x00BB,  # »
    [char]0x00B7   # ·
)

# Handle the – / — / - issue separately since – appears twice
$specialOld = [char]0xE2 + [char]0x80 + [char]0x93  # –
$specialNew1 = [char]0x2013  # –
$specialNew2 = "-"         # - (for the second occurrence)

for ($i = 0; $i -lt $oldChars.Count; $i++) {
    $oldChar = $oldChars[$i]
    $newChar = $newChars[$i]
    Write-Host "Replacing $([int][char]$oldChar) with $([int][char]$newChar)"
    
    $files = Get-ChildItem -Recurse -File -Path "C:\Users\gabri\StudioProjects\Spitify\app\src" -Include "*.kt" | Where-Object { $_.FullName -notmatch "\\build\\" }
    foreach ($file in $files) {
        $content = Get-Content $file.FullName -Raw
        $newContent = $content.Replace($oldChar, $newChar)
        if ($content -ne $newContent) {
            Set-Content -Path $file.FullName -Value $newContent -Encoding UTF8
            Write-Host "Updated: $($file.FullName)"
        }
    }
}

# Handle the duplicate – case
Write-Host "Handling duplicate – character..."
$files = Get-ChildItem -Recurse -File -Path "C:\Users\gabri\StudioProjects\Spitify\app\src" -Include "*.kt" | Where-Object { $_.FullName -notmatch "\\build\\" }
foreach ($file in $files) {
    $content = Get-Content $file.FullName -Raw
    $newContent = $content.Replace($specialOld, $specialNew1)
    if ($content -ne $newContent) {
        Set-Content -Path $file.FullName -Value $newContent -Encoding UTF8
        Write-Host "Updated: $($file.FullName)"
    }
}