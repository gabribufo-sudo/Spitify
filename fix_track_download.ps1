$path = 'C:\Users\gabri\StudioProjects\Spitify\app\src\main\java\com\gabribu\spitify\data\download\TrackDownloadManager.kt'
$content = [IO.File]::ReadAllText($path)

$old = @"
    fun downloadTrack(
        title: String,
        artist: String,
        album: String? = null,
        artworkUrl: String? = null,
        year: String? = null,
        videoId: String? = null,
        durationMs: Long? = null,
        qualityOverride: Int? = null,
    ) {
        val key = makeDownloadKey(title, artist)
"@

$new = @"
    fun downloadTrack(
        title: String,
        artist: String,
        album: String? = null,
        artworkUrl: String? = null,
        year: String? = null,
        videoId: String? = null,
        durationMs: Long? = null,
        qualityOverride: Int? = null,
    ) {
        // Disable YouTube downloads on Play Store build for policy compliance
        if (BuildConfig.IS_PLAY_STORE) {
            android.util.Log.w("TrackDownloadManager", "YouTube download disabled on Play Store build")
            return
        }
        
        val key = makeDownloadKey(title, artist)
"@

$content = $content -replace [regex]::Escape($old), $new
[IO.File]::WriteAllText($path, $content)
Write-Host 'Done'