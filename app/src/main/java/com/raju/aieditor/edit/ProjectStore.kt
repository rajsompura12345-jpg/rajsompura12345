package com.raju.aieditor.edit

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Saves the timeline in the app's private folder so it survives closing the app. */
class ProjectStore(folder: File) {
    private val file = File(folder, "project.json")

    fun load(): Project {
        if (!file.exists()) return Project()
        return runCatching {
            val json = JSONObject(file.readText())
            val array = json.getJSONArray("clips")
            Project(
                clips = (0 until array.length()).map { i ->
                    val c = array.getJSONObject(i)
                    Clip(
                        id = c.getLong("id"),
                        uri = c.getString("uri"),
                        name = c.getString("name"),
                        sourceDurationMs = c.getLong("source"),
                        startMs = c.getLong("start"),
                        endMs = c.getLong("end"),
                        transition = Transition.valueOf(c.optString("transition", "NONE")),
                    )
                },
                ratio = CanvasRatio.valueOf(json.getString("ratio")),
                fill = json.getBoolean("fill"),
                // Everything below is missing in projects saved by version 0.2.
                texts = json.optJSONArray("texts")?.let { list ->
                    (0 until list.length()).map { readText(list.getJSONObject(it)) }
                } ?: emptyList(),
                music = json.optJSONObject("music")?.let { m ->
                    Music(
                        uri = m.getString("uri"),
                        name = m.getString("name"),
                        durationMs = m.getLong("duration"),
                        startMs = m.getLong("start"),
                        volume = m.getDouble("volume").toFloat(),
                    )
                },
                videoVolume = json.optDouble("videoVolume", 1.0).toFloat(),
            )
        }.getOrDefault(Project())
    }

    private inline fun <reified T : Enum<T>> named(name: String, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback

    private fun readText(t: JSONObject): TextLayer {
        val layer = TextLayer(
            id = t.getLong("id"),
            text = t.getString("text"),
            startMs = t.getLong("start"),
            endMs = t.getLong("end"),
            color = t.getInt("color"),
        )
        if (!t.has("style")) return readOldText(t, layer)
        return layer.copy(
            x = t.optDouble("x", 0.0).toFloat(),
            y = t.optDouble("y", 0.0).toFloat(),
            size = t.optDouble("size", DEFAULT_TEXT_SIZE.toDouble()).toFloat(),
            rotation = t.optDouble("rotation", 0.0).toFloat(),
            font = named(t.optString("font"), TextFont.DEFAULT),
            style = named(t.optString("style"), TextStyle.OUTLINE),
            effectColor = t.optInt("effectColor", BLACK),
            animIn = named(t.optString("in"), TextIn.FADE),
            animOut = named(t.optString("out"), TextOut.FADE),
            loop = named(t.optString("loop"), TextLoop.NONE),
        )
    }

    /** Text saved by version 0.3, which had three places, three sizes and one animation. */
    private fun readOldText(t: JSONObject, layer: TextLayer): TextLayer {
        val animation = t.optString("animation", "FADE")
        return layer.copy(
            y = named(t.optString("position"), TextPosition.BOTTOM).y,
            size = when (t.optString("size")) {
                "SMALL" -> 0.05f
                "LARGE" -> 0.11f
                else -> 0.075f
            },
            effectColor = contrastOf(layer.color),
            animIn = named(animation, TextIn.FADE),
            animOut = if (animation == "NONE") TextOut.NONE else TextOut.FADE,
        )
    }

    fun save(project: Project) {
        val clips = JSONArray()
        project.clips.forEach { c ->
            clips.put(
                JSONObject()
                    .put("id", c.id)
                    .put("uri", c.uri)
                    .put("name", c.name)
                    .put("source", c.sourceDurationMs)
                    .put("start", c.startMs)
                    .put("end", c.endMs)
                    .put("transition", c.transition.name)
            )
        }
        val json = JSONObject()
            .put("ratio", project.ratio.name)
            .put("fill", project.fill)
            .put("clips", clips)
            .put("videoVolume", project.videoVolume.toDouble())
        val texts = JSONArray()
        project.texts.forEach { t ->
            texts.put(
                JSONObject()
                    .put("id", t.id)
                    .put("text", t.text)
                    .put("start", t.startMs)
                    .put("end", t.endMs)
                    .put("x", t.x.toDouble())
                    .put("y", t.y.toDouble())
                    .put("size", t.size.toDouble())
                    .put("rotation", t.rotation.toDouble())
                    .put("font", t.font.name)
                    .put("style", t.style.name)
                    .put("color", t.color)
                    .put("effectColor", t.effectColor)
                    .put("in", t.animIn.name)
                    .put("out", t.animOut.name)
                    .put("loop", t.loop.name)
            )
        }
        json.put("texts", texts)
        project.music?.let { m ->
            json.put(
                "music",
                JSONObject()
                    .put("uri", m.uri)
                    .put("name", m.name)
                    .put("duration", m.durationMs)
                    .put("start", m.startMs)
                    .put("volume", m.volume.toDouble())
            )
        }
        // Write to a temporary file first, so a crash cannot leave a half-written project.
        val temp = File(file.path + ".tmp")
        temp.writeText(json.toString())
        temp.renameTo(file)
    }
}
