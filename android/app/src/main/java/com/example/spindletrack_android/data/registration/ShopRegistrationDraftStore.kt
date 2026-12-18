package com.example.spindletrack_android.data.registration

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.InputStream

class SharedPrefsShopRegistrationDraftStore(context: Context) : ShopRegistrationDraftStore {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun read(): ShopRegistrationDraft? =
        ShopRegistrationDraftCodec.decode(prefs.getString(DRAFT_KEY, null))

    override fun write(form: ShopRegistrationForm) {
        runCatching {
            prefs.edit()
                .putString(DRAFT_KEY, ShopRegistrationDraftCodec.encode(form))
                .apply()
        }
    }

    override fun clear() {
        runCatching {
            prefs.edit().remove(DRAFT_KEY).apply()
        }
    }

    companion object {
        const val PREFS_NAME = "spindletrack_shop_registration"
        const val DRAFT_KEY = "spindletrack.shopRegistrationDraft.v2"
    }
}

object DocumentPickerReader {
    fun read(context: Context, uri: Uri, maxBytes: Long = ShopRegistrationRules.FILE_LIMIT): PickedRegistrationFile? {
        val resolver = context.contentResolver
        var queryName: String? = null
        var querySize: Long? = null
        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                        queryName = cursor.getString(nameIndex)
                    }
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        val value = cursor.getLong(sizeIndex)
                        if (value >= 0) querySize = value
                    }
                }
            }
        }
        val mimeType = runCatching { resolver.getType(uri) }.getOrNull()
        val name = queryName?.takeIf { it.isNotBlank() } ?: fallbackName(mimeType, uri)
        val knownSize = querySize
        if (knownSize != null && knownSize > maxBytes) {
            return PickedRegistrationFile(name, mimeType, knownSize, ByteArray(0))
        }
        val bytes = runCatching {
            resolver.openInputStream(uri)?.use { input -> readLimited(input, maxBytes + 1) }
        }.getOrNull() ?: return null
        return PickedRegistrationFile(name, mimeType, bytes.size.toLong(), bytes)
    }

    private fun fallbackName(mimeType: String?, uri: Uri): String {
        val extension = when (mimeType) {
            "image/jpeg" -> ".jpg"
            "image/png" -> ".png"
            "application/pdf" -> ".pdf"
            else -> ""
        }
        val raw = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        return raw ?: "document$extension"
    }

    private fun readLimited(input: InputStream, limit: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0L
        while (total < limit) {
            val remaining = (limit - total).coerceAtMost(buffer.size.toLong()).toInt()
            val read = input.read(buffer, 0, remaining)
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray()
    }
}
