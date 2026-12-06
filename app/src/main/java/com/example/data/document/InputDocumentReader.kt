package com.example.data.document

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.util.Xml
import com.example.domain.model.AttachedSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class PreparedAiPayload(
    val images: List<Bitmap>,
    val pdfParts: List<Pair<String, ByteArray>>,
    val extractedText: String
)

object InputDocumentReader {

    private const val TAG = "InputDocReader"
    private const val MAX_IMAGE_DIM = 1600
    private const val MAX_PDF_BYTES = 16 * 1024 * 1024

    /**
     * Safely inspects a picked [Uri] and copies its content into app-private cache
     * immediately so temporary SAF/PhotoPicker grants never expire or throw SecurityException later.
     */
    suspend fun importPickedUri(context: Context, uri: Uri): AttachedSource? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            try {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
                // PhotoPicker and transient URIs may not support persistable permissions; safe to ignore.
            }

            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "tai_lieu"
            try {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to query display name for $uri", e)
            }

            val mime = try {
                resolver.getType(uri) ?: guessMimeFromName(displayName)
            } catch (_: Exception) {
                guessMimeFromName(displayName)
            }

            val isImg = mime.startsWith("image/", ignoreCase = true) ||
                displayName.endsWith(".jpg", true) ||
                displayName.endsWith(".jpeg", true) ||
                displayName.endsWith(".png", true) ||
                displayName.endsWith(".webp", true)

            // Copy to local cache file so Coil & AI reader always have reliable File/Uri access
            val importDir = File(context.cacheDir, "imports").apply { mkdirs() }
            val safeFileName = "${UUID.randomUUID()}_${displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
            val localFile = File(importDir, safeFileName)

            val copied = try {
                resolver.openInputStream(uri)?.use { input ->
                    localFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                    true
                } ?: false
            } catch (t: Throwable) {
                localFile.delete()
                throw t
            }

            if (!copied || !localFile.exists() || localFile.length() == 0L) {
                localFile.delete()
                return@withContext null
            }

            AttachedSource(
                uriString = Uri.fromFile(localFile).toString(),
                displayName = displayName,
                mimeType = mime,
                isImage = isImg
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to import URI: $uri", t)
            null
        }
    }

    suspend fun preparePayloads(
        context: Context,
        sources: List<AttachedSource>
    ): PreparedAiPayload = withContext(Dispatchers.IO) {
        val bitmaps = mutableListOf<Bitmap>()
        val pdfs = mutableListOf<Pair<String, ByteArray>>()
        val textBuilder = StringBuilder()

        for (src in sources) {
            try {
                val uri = Uri.parse(src.uriString)
                if (src.isImage) {
                    decodeScaledBitmap(context, uri)?.let { bitmaps.add(it) }
                } else if (src.mimeType.contains("pdf", ignoreCase = true) ||
                    src.displayName.endsWith(".pdf", ignoreCase = true)
                ) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val bytes = stream.readBytes()
                        if (bytes.size <= MAX_PDF_BYTES) {
                            pdfs.add(src.displayName to bytes)
                        } else {
                            throw IllegalArgumentException(
                                "Tệp PDF '${src.displayName}' vượt quá dung lượng cho phép (16MB)."
                            )
                        }
                    }
                } else if (src.displayName.endsWith(".docx", ignoreCase = true) ||
                    src.mimeType.contains("wordprocessingml", ignoreCase = true)
                ) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val docxText = extractTextFromDocx(stream)
                        if (docxText.isNotBlank()) {
                            textBuilder.appendLine("--- NỘI DUNG TỆP: ${src.displayName} ---")
                            textBuilder.appendLine(docxText)
                        }
                    }
                } else {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val txt = stream.bufferedReader(Charsets.UTF_8).readText()
                        if (txt.isNotBlank()) {
                            textBuilder.appendLine("--- NỘI DUNG TỆP: ${src.displayName} ---")
                            textBuilder.appendLine(txt)
                        }
                    }
                }
            } catch (e: IllegalArgumentException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Failed reading attachment ${src.displayName}", t)
                throw IllegalStateException(
                    "Không thể đọc tệp '${src.displayName}': ${t.localizedMessage ?: "Tệp hỏng hoặc quá lớn"}",
                    t
                )
            }
        }

        PreparedAiPayload(
            images = bitmaps,
            pdfParts = pdfs,
            extractedText = textBuilder.toString().trim()
        )
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val maxSide = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxSide / sampleSize > MAX_IMAGE_DIM * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val rotated = rotateIfNeeded(context, uri, raw)
        val longest = max(rotated.width, rotated.height)
        val scaled = if (longest > MAX_IMAGE_DIM) {
            val ratio = MAX_IMAGE_DIM.toFloat() / longest.toFloat()
            val w = (rotated.width * ratio).roundToInt().coerceAtLeast(1)
            val h = (rotated.height * ratio).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(rotated, w, h, true).also {
                if (it !== rotated) rotated.recycle()
            }
        } else {
            rotated
        }

        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 88, baos)
        val bytes = baos.toByteArray()
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size).also {
            scaled.recycle()
        }
    }

    private fun rotateIfNeeded(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap

        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }

    fun extractTextFromDocx(inputStream: InputStream): String {
        val sb = StringBuilder()
        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val parser = Xml.newPullParser()
                    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                    parser.setInput(zip, "UTF-8")

                    var eventType = parser.eventType
                    var inTableCell = false
                    while (eventType != XmlPullParser.END_DOCUMENT) {
                        val tag = parser.name
                        when (eventType) {
                            XmlPullParser.START_TAG -> {
                                if (tag == "w:tc") inTableCell = true
                                if (tag == "w:tab") sb.append("\t")
                                if (tag == "w:br") sb.append("\n")
                            }
                            XmlPullParser.TEXT -> {
                                sb.append(parser.text)
                            }
                            XmlPullParser.END_TAG -> {
                                when (tag) {
                                    "w:p" -> if (!inTableCell) sb.append("\n") else sb.append(" ")
                                    "w:tc" -> {
                                        inTableCell = false
                                        sb.append(" | ")
                                    }
                                    "w:tr" -> sb.append("\n")
                                }
                            }
                        }
                        eventType = parser.next()
                    }
                    break
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return sb.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun guessMimeFromName(name: String): String = when {
        name.endsWith(".pdf", true) -> "application/pdf"
        name.endsWith(".docx", true) -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        name.endsWith(".txt", true) -> "text/plain"
        name.endsWith(".png", true) -> "image/png"
        name.endsWith(".jpg", true) || name.endsWith(".jpeg", true) -> "image/jpeg"
        else -> "application/octet-stream"
    }
}
