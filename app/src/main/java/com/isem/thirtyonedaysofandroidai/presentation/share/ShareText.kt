package com.isem.thirtyonedaysofandroidai.presentation.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Saves [text] as `cacheDir/<folder>/<fileName>` and opens the share sheet with it as a file of
 * type [mimeType]. [folder] must be a `cache-path` in res/xml/file_paths.xml.
 */
suspend fun shareTextFile(
    context: Context,
    text: String,
    folder: String,
    fileName: String,
    mimeType: String,
    chooserTitle: String,
) {
    val file = withContext(Dispatchers.IO) {
        File(context.cacheDir, folder).apply { mkdirs() }.resolve(fileName).also { it.writeText(text) }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, chooserTitle))
}
