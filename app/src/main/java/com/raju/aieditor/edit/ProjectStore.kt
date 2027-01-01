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

    private fun readText(t: JSONObject) = TextLayer(
        id = t.getLong("id"),
        text = t.getString("text"),
        startMs = t.getLong("start"),
        endMs = t.getLong("end"),
        position = TextPosition.valueOf(t.getString("position")),
        size = TextSize.valueOf(t.getString("size")),
        color = t.getInt("color"),
        animation = TextAnimation.valueOf(t.getString("animation")),
    )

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
                    .put("position", t.position.name)
                    .put("size", t.size.name)
                    .put("color", t.color)
                    .put("animation", t.animation.name)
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
