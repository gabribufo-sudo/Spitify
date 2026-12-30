package com.gabribu.spitify.data.friends

import android.net.Uri
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray

@Entity(tableName = "spitify_friends")
data class SpitifyFriendEntity(
    @PrimaryKey val id: String,
    val username: String,
    val displayName: String,
    val email: String = "",
    val avatarUrl: String? = null,
    val source: String = "manual",
    val totalMinutes: Long = 0L,
    val topTracksJson: String = "[]",
    val topArtistsJson: String = "[]",
    val isPinned: Boolean = false,
    val addedAtMillis: Long = System.currentTimeMillis(),
) {
    val topTracks: List<String> get() = decodeStringList(topTracksJson)
    val topArtists: List<String> get() = decodeStringList(topArtistsJson)
}

@Dao
interface SpitifyFriendDao {
    @Query("SELECT * FROM spitify_friends ORDER BY isPinned DESC, totalMinutes DESC, displayName COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<SpitifyFriendEntity>>

    @Query("SELECT * FROM spitify_friends ORDER BY isPinned DESC, totalMinutes DESC, displayName COLLATE NOCASE ASC")
    suspend fun getAll(): List<SpitifyFriendEntity>

    @Query("SELECT * FROM spitify_friends WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SpitifyFriendEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(friend: SpitifyFriendEntity)

    @Query("UPDATE spitify_friends SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("DELETE FROM spitify_friends WHERE id = :id")
    suspend fun deleteById(id: String)
}

val SPITIFY_FRIENDS_MIGRATION = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `spitify_friends` (
                `id` TEXT NOT NULL,
                `username` TEXT NOT NULL,
                `displayName` TEXT NOT NULL,
                `email` TEXT NOT NULL DEFAULT '',
                `avatarUrl` TEXT,
                `source` TEXT NOT NULL DEFAULT 'manual',
                `totalMinutes` INTEGER NOT NULL DEFAULT 0,
                `topTracksJson` TEXT NOT NULL DEFAULT '[]',
                `topArtistsJson` TEXT NOT NULL DEFAULT '[]',
                `isPinned` INTEGER NOT NULL DEFAULT 0,
                `addedAtMillis` INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
    }
}

/** Wrapped Party button in Amicizie is automatically shown from December through February. */
fun isWrappedPartySeason(calendar: Calendar = Calendar.getInstance()): Boolean {
    val month = calendar.get(Calendar.MONTH) + 1
    return month == 12 || month == 1 || month == 2
}

fun encodeStringList(items: List<String>, maxItems: Int = 10): String {
    val arr = JSONArray()
    items.asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase(Locale.ROOT) }
        .take(maxItems)
        .forEach { arr.put(it) }
    return arr.toString()
}

fun decodeStringList(json: String): List<String> {
    if (json.isBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                arr.optString(i)?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
            }
        }
    }.getOrDefault(emptyList())
}

fun normalizeFriendId(raw: String): String =
    raw.trim()
        .removePrefix("@")
        .lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9._@-]+"), "_")
        .trim('_')
        .ifEmpty { "user_${System.currentTimeMillis()}" }

object FriendInviteCodec {
    private const val SEP = "||"

    fun buildDeepLink(
        username: String,
        displayName: String,
        totalMinutes: Long,
        topArtists: List<String>,
        topTracks: List<String>,
        avatarUrl: String? = null,
    ): String {
        val safeUser = normalizeFriendId(username)
        val safeDisplay = displayName.trim().ifBlank { username.trim().ifBlank { "Vivify" } }.take(40)
        val builder = Uri.parse("https://vivify-download.vercel.app/?action=friend").buildUpon()
            .appendQueryParameter("id", safeUser)
            .appendQueryParameter("name", safeDisplay)
            .appendQueryParameter("u", safeUser)
            .appendQueryParameter("n", safeDisplay)
            .appendQueryParameter("m", totalMinutes.coerceAtLeast(0L).toString())
        val artistsPacked = topArtists.map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(8).joinToString(SEP)
        if (artistsPacked.isNotEmpty()) builder.appendQueryParameter("ta", artistsPacked)
        val tracksPacked = topTracks.map { it.trim().take(52) }.filter { it.isNotEmpty() }.take(8).joinToString(SEP)
        if (tracksPacked.isNotEmpty()) builder.appendQueryParameter("tt", tracksPacked)
        if (!avatarUrl.isNullOrBlank() && (avatarUrl.startsWith("https://") || avatarUrl.startsWith("http://"))) {
            builder.appendQueryParameter("av", avatarUrl.trim())
        }
        return builder.build().toString()
    }

    fun parseUri(uri: Uri): SpitifyFriendEntity? {
        val actionParam = uri.getQueryParameter("action").orEmpty()
        val isSpitifyFriend = uri.scheme.equals("spitify", ignoreCase = true) &&
            uri.host.equals("friend", ignoreCase = true)
        val isWebFriend = (uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)) &&
            (uri.host.equals("vivify-download.vercel.app", ignoreCase = true) || uri.host.equals("spitify-website.vercel.app", ignoreCase = true) || uri.getQueryParameter("spitify_friend") == "1") &&
            (actionParam.equals("friend", ignoreCase = true) || uri.path?.contains("friend", ignoreCase = true) == true || !uri.getQueryParameter("id").isNullOrBlank() || !uri.getQueryParameter("u").isNullOrBlank())
        if (!isSpitifyFriend && !isWebFriend) return null

        val rawUser = (uri.getQueryParameter("id") ?: uri.getQueryParameter("u"))?.trim().orEmpty()
        val rawName = (uri.getQueryParameter("name") ?: uri.getQueryParameter("n"))?.trim().orEmpty()
        val rawEmail = uri.getQueryParameter("e")?.trim().orEmpty()
        if (rawUser.isBlank() && rawName.isBlank() && rawEmail.isBlank()) return null

        val username = rawUser.ifBlank { rawEmail.substringBefore("@").ifBlank { rawName } }
        val displayName = rawName.ifBlank { username }
        val minutes = uri.getQueryParameter("m")?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val artists = uri.getQueryParameter("ta").orEmpty().split(SEP).map { it.trim() }.filter { it.isNotEmpty() }
        val tracks = uri.getQueryParameter("tt").orEmpty().split(SEP).map { it.trim() }.filter { it.isNotEmpty() }
        val avatar = uri.getQueryParameter("av")?.trim()?.takeIf { it.startsWith("http") }

        return SpitifyFriendEntity(
            id = normalizeFriendId(rawEmail.ifBlank { username }),
            username = username,
            displayName = displayName,
            email = rawEmail,
            avatarUrl = avatar,
            source = "link",
            totalMinutes = minutes,
            topTracksJson = encodeStringList(tracks),
            topArtistsJson = encodeStringList(artists),
            addedAtMillis = System.currentTimeMillis(),
        )
    }

    fun parseTextInput(raw: String): SpitifyFriendEntity? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.contains("spitify://friend", ignoreCase = true) || trimmed.contains("spitify_friend=1", ignoreCase = true)) {
            val extracted = Regex("(spitify://friend\\S+|https?://\\S+)").find(trimmed)?.value ?: trimmed
            runCatching { parseUri(Uri.parse(extracted)) }.getOrNull()?.let { return it }
        }
        return null
    }
}
