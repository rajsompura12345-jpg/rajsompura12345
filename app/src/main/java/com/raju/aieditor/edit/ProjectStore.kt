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
                    )
                },
                ratio = CanvasRatio.valueOf(json.getString("ratio")),
                fill = json.getBoolean("fill"),
            )
        }.getOrDefault(Project())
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
            )
        }
        val json = JSONObject()
            .put("ratio", project.ratio.name)
            .put("fill", project.fill)
            .put("clips", clips)
        // Write to a temporary file first, so a crash cannot leave a half-written project.
        val temp = File(file.path + ".tmp")
        temp.writeText(json.toString())
        temp.renameTo(file)
    }
}
