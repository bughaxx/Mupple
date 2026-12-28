package com.bughaxx.mupple

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID

data class Album(val id: String, val name: String, val artist: String)

data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val cover: String,
    val url: String = "",
    val starred: Boolean = false,
    val track: Int = 0,
    val duration: Int = 0,
    val year: Int = 0,
    val genre: String = "",
    val suffix: String = "",
    val bitDepth: Int = 0,
    val samplingRate: Int = 0,
    val channels: Int = 0,
    val bitRate: Int = 0,
    val albumId: String = ""
)

data class Playlist(val id: String, val name: String, val cover: String, val count: Int)

class Navidrome(context: Context) {

    private val app = context.applicationContext

    init {
        Sources.init(context)
    }

    suspend fun local() = withContext(Dispatchers.IO) {
        LocalMusic.tracks(app)
    }

    private fun localCards(tracks: List<Track>): List<Card> =
        tracks.sortedByDescending { it.added }
            .distinctBy { it.albumId }
            .map { t ->
                Card(
                    t.album,
                    t.song.artist,
                    t.song.cover,
                    false,
                    Page(t.album, albumId = t.albumId) {
                        songs(t.albumId)
                    }
                )
            }

    private val prefs = context.getSharedPreferences("server", Context.MODE_PRIVATE)

    val loggedIn get() = prefs.contains("token")

    fun url(method: String, vararg params: Pair<String, String>): String {
        val b = Uri.parse(prefs.getString("url", "")).buildUpon()
            .appendPath("rest")
            .appendPath(method)

        (listOf(
            "u" to prefs.getString("user", "")!!,
            "t" to prefs.getString("token", "")!!,
            "s" to prefs.getString("salt", "")!!,
            "v" to "1.16.1",
            "c" to "Mupple",
            "f" to "json"
        ) + params).forEach {
            b.appendQueryParameter(it.first, it.second)
        }

        return b.build().toString()
    }

    fun cover(id: String) = if (id.startsWith("content:") || id.startsWith("http")) id else url(
        "getCoverArt",
        "id" to id,
        "size" to "600"
    )

    private val memory =
        java.util.concurrent.ConcurrentHashMap<String, Pair<Long, JSONObject>>()

    /**
     * Reads are kept five minutes in memory; anything that writes empties the cache.
     */
    suspend fun get(method: String, vararg p: Pair<String, String>): JSONObject {

        check(Sources.server) { "Server disabled" }

        if (method in listOf(
                "ping",
                "star",
                "unstar",
                "createPlaylist",
                "updatePlaylist",
                "scrobble"
            )
        ) {
            return fresh(method, *p).also {
                memory.clear()
            }
        }

        val key = url(method, *p)

        memory[key]?.let {
            if (System.currentTimeMillis() - it.first < 300_000) {
                return it.second
            }
        }

        return fresh(method, *p).also {
            memory[key] = System.currentTimeMillis() to it
        }
    }

    suspend fun fresh(
        method: String,
        vararg p: Pair<String, String>
    ): JSONObject = withContext(Dispatchers.IO) {

        val c = URL(url(method, *p)).openConnection() as HttpURLConnection

        c.connectTimeout = 10000
        c.readTimeout = 15000

        val r = JSONObject(
            c.inputStream.bufferedReader().use {
                it.readText()
            }
        ).getJSONObject("subsonic-response")

        check(r.getString("status") == "ok") {
            r.optJSONObject("error")?.optString("message") ?: "Server error"
        }

        r
    }

    suspend fun login(server: String, user: String, password: String) {
        val salt = UUID.randomUUID().toString().take(12)

        val token = MessageDigest.getInstance("MD5")
            .digest((password + salt).toByteArray())
            .joinToString("") {
                "%02x".format(it)
            }

        val address = server.trim().trimEnd('/').let {
            if ("://" in it) it else "https://$it"
        }

        prefs.edit()
            .putString("url", address)
            .putString("user", user.trim())
            .putString("salt", salt)
            .putString("token", token)
            .apply()

        try {
            get("ping")
        } catch (e: Exception) {
            prefs.edit().clear().apply()
            throw e
        }
    }

    private fun JSONObject.album() =
        Album(getString("id"), optString("name"), optString("artist"))

    private fun JSONObject.song() = Song(
        getString("id"),
        optString("title"),
        optString("artist"),
        optString("coverArt"),
        starred = has("starred"),
        track = optInt("track"),
        duration = optInt("duration"),
        year = optInt("year"),
        genre = optString("genre"),
        suffix = optString("suffix"),
        bitDepth = optInt("bitDepth"),
        samplingRate = optInt("samplingRate"),
        channels = optInt("channelCount"),
        bitRate = optInt("bitRate"), albumId = optString("albumId")
    )

    suspend fun albums(type: String) =
        get("getAlbumList2", "type" to type, "size" to "100")
            .getJSONObject("albumList2")
            .list("album")
            .map { it.album() }

    suspend fun songs(albumId: String) =
        if (albumId.startsWith("local:")) {
            local()
                .filter { it.albumId == albumId }
                .map { it.song }
                .sortedBy { it.track }
        } else {
            Store.songs[albumId]?.map { it.song() }
                ?: get("getAlbum", "id" to albumId)
                    .getJSONObject("album")
                    .list("song")
                    .map { it.song() }
        }

    suspend fun search(q: String) =
        get("search3", "query" to q, "songCount" to "50")
            .getJSONObject("searchResult3")
            .list("song")
            .map { it.song() }

    val user get() = prefs.getString("user", "")!!

    fun logout() = prefs.edit().clear().apply()

    private fun JSONObject.tracks(root: String, key: String = "song") =
        getJSONObject(root).list(key).map { it.song() }

    suspend fun playlists() =
        if (!Sources.server) emptyList()
        else get("getPlaylists")
            .getJSONObject("playlists")
            .list("playlist")
            .map {
                Playlist(
                    it.getString("id"),
                    it.optString("name"),
                    it.optString("coverArt"),
                    it.optInt("songCount")
                )
            }

    suspend fun playlist(id: String) =
        get("getPlaylist", "id" to id).tracks("playlist", "entry")

    suspend fun liked() =
        get("getStarred2").tracks("starred2")

    suspend fun random() =
        get("getRandomSongs", "size" to "100").tracks("randomSongs")

    suspend fun genre(g: String) =
        get("getSongsByGenre", "genre" to g, "count" to "100")
            .tracks("songsByGenre")

    suspend fun star(id: String, on: Boolean) {
        get(if (on) "star" else "unstar", "id" to id)
    }

    suspend fun radios() =
        get("getInternetRadioStations")
            .getJSONObject("internetRadioStations")
            .list("internetRadioStation")
            .map {
                Song(
                    it.getString("id"),
                    it.optString("name"),
                    "Live radio",
                    "",
                    it.getString("streamUrl")
                )
            }

    suspend fun serverLyrics(id: String) =
        if (id.startsWith("local:")) {
            emptyList()
        } else {
            // enhanced=true asks for the word timing (cueLine); without it Navidrome only sends lines.
            get("getLyricsBySongId", "id" to id, "enhanced" to "true")
                .optJSONObject("lyricsList")
                ?.list("structuredLyrics")
                .orEmpty()
                .filter { it.optString("kind", "main") == "main" }
                .map(::parseStructured)
        }

    private fun JSONObject.card(): Card {
        val id = getString("id")
        return Card(
            optString("name"),
            optString("artist"),
            optString("coverArt", id),
            false,
            Page(optString("name"), albumId = id) {
                songs(id)
            }
        )
    }

    private suspend fun albumJson(vararg p: Pair<String, String>) =
        get("getAlbumList2", *p, "size" to "500")
            .getJSONObject("albumList2")
            .list("album")

    private suspend fun remoteAlbumCards(type: String) = when {
        type == "alphabeticalByName" && Store.albums.isNotEmpty() ->
            Store.albums.map { it.card() }

        type == "newest" && Store.albums.isNotEmpty() ->
            Store.albums
                .sortedByDescending { it.optString("created") }
                .take(500)
                .map { it.card() }

        else ->
            albumJson("type" to type).map { it.card() }
    }

    suspend fun albumCards(type: String): List<Card> {
        val mine =
            if (type in listOf("newest", "alphabeticalByName", "random")) {
                localCards(local())
            } else {
                emptyList()
            }

        val remote = try {
            if (Sources.server) remoteAlbumCards(type) else emptyList()
        } catch (e: java.io.IOException) {
            if (mine.isEmpty()) throw e else emptyList()
        }

        val all = mine + remote

        return if (type == "alphabeticalByName") {
            all.sortedBy { it.title.lowercase() }
        } else {
            all
        }
    }

    suspend fun starAlbum(id: String, on: Boolean) {
        get(if (on) "star" else "unstar", "albumId" to id)
    }

    /**
     * Albums in the library released in the last [days] days, newest first.
     */
    suspend fun newReleases(days: Long = 90): List<Card> {
        val now = java.time.LocalDate.now()

        return albumJson(
            "type" to "byYear",
            "fromYear" to "${now.year}",
            "toYear" to "${now.year - 1}"
        ).mapNotNull { a ->

            val r = a.optJSONObject("originalReleaseDate")
                ?.takeIf { it.has("month") }
                ?: a.optJSONObject("releaseDate")

            if (r == null || !r.has("month")) {
                return@mapNotNull null
            }

            val date = java.time.LocalDate.of(
                r.getInt("year"),
                r.getInt("month"),
                r.optInt("day", 1)
            )

            if (date < now.minusDays(days) || date > now) {
                null
            } else {
                date to a.card()
            }
        }.sortedByDescending { it.first }
            .map { it.second }
    }

    private suspend fun remoteArtists() =
        if (Store.albums.isNotEmpty()) {
            Store.albums
                .groupBy { it.optString("artist") }
                .toSortedMap(String.CASE_INSENSITIVE_ORDER)
                .map { (name, albums) ->
                    Card(
                        name,
                        "",
                        albums.first().optString("coverArt"),
                        true,
                        Page(name, cards = {
                            albums.map { it.card() }
                        })
                    )
                }
        } else {
            get("getArtists")
                .getJSONObject("artists")
                .list("index")
                .flatMap { it.list("artist") }
                .map { a ->
                    val id = a.getString("id")

                    Card(
                        a.optString("name"),
                        "",
                        a.optString("coverArt", id),
                        true,
                        Page(a.optString("name"), cards = {
                            get("getArtist", "id" to id)
                                .getJSONObject("artist")
                                .list("album")
                                .map { it.card() }
                        })
                    )
                }
        }

    suspend fun artists(): List<Card> {
        val mine = local()
            .groupBy { it.song.artist }
            .map { (name, t) ->
                Card(
                    name,
                    "",
                    t.first().song.cover,
                    true,
                    Page(name, cards = {
                        localCards(t)
                    })
                )
            }

        return (
                mine + if (Sources.server) remoteArtists() else emptyList()
                ).sortedBy { it.title.lowercase() }
    }

    suspend fun artistAlbums(id: String): List<Card> =
        if (id.startsWith("local:ar:")) {
            localCards(
                local().filter {
                    it.song.artist == id.removePrefix("local:ar:")
                }
            )
        } else {
            get("getArtist", "id" to id)
                .getJSONObject("artist")
                .list("album")
                .map { it.card() }
        }

    private suspend fun remoteSongs() =
        if (Store.songs.isNotEmpty()) {
            Store.songs.values.flatten()
                .map { it.song() }
                .sortedBy { it.title.lowercase() }
        } else {
            get(
                "search3",
                "query" to "",
                "songCount" to "2000",
                "albumCount" to "0",
                "artistCount" to "0"
            )
                .getJSONObject("searchResult3")
                .list("song")
                .map { it.song() }
        }

    suspend fun playlistCards(): List<Card> = playlists().map { p ->
        Card(
            p.name,
            "${p.count} songs",
            p.cover,
            false,
            Page(p.name) { playlist(p.id) })
    }

    suspend fun allSongs(): List<Song> =
        (
                local().map { it.song } +
                        if (Sources.server) remoteSongs() else emptyList()
                ).sortedBy { it.title.lowercase() }

    suspend fun song(id: String) =
        if (id.startsWith("local:")) {
            local().firstOrNull { it.song.id == id }?.song
                ?: error("Missing file")
        } else {
            get("getSong", "id" to id)
                .getJSONObject("song")
                .song()
        }

    suspend fun similar(id: String) =
        if (id.startsWith("local:") || !Sources.server) {
            local().map { it.song }.shuffled().take(30)
        } else {
            get("getSimilarSongs2", "id" to id, "count" to "30")
                .getJSONObject("similarSongs2")
                .list("song")
                .map { it.song() }
                .ifEmpty { random() }
        }

    suspend fun createPlaylist(name: String) {
        get("createPlaylist", "name" to name)
    }
}