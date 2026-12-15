$files = Get-ChildItem -Recurse -File -Path "C:\Users\gabri\StudioProjects\Spitify\app\src" -Include "*.kt" | Where-Object { $_.FullName -notmatch "\\build\\" }

$oldChars = @(
    [char]0xE2 + [char]0x80 + [char]0xBA,  # U+203A SINGLE RIGHT-POINTING ANGLE QUOTATION MARK
    [char]0xE2 + [char]0x80 + [char]0xB9,  # U+2039 SINGLE LEFT-POINTING ANGLE QUOTATION MARK
    [char]0xE2 + [char]0x80 + [char]0x93,  # U+2013 EN DASH
    [char]0xE2 + [char]0x80 + [char]0x94,  # U+2014 EM DASH
    [char]0xE2 + [char]0x80 + [char]0xA2,  # U+2022 BULLET
    [char]0xE2 + [char]0x80 + [char]0x99,  # U+2019 RIGHT SINGLE QUOTATION MARK
    [char]0xE2 + [char]0x80 + [char]0x98,  # U+2018 LEFT SINGLE QUOTATION MARK
    [char]0xE2 + [char]0x80 + [char]0x9C,  # U+201C LEFT DOUBLE QUOTATION MARK
    [char]0xE2 + [char]0x80 + [char]0x9D,  # U+201D RIGHT DOUBLE QUOTATION MARK
    [char]0xE2 + [char]0x80 + [char]0xA6,  # U+2026 HORIZONTAL ELLIPSIS
    [char]0xE2 + [char]0x80 + [char]0xB0,  # U+2030 PER MILLE SIGN
    [char]0xE2 + [char]0x80 + [char]0x99,  # U+2122 TRADE MARK SIGN
    [char]0xE2 + [char]0x80 + [char]0x98,  # U+2018 LEFT SINGLE QUOTATION MARK
    [char]0xE2 + [char]0x80 + [char]0x9C,  # U+201C LEFT DOUBLE QUOTATION MARK
    [char]0xC2 + [char]0xAB,               # U+00AB LEFT-POINTING DOUBLE ANGLE QUOTATION MARK
    [char]0xC2 + [char]0xBB,               # U+00BB RIGHT-POINTING DOUBLE ANGLE QUOTATION MARK
    [char]0xC2 + [char]0xB7                # U+00B7 MIDDLE DOT
)

$newChars = @(
    [char]0x203A,  # U+203A SINGLE RIGHT-POINTING ANGLE QUOTATION MARK
    [char]0x2039,  # U+2039 SINGLE LEFT-POINTING ANGLE QUOTATION MARK
    [char]0x2013,  # U+2013 EN DASH
    [char]0x2014,  # U+2014 EM DASH
    [char]0x2022,  # U+2022 BULLET
    [char]0x2019,  # U+2019 RIGHT SINGLE QUOTATION MARK
    [char]0x2018,  # U+2018 LEFT SINGLE QUOTATION MARK
    [char]0x201C,  # U+201C LEFT DOUBLE QUOTATION MARK
    [char]0x201D,  # U+201D RIGHT DOUBLE QUOTATION MARK
    [char]0x2026,  # U+2026 HORIZONTAL ELLIPSIS
    [char]0x2030,  # U+2030 PER MILLE SIGN
    [char]0x2122,  # U+2122 TRADE MARK SIGN
    [char]0x2018,  # U+2018 LEFT SINGLE QUOTATION MARK
    [char]0x201C,  # U+201C LEFT DOUBLE QUOTATION MARK
    [char]0x00AB,  # U+00AB LEFT-POINTING DOUBLE ANGLE QUOTATION MARK
    [char]0x00BB,  # U+00BB RIGHT-POINTING DOUBLE ANGLE QUOTATION MARK
    [char]0x00B7   # U+00B7 MIDDLE DOT
)

for ($i = 0; $i -lt $oldChars.Count; $i++) {
    $oldChar = $oldChars[$i]
    $newChar = $newChars[$i]
    $msg1 = "Replacing " + [int][char]$oldChar + " with " + [int][char]$newChar
    Write-Host $msg1
    
    foreach ($file in $files) {
        $content = Get-Content $file.FullName -Raw
        $newContent = $content.Replace($oldChar, $newChar)
        if ($content -ne $newContent) {
            Set-Content -Path $file.FullName -Value $newContent -Encoding UTF8
            $msg2 = "Updated: " + $file.FullName
            Write-Host $msg2
        }
    }
}

# Handle the duplicate EN DASH case (appears twice in the oldChars array)
$specialOld = [char]0xE2 + [char]0x80 + [char]0x93  # EN DASH
$specialNew1 = [char]0x2013  # EN DASH

$msg3 = "Handling duplicate EN DASH character..."
Write-Host $msg3
foreach ($file in $files) {
    $content = Get-Content $file.FullName -Raw
    $newContent = $content.Replace($specialOld, $specialNew1)
    if ($content -ne $newContent) {
        Set-Content -Path $file.FullName -Value $newContent -Encoding UTF8
        $msg4 = "Updated: " + $file.FullName
        Write-Host $msg4
    }
}