package com.picwords.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Copies pictures into app storage at a size the card actually displays. */
object ImageStore {
    private const val MAX_EDGE_PX = 1024
    private const val JPEG_QUALITY = 88

    /** Returns a `file://` URI for the stored copy of a picture the user picked. */
    suspend fun import(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        store(context, bounds.outWidth, bounds.outHeight) { sample ->
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options(sample)) }
        }
    }

    /** Stores an in-memory image, for pictures that arrive as bytes such as a generated illustration. */
    suspend fun importBytes(context: Context, bytes: ByteArray): String = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        store(context, bounds.outWidth, bounds.outHeight) { sample ->
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options(sample))
        }
    }

    /** Deletes a stored picture; bundled illustrations are left alone. */
    fun deleteStored(context: Context, illustration: String) {
        if (!illustration.startsWith("file://")) return
        runCatching { File(illustration.toUri().path!!).delete() }
    }

    private fun options(sample: Int) = BitmapFactory.Options().apply { inSampleSize = sample }

    private fun store(context: Context, width: Int, height: Int, decode: (sampleSize: Int) -> Bitmap?): String {
        var sample = 1
        while (maxOf(width, height) / (sample * 2) >= MAX_EDGE_PX) sample *= 2
        val decoded = decode(sample) ?: throw IllegalStateException("cannot decode image")

        val ratio = MAX_EDGE_PX.toFloat() / maxOf(decoded.width, decoded.height)
        val sized = if (ratio < 1f) {
            decoded.scale((decoded.width * ratio).toInt(), (decoded.height * ratio).toInt(), filter = true)
        } else {
            decoded
        }
        // JPEG has no alpha channel, so transparent areas become white.
        val flat = createBitmap(sized.width, sized.height)
        Canvas(flat).apply {
            drawColor(android.graphics.Color.WHITE)
            drawBitmap(sized, 0f, 0f, null)
        }

        val dir = StudyRepository.imagesDir(context).apply { mkdirs() }
        val target = File(dir, "img-${System.currentTimeMillis()}.jpg")
        target.outputStream().use { flat.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        return target.toUri().toString()
    }
}
