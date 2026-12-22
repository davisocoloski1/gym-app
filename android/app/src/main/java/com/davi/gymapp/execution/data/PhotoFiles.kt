package com.davi.gymapp.execution.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class PhotoFiles @Inject constructor(@ApplicationContext context: Context) {
    private val root = File(context.noBackupFilesDir, "workout-photos")

    private fun sessionDirectory(sessionId: String): File = File(root, UUID.fromString(sessionId).toString())

    private fun namedFile(sessionId: String, id: String, prefix: String): File =
        File(sessionDirectory(sessionId), "$prefix${UUID.fromString(id)}.jpg")

    fun raw(sessionId: String, id: String): File = namedFile(sessionId, id, "raw-").also { it.parentFile?.mkdirs() }
    fun draft(sessionId: String, id: String): File = namedFile(sessionId, id, "draft-")
    fun confirmed(sessionId: String, id: String): File = namedFile(sessionId, id, "")

    fun prepare(sessionId: String, id: String): Bitmap {
        val raw = raw(sessionId, id)
        val draft = draft(sessionId, id)
        try {
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(raw)) { decoder, info, _ ->
                val size = info.size
                val scale = minOf(1.0, 1280.0 / maxOf(size.width, size.height))
                decoder.setTargetSize((size.width * scale).roundToInt().coerceAtLeast(1), (size.height * scale).roundToInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            for (quality in 90 downTo 30 step 15) {
                draft.outputStream().use { output ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)) throw IOException("JPEG compression failed")
                    output.fd.sync()
                }
                if (draft.length() in 1..MAX_BYTES) return bitmap
            }
            bitmap.recycle()
            throw IOException("JPEG exceeds the configured size")
        } catch (error: Exception) {
            draft.delete()
            throw error
        } finally {
            raw.delete()
        }
    }

    fun confirm(sessionId: String, id: String) {
        val source = draft(sessionId, id)
        val target = confirmed(sessionId, id)
        if (target.isFile && target.length() in 1..MAX_BYTES) return
        if (!source.isFile || source.length() !in 1..MAX_BYTES || !source.renameTo(target)) {
            throw IOException("Photo could not be saved")
        }
    }

    fun discardDraft(sessionId: String, id: String) {
        raw(sessionId, id).delete()
        draft(sessionId, id).delete()
    }

    fun deleteConfirmed(sessionId: String, id: String): Boolean {
        val file = confirmed(sessionId, id)
        return !file.exists() || file.delete()
    }

    fun deleteSession(sessionId: String): Boolean {
        val directory = sessionDirectory(sessionId)
        return !directory.exists() || directory.deleteRecursively()
    }

    fun cleanOrphans(sessions: List<WorkoutSession>, now: Long) {
        val knownSessions = sessions.associateBy { it.id }
        root.listFiles().orEmpty().filter { it.isDirectory }.forEach { directory ->
            val session = knownSessions[directory.name]
            if (session == null) {
                directory.deleteRecursively()
            } else {
                val pending = session.captures.filter { it.status == ValidationStatus.Pending }.map { "${it.proof.id}.jpg" }.toSet()
                directory.listFiles().orEmpty().filter { it.isFile && it.name !in pending }.forEach { file ->
                    val temporary = file.name.startsWith("raw-") || file.name.startsWith("draft-")
                    if (!temporary || now - file.lastModified() > 24 * 60 * 60 * 1000L) file.delete()
                }
            }
        }
    }

    companion object {
        const val MAX_BYTES = 2L * 1024 * 1024
    }
}
