package io.github.dathaze20.weekbyweek.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.max

/** Pictures live in the app's own storage, never in the phone's gallery. */
class Photos(private val context: Context) {
    val dir = File(context.filesDir, "photos").apply { mkdirs() }

    fun file(name: String) = File(dir, name)

    /** Copies a picked picture in, scaled so its longest side is at most [maxSide]. Location data is left behind. */
    fun import(uri: Uri, maxSide: Int = 1600): String {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > maxSide) decoder.setTargetSize(
                max(1, info.size.width * maxSide / longest), max(1, info.size.height * maxSide / longest),
            )
        }
        return save(bitmap)
    }

    fun save(bitmap: Bitmap): String {
        val name = "${UUID.randomUUID()}.jpg"
        val part = file("$name.part")
        part.outputStream().use { if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it)) throw IOException("Could not save the picture") }
        if (!part.renameTo(file(name))) throw IOException("Could not save the picture")
        return name
    }

    fun load(name: String, maxSide: Int = 1600): Bitmap? {
        val path = file(name).takeIf { it.exists() }?.path ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    fun delete(name: String) { file(name).delete() }

    fun keepOnly(names: Set<String>) { dir.listFiles()?.filter { it.name !in names }?.forEach { it.delete() } }

    companion object {
        val SAFE_NAME = Regex("[A-Za-z0-9-]{1,64}\\.jpg")
        fun used(data: AppData): Set<String> =
            data.photos.map { it.file }.toSet() + listOfNotNull(data.settings.avatar?.takeIf { it.startsWith("photo:") }?.removePrefix("photo:"))
    }
}
