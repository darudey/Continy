package com.example.isolation

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.Locale

enum class WebDownloadKind {
    HTTPS,
    BLOB,
    DATA,
    UNSUPPORTED
}

data class WebDownloadRequest(
    val profileId: ProfileId,
    val url: String,
    val userAgent: String,
    val contentDisposition: String?,
    val mimeType: String,
    val fileName: String,
    val kind: WebDownloadKind
)

data class ParsedDataPayload(
    val mimeType: String,
    val bytes: ByteArray
)

data class PendingSafDownload(
    val fileName: String,
    val mimeType: String,
    val httpsUrl: String? = null,
    val cookieHeader: String? = null,
    val userAgent: String? = null,
    val inlineBytes: ByteArray? = null
)

/**
 * Pure deterministic WebView download classification, filename sanitization, and data-URI decoding
 * (100% JVM unit-testable, zero Android framework dependency except Base64 fallback).
 */
object WebDownloadPolicy {

    const val MAX_INLINE_DOWNLOAD_BYTES = 25 * 1024 * 1024 // 25 MB safety cap for blob/data URIs
    private const val MAX_FILENAME_LENGTH = 120

    private val mimeToExt = mapOf(
        "application/pdf" to "pdf",
        "text/csv" to "csv",
        "text/plain" to "txt",
        "text/markdown" to "md",
        "text/html" to "html",
        "application/json" to "json",
        "application/xml" to "xml",
        "text/xml" to "xml",
        "application/zip" to "zip",
        "image/png" to "png",
        "image/jpeg" to "jpg",
        "image/webp" to "webp",
        "image/gif" to "gif",
        "image/svg+xml" to "svg",
        "audio/mpeg" to "mp3",
        "audio/wav" to "wav",
        "video/mp4" to "mp4",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "pptx",
        "text/x-python" to "py",
        "application/javascript" to "js",
        "text/javascript" to "js"
    )

    fun classifyScheme(url: String?): WebDownloadKind {
        val clean = url?.trim().orEmpty()
        val lower = clean.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("https://") -> WebDownloadKind.HTTPS
            lower.startsWith("blob:") -> WebDownloadKind.BLOB
            lower.startsWith("data:") -> WebDownloadKind.DATA
            else -> WebDownloadKind.UNSUPPORTED
        }
    }

    fun normalizeMimeType(mimeType: String?): String {
        val clean = mimeType?.substringBefore(";")?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return clean.ifBlank { "application/octet-stream" }
    }

    fun extensionForMimeType(mimeType: String?): String {
        val norm = normalizeMimeType(mimeType)
        return mimeToExt[norm] ?: ""
    }

    fun extractFileNameFromDisposition(contentDisposition: String?): String? {
        if (contentDisposition.isNullOrBlank()) return null

        // RFC 5987: filename*=UTF-8''encoded%20name.pdf
        val rfc5987 = Regex("filename\\*\\s*=\\s*(?:UTF-8|utf-8)?''([^;\\r\\n]+)")
            .find(contentDisposition)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
            ?.trim('"', '\'')
        if (!rfc5987.isNullOrBlank()) {
            val decoded = runCatching { URLDecoder.decode(rfc5987, "UTF-8") }.getOrDefault(rfc5987)
            if (decoded.isNotBlank()) return decoded
        }

        // Standard: filename="report.csv" or filename=report.csv
        val quoted = Regex("filename\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
            .find(contentDisposition)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
        if (!quoted.isNullOrBlank()) return quoted

        val unquoted = Regex("filename\\s*=\\s*([^;\\r\\n]+)", RegexOption.IGNORE_CASE)
            .find(contentDisposition)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
            ?.trim('"', '\'')
        return unquoted?.takeIf { it.isNotBlank() }
    }

    fun resolveFileName(
        url: String,
        contentDisposition: String?,
        mimeType: String?
    ): String {
        val fallbackExt = extensionForMimeType(mimeType)
        val fromDisposition = extractFileNameFromDisposition(contentDisposition)
        if (!fromDisposition.isNullOrBlank()) {
            return sanitizeFileName(fromDisposition, fallbackExt)
        }

        if (classifyScheme(url) == WebDownloadKind.HTTPS) {
            val withoutQuery = url.substringBefore("?").substringBefore("#")
            val lastSegment = withoutQuery.substringAfterLast("/", "").trim()
            if (lastSegment.isNotBlank() && lastSegment.contains(".")) {
                val decoded = runCatching { URLDecoder.decode(lastSegment, "UTF-8") }.getOrDefault(lastSegment)
                return sanitizeFileName(decoded, fallbackExt)
            }
        }

        val defaultBase = "dualbridge_file_${System.currentTimeMillis() / 1000L}"
        return if (fallbackExt.isNotBlank()) "$defaultBase.$fallbackExt" else "$defaultBase.bin"
    }

    fun sanitizeFileName(raw: String, fallbackExt: String = ""): String {
        // Take only the terminal path component to prevent directory traversal
        val leaf = raw
            .replace('\\', '/')
            .substringAfterLast('/')
            .replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
            .replace(Regex("[:*?\"<>|]"), "_")
            .trim()
            .trimStart('.')
            .trim()

        var clean = leaf.ifBlank { "dualbridge_file" }
        if (!clean.contains('.') && fallbackExt.isNotBlank()) {
            clean = "$clean.$fallbackExt"
        }

        if (clean.length > MAX_FILENAME_LENGTH) {
            val dotIdx = clean.lastIndexOf('.')
            clean = if (dotIdx in 1 until clean.length - 1 && (clean.length - dotIdx) <= 12) {
                val ext = clean.substring(dotIdx)
                clean.substring(0, MAX_FILENAME_LENGTH - ext.length) + ext
            } else {
                clean.take(MAX_FILENAME_LENGTH)
            }
        }
        return clean
    }

    fun parseDataUrl(
        dataUrl: String,
        maxBytes: Int = MAX_INLINE_DOWNLOAD_BYTES,
        base64Decoder: (String) -> ByteArray = { encoded ->
            Base64.decode(encoded, Base64.DEFAULT)
        }
    ): ParsedDataPayload? {
        if (!dataUrl.startsWith("data:", ignoreCase = true)) return null
        val commaIndex = dataUrl.indexOf(',')
        if (commaIndex < 5) return null

        val header = dataUrl.substring(5, commaIndex)
        val payload = dataUrl.substring(commaIndex + 1)
        val headerParts = header.split(";").map { it.trim() }.filter { it.isNotEmpty() }
        val isBase64 = headerParts.any { it.equals("base64", ignoreCase = true) }
        val mimeType = headerParts
            .firstOrNull { it.contains("/") && !it.equals("base64", ignoreCase = true) }
            ?.lowercase(Locale.ROOT)
            ?: "application/octet-stream"

        return runCatching {
            if (isBase64) {
                // Estimate decoded size before allocating to prevent OOM on oversized payloads
                val estimatedBytes = (payload.length.toLong() * 3L) / 4L
                if (estimatedBytes > maxBytes.toLong()) return null
                val bytes = base64Decoder(payload)
                if (bytes.size > maxBytes) return null
                ParsedDataPayload(mimeType = mimeType, bytes = bytes)
            } else {
                if (payload.length > maxBytes) return null
                val decoded = URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
                if (decoded.size > maxBytes) return null
                ParsedDataPayload(mimeType = mimeType, bytes = decoded)
            }
        }.getOrNull()
    }
}

/**
 * Play-Policy compliant zero-permission file saver:
 * - Android 10+ (API 29+): uses DownloadManager / MediaStore.Downloads directly with zero storage permissions.
 * - Android 7–9 (API 24–28): streams into a user-chosen Storage Access Framework (CreateDocument) Uri.
 */
object WebDownloadSaver {

    fun canSaveDirectlyToDownloads(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    fun enqueueHttpsDownloadDirect(
        context: Context,
        request: WebDownloadRequest,
        cookieHeader: String?
    ): Result<String> = runCatching {
        require(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "Direct DownloadManager public destination requires Android 10+"
        }
        require(request.url.startsWith("https://", ignoreCase = true)) {
            "Only HTTPS downloads are allowed"
        }
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: throw IOException("DownloadManager unavailable")

        val dmRequest = DownloadManager.Request(Uri.parse(request.url)).apply {
            setTitle(request.fileName)
            setDescription("Downloaded from ${request.profileId.label}")
            setMimeType(request.mimeType)
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, request.fileName)
            if (request.userAgent.isNotBlank()) {
                addRequestHeader("User-Agent", request.userAgent)
            }
            if (!cookieHeader.isNullOrBlank()) {
                addRequestHeader("Cookie", cookieHeader)
            }
        }
        dm.enqueue(dmRequest)
        "Downloading ${request.fileName}..."
    }

    suspend fun saveBytesToDownloadsDirect(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                throw IllegalStateException("MediaStore.Downloads requires Android 10+")
            }
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Could not create entry in Downloads")
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: throw IOException("Could not open Downloads output stream")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(itemUri, doneValues, null, null)
            } catch (e: Exception) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw e
            }
            "Saved $fileName to Downloads"
        }
    }

    suspend fun writeBytesToSafUri(
        context: Context,
        targetUri: Uri,
        fileName: String,
        bytes: ByteArray
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: throw IOException("Unable to write to chosen location")
            "Saved $fileName"
        }
    }

    suspend fun downloadHttpsToSafUri(
        context: Context,
        targetUri: Uri,
        pending: PendingSafDownload
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val urlStr = pending.httpsUrl ?: throw IOException("Missing download URL")
            require(urlStr.startsWith("https://", ignoreCase = true)) { "Only HTTPS downloads allowed" }

            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                if (!pending.userAgent.isNullOrBlank()) {
                    setRequestProperty("User-Agent", pending.userAgent)
                }
                if (!pending.cookieHeader.isNullOrBlank()) {
                    setRequestProperty("Cookie", pending.cookieHeader)
                }
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IOException("Download failed (HTTP $code)")
                }
                conn.inputStream.use { input ->
                    context.contentResolver.openOutputStream(targetUri)?.use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    } ?: throw IOException("Unable to open destination file")
                }
            } finally {
                conn.disconnect()
            }
            "Saved ${pending.fileName}"
        }
    }
}
