package com.isem.thirtyonedaysofandroidai.presentation.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Records this content into [layer] while drawing it, so [shareImage] can turn just it into a PNG. */
fun Modifier.recordInto(layer: GraphicsLayer): Modifier = drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

/**
 * Saves what [layer] recorded as `cacheDir/<folder>/<fileName>` and opens the share sheet.
 * [folder] must be a `cache-path` in res/xml/file_paths.xml. [text] goes along as the caption.
 */
suspend fun shareImage(
    context: Context,
    layer: GraphicsLayer,
    folder: String,
    fileName: String,
    chooserTitle: String,
    text: String? = null,
) {
    val bitmap = layer.toImageBitmap().asAndroidBitmap()
    val file = withContext(Dispatchers.IO) {
        // A hardware bitmap can't always be compressed, so copy it into a software one first.
        val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        val software = if (isHardware) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
        File(context.cacheDir, folder).apply { mkdirs() }
            .resolve(fileName)
            .also { file -> file.outputStream().use { software.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        if (text != null) putExtra(Intent.EXTRA_TEXT, text)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, chooserTitle))
}
