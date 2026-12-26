package com.subwaylite.au.web

import android.content.Context
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

/**
 * Serves the authentic 26C84 web bundle directly from a single compressed
 * assets/web_bundle.zip archive with fast O(1) random access via ZipFile.
 */
class ZipAssetPathHandler(context: Context) : WebViewAssetLoader.PathHandler {

    private val zipFile: ZipFile

    init {
        val outFile = File(context.cacheDir, "web_bundle_26C84.zip")
        val expectedSize = try {
            context.assets.openFd("web_bundle.zip").length
        } catch (_: Exception) {
            -1L
        }
        if (!outFile.exists() || (expectedSize > 0 && outFile.length() != expectedSize)) {
            context.assets.open("web_bundle.zip").use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output, bufferSize = 65536)
                }
            }
        }
        zipFile = ZipFile(outFile)
    }

    override fun handle(path: String): WebResourceResponse? {
        val cleanPath = path.trimStart('/').ifEmpty { "index.html" }
        val entry = zipFile.getEntry(cleanPath) ?: return null
        return try {
            val bytes = zipFile.getInputStream(entry).use { it.readBytes() }
            val mime = guessMimeType(cleanPath)
            val encoding = if (mime.startsWith("text/") || mime == "application/javascript" || mime == "application/json" || mime == "image/svg+xml") "utf-8" else null
            WebResourceResponse(mime, encoding, ByteArrayInputStream(bytes)).apply {
                responseHeaders = mapOf(
                    "Access-Control-Allow-Origin" to "*",
                    "Cache-Control" to "public, max-age=31536000"
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    fun close() {
        try {
            zipFile.close()
        } catch (_: Exception) {
        }
    }

    private fun guessMimeType(path: String): String {
        val lower = path.lowercase()
        return when {
            lower.endsWith(".html") || lower.endsWith(".htm") -> "text/html"
            lower.endsWith(".js") -> "application/javascript"
            lower.endsWith(".css") -> "text/css"
            lower.endsWith(".json") -> "application/json"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".svg") -> "image/svg+xml"
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".otf") -> "font/otf"
            lower.endsWith(".ttf") -> "font/ttf"
            lower.endsWith(".woff2") -> "font/woff2"
            lower.endsWith(".txt") -> "text/plain"
            else -> "application/octet-stream"
        }
    }
}
