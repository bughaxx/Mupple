package com.bughaxx.mupple

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import org.w3c.dom.Node
import javax.xml.parsers.DocumentBuilderFactory


/** text keeps its trailing space, so joining the words rebuilds the line. */
data class Word(val start: Long, val end: Long, val text: String)
data class Line(val time: Long, val text: String, val words: List<Word> = emptyList())

private fun millis(t: String) = (t.removeSuffix("s").split(":").fold(0.0) { a, p -> a * 60 + (p.toDoubleOrNull() ?: 0.0) } * 1000).toLong()

private fun lineOf(time: Long, words: List<Word>): Line {
    val w = words.toMutableList()
    if (w.isNotEmpty()) {
        w[0] = w[0].copy(text = w[0].text.trimStart())
        w[w.lastIndex] = w.last().copy(text = w.last().text.trimEnd())
    }
    return Line(time, w.joinToString("") { it.text }, w)
}

/** Handles word-timed lines as they are, or raw TTML / LRC / enhanced LRC left inside a tag. */
fun parse(lines: List<Line>): List<Line> {
    if (lines.any { it.words.isNotEmpty() }) return lines
    val raw = lines.joinToString("\n") { it.text }
    return if ("<tt" in raw) parseTtml(raw) else parseLrc(raw).ifEmpty { lines }
}

private fun parseTtml(raw: String): List<Line> = try {
    val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(raw.trim().byteInputStream())
    val ps = doc.getElementsByTagName("p")
    (0 until ps.length).map { i ->
        val p = ps.item(i) as Element
        val time = millis(p.getAttribute("begin"))
        val words = mutableListOf<Word>()
        val plain = StringBuilder()
        fun space() {
            if (words.isNotEmpty() && !words.last().text.endsWith(" ")) words[words.lastIndex] = words.last().let { it.copy(text = it.text + " ") }
        }
        fun walk(node: Node) {
            val children = node.childNodes
            for (j in 0 until children.length) {
                val c = children.item(j)
                if (c is Element) {
                    val role = c.getAttribute("ttm:role")
                    if (role == "x-translation" || role == "x-roman") continue
                    if (role == "x-bg") space()
                    val timedLeaf = c.hasAttribute("begin") && c.getElementsByTagName("span").length == 0
                    if (timedLeaf) {
                        plain.append(c.textContent)
                        words += Word(millis(c.getAttribute("begin")), millis(c.getAttribute("end")), c.textContent)
                    } else walk(c)
                } else if (c.nodeType == Node.TEXT_NODE) {
                    plain.append(c.nodeValue)
                    if (c.nodeValue.isBlank()) space()
                }
            }
        }
        walk(p)
        if (words.isEmpty()) Line(time, plain.toString().trim()) else lineOf(time, words)
    }
} catch (e: Exception) {
    emptyList()
}

private val lrcLine = Regex("""^\[(\d+:\d+(?:\.\d+)?)](.*)""")
private val wordTag = Regex("""<(\d+:\d+(?:\.\d+)?)>([^<]*)""")

private fun parseLrc(raw: String): List<Line> {
    val timed = raw.lines().mapNotNull { lrcLine.find(it.trim()) }.map { millis(it.groupValues[1]) to it.groupValues[2] }
    return timed.mapIndexed { i, (time, body) ->
        val tags = wordTag.findAll(body).toList()
        if (tags.isEmpty()) return@mapIndexed Line(time, body.trim())
        val words = tags.mapIndexedNotNull { j, tag ->
            val start = millis(tag.groupValues[1])
            val text = tag.groupValues[2]
            if (text.isBlank()) return@mapIndexedNotNull null
            // A word ends at the next tag; the last one may have none.
            val end = tags.getOrNull(j + 1)?.let { millis(it.groupValues[1]) }
                ?: minOf(timed.getOrNull(i + 1)?.first ?: Long.MAX_VALUE, start + 1500)
            Word(start, end, text)
        }
        lineOf(time, words)
    }
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

/** One entry of `structuredLyrics` from getLyricsBySongId?enhanced=true. */
fun parseStructured(lyrics: JSONObject): List<Line> {
    val synced = lyrics.optBoolean("synced")
    // A positive offset means the lyrics show sooner.
    val offset = lyrics.optLong("offset", 0)
    val cueLines = lyrics.optJSONArray("cueLine").objects().groupBy { it.getInt("index") }
    return lyrics.optJSONArray("line").objects().mapIndexed { index, line ->
        val time = if (synced) line.optLong("start") - offset else -1L
        val words = cueLines[index].orEmpty().flatMap { cueLine ->
            val bytes = cueLine.getString("value").toByteArray()
            val cues = cueLine.optJSONArray("cue").objects().filter { it.getString("value").isNotBlank() }
            cues.mapIndexed { i, cue ->
                // Slice up to the next word so spaces and punctuation are kept. Offsets count UTF-8 bytes.
                val from = if (i == 0) 0 else cue.getInt("byteStart")
                val to = cues.getOrNull(i + 1)?.getInt("byteStart") ?: bytes.size
                val start = cue.getLong("start")
                val end = if (cue.has("end")) cue.getLong("end")
                else cues.getOrNull(i + 1)?.getLong("start") ?: cueLine.optLong("end", start + 500)
                val text = String(bytes, from, to - from) + if (i == cues.lastIndex) " " else ""
                Word(start - offset, end - offset, text)
            }
        }
        if (words.isEmpty()) Line(time, line.optString("value")) else lineOf(time, words)
    }
}

/** Your own files first (through Navidrome), LRCLIB only when there is nothing. */
suspend fun lyrics(api: Navidrome, id: String, title: String, artist: String): List<Line> {
    val own = api.serverLyrics(id).map(::parse).filter { it.isNotEmpty() }
    // Word timing wins over line timing, which wins over plain text.
    (own.firstOrNull { l -> l.any { it.words.isNotEmpty() } }
        ?: own.firstOrNull { l -> l.any { it.time >= 0 } }
        ?: own.firstOrNull())?.let { return it }
    if (!Settings.onlineLyrics) return emptyList()
    return withContext(Dispatchers.IO) {
        try {
            val url = Uri.parse("https://lrclib.net/api/get").buildUpon().appendQueryParameter("track_name", title).appendQueryParameter("artist_name", artist).build()
            val json = JSONObject(java.net.URL(url.toString()).readText())
            val text = if (json.isNull("syncedLyrics")) json.optString("plainLyrics") else json.getString("syncedLyrics")
            parse(text.lines().map { Line(-1, it) })
        } catch (e: java.io.IOException) {
            emptyList()
        } catch (e: org.json.JSONException) {
            emptyList()
        }
    }
}