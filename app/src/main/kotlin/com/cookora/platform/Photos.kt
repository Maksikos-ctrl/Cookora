package com.cookora.platform

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import com.cookora.data.repository.AuthRepositoryImpl
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Photos live in private app storage, invisible to the gallery and to other apps. */
object Photos {
    fun newFile(context: Context): File =
        File(File(context.filesDir, AuthRepositoryImpl.PHOTO_DIRECTORY).apply { mkdirs() }, "${UUID.randomUUID()}.jpg")

    suspend fun import(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
        val target = newFile(context)
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open the picked photo")
        input.use { source -> target.outputStream().use(source::copyTo) }
        target
    }

    /** Opens the system share sheet, which covers every installed social network. */
    suspend fun share(context: Context, image: Bitmap, text: String) {
        val file = withContext(Dispatchers.IO) {
            File(File(context.cacheDir, "shared").apply { mkdirs() }, "cookora-dish.png").also { file ->
                file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, text)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, null))
    }
}
