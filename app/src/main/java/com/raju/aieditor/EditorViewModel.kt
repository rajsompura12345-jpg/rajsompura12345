package com.raju.aieditor

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.raju.aieditor.edit.CanvasRatio
import com.raju.aieditor.edit.Clip
import com.raju.aieditor.edit.GALLERY_FOLDER
import com.raju.aieditor.edit.History
import com.raju.aieditor.edit.Project
import com.raju.aieditor.edit.ProjectStore
import com.raju.aieditor.edit.VideoExporter
import com.raju.aieditor.edit.duplicate
import com.raju.aieditor.edit.locate
import com.raju.aieditor.edit.move
import com.raju.aieditor.edit.nextId
import com.raju.aieditor.edit.readClip
import com.raju.aieditor.edit.saveToGallery
import com.raju.aieditor.edit.splitAt
import com.raju.aieditor.edit.totalMs
import com.raju.aieditor.edit.trim
import com.raju.aieditor.edit.without
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface ExportState {
    data object Idle : ExportState
    data class Running(val percent: Int) : ExportState
    data object Saving : ExportState
    data class Done(val message: String, val uri: Uri) : ExportState
    data class Failed(val message: String) : ExportState
}

class EditorViewModel(app: Application) : AndroidViewModel(app) {
    private val store = ProjectStore(app.filesDir)
    private val history = History()
    private val exporter = VideoExporter(app)
    private var progressJob: Job? = null
    private val tempFile = File(app.cacheDir, "export.mp4")

    var project by mutableStateOf(store.load())
        private set

    /** A clip the user tapped. null means "whatever is under the playhead". */
    var selectedId by mutableStateOf<Long?>(null)
    var positionMs by mutableLongStateOf(0L)
    var message by mutableStateOf<String?>(null)
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set
    var export by mutableStateOf<ExportState>(ExportState.Idle)
        private set

    val activeClip: Clip?
        get() {
            val clips = project.clips
            return clips.firstOrNull { it.id == selectedId }
                ?: clips.locate(positionMs)?.let { clips[it.first] }
        }

    fun addVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val context = getApplication<Application>()
        uris.forEach { uri ->
            // Read-only access that survives restarting the app.
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        viewModelScope.launch {
            val read = withContext(Dispatchers.IO) { uris.mapNotNull { readClip(context, it, 0L) } }
            var clips = project.clips
            read.forEach { clips = clips + it.copy(id = clips.nextId()) }
            change(project.copy(clips = clips))
            val failed = uris.size - read.size
            if (failed > 0) message = "$failed file(s) could not be opened as video"
        }
    }

    fun split() {
        val before = project.clips
        val after = before.splitAt(positionMs)
        if (after == before) {
            message = "Move the playhead further inside a clip to split it"
        } else {
            selectedId = null
            change(project.copy(clips = after))
        }
    }

    fun trim(id: Long, startMs: Long, endMs: Long) =
        change(project.copy(clips = project.clips.trim(id, startMs, endMs)))

    fun deleteActive() {
        val id = activeClip?.id ?: return
        selectedId = null
        change(project.copy(clips = project.clips.without(id)))
    }

    fun duplicateActive() {
        val id = activeClip?.id ?: return
        change(project.copy(clips = project.clips.duplicate(id)))
    }

    fun moveActive(by: Int) {
        val id = activeClip?.id ?: return
        selectedId = id
        change(project.copy(clips = project.clips.move(id, by)))
    }

    fun setRatio(ratio: CanvasRatio) = change(project.copy(ratio = ratio))

    fun setFill(fill: Boolean) = change(project.copy(fill = fill))

    fun undo() {
        history.undo(project)?.let { show(it) }
    }

    fun redo() {
        history.redo(project)?.let { show(it) }
    }

    private fun change(next: Project) {
        if (next == project) return
        history.record(project)
        show(next)
    }

    private fun show(next: Project) {
        project = next
        positionMs = positionMs.coerceIn(0L, next.clips.totalMs())
        canUndo = history.canUndo
        canRedo = history.canRedo
        runCatching { store.save(next) }.onFailure { message = "Could not save the project" }
    }

    fun startExport(shortSide: Int) {
        val busy = export is ExportState.Running || export is ExportState.Saving
        if (project.clips.isEmpty() || busy) return
        tempFile.delete()
        export = ExportState.Running(0)
        val portrait = project.ratio.value < 1f
        try {
            exporter.start(
                project, shortSide, tempFile,
                // A portrait video may be stored sideways with a rotation tag,
                // so report the size the way it is actually shown.
                onDone = { width, height ->
                    if (portrait && width > height) finishExport(height, width)
                    else finishExport(width, height)
                },
                onError = { fail(it) },
            )
        } catch (e: Exception) {
            fail(e.message ?: e.javaClass.simpleName)
            return
        }
        progressJob = viewModelScope.launch {
            while (true) {
                delay(400)
                val state = export as? ExportState.Running ?: break
                export = ExportState.Running(exporter.progress() ?: state.percent)
            }
        }
    }

    private fun finishExport(width: Int, height: Int) {
        export = ExportState.Saving
        viewModelScope.launch {
            val name = "Raju_${System.currentTimeMillis()}.mp4"
            val result = withContext(Dispatchers.IO) {
                runCatching { saveToGallery(getApplication<Application>(), tempFile, name) }
            }
            tempFile.delete()
            export = result.fold(
                onSuccess = {
                    ExportState.Done("Saved to $GALLERY_FOLDER/$name (${width}×$height)", it)
                },
                onFailure = { ExportState.Failed("Could not save: ${it.message}") },
            )
        }
    }

    private fun fail(reason: String) {
        tempFile.delete()
        export = ExportState.Failed(reason)
    }

    fun cancelExport() {
        progressJob?.cancel()
        exporter.cancel()
        tempFile.delete()
        export = ExportState.Idle
    }

    fun closeExportResult() {
        export = ExportState.Idle
    }

    override fun onCleared() {
        exporter.cancel()
    }
}
