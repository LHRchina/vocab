package com.picwords.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

/** What the system's document picker can tell about a file the user chose. */
object Documents {
    /** The name the picker shows for [uri]; for a plain file, its name. */
    fun displayName(context: Context, uri: Uri): String {
        if (uri.scheme == "file") return uri.lastPathSegment.orEmpty()
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: uri.lastPathSegment.orEmpty()
        } catch (e: RuntimeException) {
            uri.lastPathSegment.orEmpty()
        }
    }

    /** The text of a chosen subtitle or transcript file. UTF-8 unless a byte-order mark says UTF-16. */
    fun readText(context: Context, uri: Uri): String {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return ""
        return when {
            bytes.hasBom(BOM_UTF16_LE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            bytes.hasBom(BOM_UTF16_BE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            bytes.hasBom(BOM_UTF8) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            else -> String(bytes, Charsets.UTF_8)
        }
    }

    private fun ByteArray.hasBom(bom: IntArray): Boolean =
        size >= bom.size && bom.indices.all { this[it] == bom[it].toByte() }

    private val BOM_UTF8 = intArrayOf(0xEF, 0xBB, 0xBF)
    private val BOM_UTF16_LE = intArrayOf(0xFF, 0xFE)
    private val BOM_UTF16_BE = intArrayOf(0xFE, 0xFF)
}
