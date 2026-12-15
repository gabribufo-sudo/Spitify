$files = Get-ChildItem -Recurse -File -Path "C:\Users\gabri\StudioProjects\Spitify\app\src" -Include "*.kt" | Where-Object { $_.FullName -notmatch "\\build\\" }

$replacements = @{
    "â€º" = "›"
    "â€¹" = "‹"
    "â€" = "—"
    "â€" = "–"
    "â€" = "-"
    "â€¢" = "•"
    "â€™" = "’"
    "â€˜" = "‘"
    "â€œ" = '"'
    "â€" = '"'
    "â€¦" = "…"
    "â€°" = "‰"
    "â€™" = "™"
    "â€˜" = "‘"
    "â€œ" = '"'
    "Â«" = "«"
    "Â»" = "»"
    "Â·" = "·"
    "â€¢" = "•"
    "â€" = "—"
    "â€" = "–"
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