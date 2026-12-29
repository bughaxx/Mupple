package com.bughaxx.mupple

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ln
import kotlin.random.Random

private val served = LinkedHashSet<String>()

private fun JSONObject.genreSet(): Set<String> {
    val many = list("genres").map { it.optString("name") }
    return (many + optString("genre")).map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
}

private fun JSONObject.moodSet(): Set<String> = optJSONArray("moods")?.let { a -> List(a.length()) { a.optString(it).lowercase() }.toSet() }.orEmpty()

private fun JSONObject.toSong() = Song(getString("id"), optString("title"), optString("artist"), optString("coverArt"), starred = has("starred"),
    track = optInt("track"), duration = optInt("duration"), year = optInt("year"), genre = optString("genre"), suffix = optString("suffix"))

suspend fun Navidrome.smartQueue(seeds: List<String>, exclude: Set<String> = emptySet(), count: Int = 10): List<Song> = withContext(Dispatchers.Default) {
    val last = seeds.lastOrNull() ?: return@withContext emptyList()
    served += seeds
    val pool = Store.songs.values.flatten()
    val byId = pool.associateBy { it.optString("id") }
    val context = seeds.mapNotNull { byId[it] }.takeLast(5)
    val server = if (Sources.server && !last.startsWith("local:")) runCatching {
        get("getSimilarSongs2", "id" to last, "count" to "50").getJSONObject("similarSongs2").list("song")
    }.getOrDefault(emptyList()) else emptyList()
    if (context.isEmpty()) {
        val fallback = server.map { it.toSong() }.ifEmpty {
            if (Sources.server && !last.startsWith("local:")) runCatching { random() }.getOrDefault(emptyList()) else local().map { it.song }.shuffled()
        }
        return@withContext fallback.filter { it.id !in exclude }.take(count)
    }
    val genres = HashMap<String, Double>()
    context.forEachIndexed { i, s -> s.genreSet().forEach { genres.merge(it, (i + 1.0), Double::plus) } }
    val top = genres.values.maxOrNull() ?: 1.0
    val artists = context.map { it.optString("artist") }.toSet()
    val moods = context.flatMap { it.moodSet() }.toSet()
    val years = context.map { it.optInt("year") }.filter { it > 0 }
    val year = if (years.isEmpty()) 0 else years.average().toInt()
    val bpm = context.last().optInt("bpm")
    val close = server.map { it.optString("id") }.toSet()
    val ranked = pool.asSequence()
        .filter { it.optString("id") !in exclude && it.optString("id") !in seeds && it.optString("id") !in QueueState.hidden }
        .map { s ->
            val genre = s.genreSet().maxOfOrNull { (genres[it] ?: 0.0) / top } ?: 0.0
            var score = genre * 6 + Random.nextDouble() * 1.5
            if (s.optString("id") in close) score += 5
            if (s.optString("artist") in artists) score += 1.5
            if (s.moodSet().any { it in moods }) score += 2
            if (year > 0 && s.optInt("year") > 0) score += maxOf(0.0, 1 - abs(s.optInt("year") - year) / 15.0) * 2
            if (bpm > 0 && s.optInt("bpm") > 0) score += maxOf(0.0, 1 - abs(s.optInt("bpm") - bpm) / 30.0)
            if (s.has("starred")) score += .5
            score += minOf(1.0, ln(1.0 + s.optInt("playCount")) / 4)
            if (s.optString("id") in served) score -= 5
            s to score
        }.sortedByDescending { it.second }.map { it.first }.take(200).toList()
    val picked = mutableListOf<JSONObject>()
    val used = HashMap<String, Int>()
    for (s in ranked) {
        val artist = s.optString("artist")
        if ((used[artist] ?: 0) >= 2 || picked.lastOrNull()?.optString("artist") == artist) continue
        picked += s
        used.merge(artist, 1, Int::plus)
        if (picked.size == count) break
    }
    served += picked.map { it.optString("id") }
    while (served.size > 300) served.remove(served.first())
    picked.map { it.toSong() }
}

fun Navidrome.albumCard(a: JSONObject): Card {
    val id = a.getString("id")
    return Card(a.optString("name"), a.optString("artist"), a.optString("coverArt", id), false, Page(a.optString("name"), albumId = id) { songs(id) })
}

class Taste(albums: List<JSONObject>) {
    private val genres = HashMap<String, Double>()
    private val artists = HashMap<String, Double>()

    init {
        albums.forEach { a ->
            val weight = ln(1.0 + a.optInt("playCount")) + if (a.has("starred")) 3.0 else 0.0
            if (weight > 0) {
                a.genreSet().forEach { genres.merge(it, weight, Double::plus) }
                artists.merge(a.optString("artist"), weight, Double::plus)
            }
        }
    }

    fun score(a: JSONObject): Double {
        val genre = a.genreSet().maxOfOrNull { (genres[it] ?: 0.0) / (genres.values.maxOrNull() ?: 1.0) } ?: 0.0
        val artist = (artists[a.optString("artist")] ?: 0.0) / (artists.values.maxOrNull() ?: 1.0)
        return genre * 2 + artist
    }

    fun pick(from: List<JSONObject>, avoid: Set<String>, count: Int = 15): List<JSONObject> {
        val seen = HashSet<String>()
        return from.filter { it.optString("id") !in avoid }
            .map { it to score(it) + Random.nextDouble() * 2.5 }
            .sortedByDescending { it.second }.map { it.first }
            .filter { seen.add(it.optString("artist")) }.take(count)
    }
}

fun sharesGenre(a: JSONObject, b: JSONObject) = a.genreSet().any { it in b.genreSet() }