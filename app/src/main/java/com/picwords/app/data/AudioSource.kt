package com.picwords.app.data

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import androidx.core.net.toUri
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** Opens the audio files an episode refers to: "asset://" inside the app, "file://" in app storage. */
object AudioSource {
    /** A descriptor for [source], for MediaPlayer and MediaMetadataRetriever; close it after use. */
    fun open(context: Context, source: String): AssetFileDescriptor = when {
        source.startsWith(StudyRepository.ASSET_SCHEME) ->
            context.assets.openFd(source.removePrefix(StudyRepository.ASSET_SCHEME))
        source.startsWith("file://") -> {
            val file = File(source.toUri().path ?: throw FileNotFoundException(source))
            AssetFileDescriptor(
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY),
                0,
                AssetFileDescriptor.UNKNOWN_LENGTH,
            )
        }
        else -> throw FileNotFoundException("unsupported audio source: $source")
    }

    /**
     * Length of the audio in milliseconds, or 0 when it cannot be read. A "content://" URI, as a
     * document picker returns, is read directly; it tells whether picked audio is playable.
     */
    fun durationMs(context: Context, source: String): Long {
        val retriever = MediaMetadataRetriever()
        try {
            if (source.startsWith("content://")) {
                retriever.setDataSource(context, source.toUri())
            } else {
                open(context, source).use { fd ->
                    retriever.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                }
            }
            return retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: IOException) {
            return 0L
        } catch (e: RuntimeException) {
            // The retriever throws these for a file it cannot decode.
            return 0L
        } finally {
            retriever.release()
        }
    }
}
