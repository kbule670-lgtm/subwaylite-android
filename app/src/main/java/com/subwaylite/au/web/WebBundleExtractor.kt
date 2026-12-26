package com.subwaylite.au.web

import android.content.Context
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/**
 * Extracts assets/web_bundle.zip once into internal storage (filesDir/web_26C84_v4)
 * so AndroidX WebViewAssetLoader.InternalStoragePathHandler can serve every HTML/JS/CSS/IMG/Font
 * file with full thread safety across Chromium's concurrent IO threads.
 */
object WebBundleExtractor {
    private const val BUNDLE_VERSION = "26C84_v4"

    fun ensureExtracted(context: Context): File {
        val targetDir = File(context.filesDir, "web_$BUNDLE_VERSION")
        val marker = File(targetDir, ".extracted_ok")
        if (marker.exists() && File(targetDir, "index.html").exists() && File(targetDir, "vue.global.prod.js").exists()) {
            return targetDir
        }

        if (targetDir.exists()) {
            targetDir.deleteRecursively()
        }
        targetDir.mkdirs()

        val canonicalRoot = targetDir.canonicalPath + File.separator
        val buffer = ByteArray(65536)

        context.assets.open("web_bundle.zip").use { raw ->
            ZipInputStream(BufferedInputStream(raw, 65536)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(targetDir, entry.name)
                    if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                        throw SecurityException("Invalid zip entry: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            var count = zis.read(buffer)
                            while (count != -1) {
                                fos.write(buffer, 0, count)
                                count = zis.read(buffer)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        marker.writeText(BUNDLE_VERSION)
        return targetDir
    }
}
