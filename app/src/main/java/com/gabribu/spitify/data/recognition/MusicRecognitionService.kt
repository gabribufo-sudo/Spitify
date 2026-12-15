package com.gabribu.spitify.data.recognition

import com.gabribu.spitify.BuildConfig
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody

@Serializable
private data class AuddResponse(
    val status: String? = null,
    val result: AuddResult? = null,
    val error: AuddError? = null,
)

@Serializable
private data class AuddError(
    @SerialName("error_code") val errorCode: Int? = null,
    @SerialName("error_message") val errorMessage: String? = null,
)

@Serializable
private data class AuddResult(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    @SerialName("song_link") val songLink: String? = null,
    val spotify: AuddSpotify? = null,
    @SerialName("apple_music") val appleMusic: AuddAppleMusic? = null,
)

@Serializable
private data class AuddSpotify(
    val name: String? = null,
    val album: AuddSpotifyAlbum? = null,
)

@Serializable
private data class AuddSpotifyAlbum(
    val name: String? = null,
    val images: List<AuddImage>? = null,
)

@Serializable
private data class AuddImage(
    val url: String? = null,
    val width: Int? = null,
    val height: Int? = null,
)

@Serializable
private data class AuddAppleMusic(
    @SerialName("albumName") val albumName: String? = null,
    val artwork: AuddAppleArtwork? = null,
    val url: String? = null,
)

@Serializable
private data class AuddAppleArtwork(
    val url: String? = null,
)

/**
 * Real audio recognition client backed by AudD's HTTPS multipart API.
 * Uploads a recorded WAV sample and parses title, artist, album, and artwork metadata.
 */
@Singleton
class MusicRecognitionService @Inject constructor(baseClient: OkHttpClient) {

    private val http = baseClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun recognizeWav(wavFile: File): RecognizedSong = withContext(Dispatchers.IO) {
        if (!wavFile.exists() || wavFile.length() <= 44L) {
            throw RecognitionFailure.NoMatch()
        }

        val multipartBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("api_token", AUDD_API_TOKEN)
            .addFormDataPart("return", "apple_music,spotify")
            .addFormDataPart(
                "file",
                wavFile.name,
                wavFile.asRequestBody("audio/wav".toMediaType()),
            )
            .build()

        val request = Request.Builder()
            .url(AUDD_ENDPOINT)
            .post(multipartBody)
            .build()

        try {
            http.newCall(request).execute().use { response ->
                val code = response.code
                when {
                    code == 429 -> throw RecognitionFailure.RateLimited()
                    code == 404 -> throw RecognitionFailure.NoMatch()
                    code !in 200..299 -> throw RecognitionFailure.Server(code)
                }

                val rawBody = response.body?.string().orEmpty()
                val parsed = runCatching { json.decodeFromString<AuddResponse>(rawBody) }.getOrNull()
                    ?: throw RecognitionFailure.NoMatch()

                if (parsed.status.equals("error", ignoreCase = true)) {
                    when (parsed.error?.errorCode) {
                        901, 429 -> throw RecognitionFailure.RateLimited()
                        else -> throw RecognitionFailure.NoMatch()
                    }
                }

                val result = parsed.result ?: throw RecognitionFailure.NoMatch()
                val title = result.title?.takeIf { it.isNotBlank() }
                    ?: result.spotify?.name?.takeIf { it.isNotBlank() }
                    ?: throw RecognitionFailure.NoMatch()

                val artist = result.artist.orEmpty().trim()
                val album = result.album?.takeIf { it.isNotBlank() }
                    ?: result.spotify?.album?.name?.takeIf { it.isNotBlank() }
                    ?: result.appleMusic?.albumName?.takeIf { it.isNotBlank() }

                val spotifyArtwork = result.spotify?.album?.images
                    ?.sortedByDescending { it.width ?: 0 }
                    ?.firstOrNull { !it.url.isNullOrBlank() }
                    ?.url

                val appleArtwork = result.appleMusic?.artwork?.url
                    ?.takeIf { it.isNotBlank() }
                    ?.replace("{w}", "600")
                    ?.replace("{h}", "600")

                RecognizedSong(
                    title = title.trim(),
                    artist = artist,
                    album = album?.trim(),
                    coverUrl = spotifyArtwork ?: appleArtwork,
                    shazamUrl = result.songLink ?: result.appleMusic?.url,
                )
            }
        } catch (e: RecognitionFailure) {
            throw e
        } catch (e: IOException) {
            throw RecognitionFailure.Network(e)
        }
    }

    companion object {
        const val AUDD_API_TOKEN = BuildConfig.AUDD_API_TOKEN
        private const val AUDD_ENDPOINT = "https://api.audd.io/"
    }
}

