package com.drhadrian.regal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import android.util.Log
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

/** A cover that was put away: its file and the colour it is remembered by. */
data class Kept(val file: String, val color: Int)

/** Where the albums are kept. */
interface Store {
    /** The folder with the covers. */
    val covers: File

    fun load(): Library

    fun save(library: Library)

    /** Keeps a cover; null when the bytes are no picture. Slow, so not for the main thread. */
    fun keep(name: String, bytes: ByteArray): Kept?

    /** Writes everything into one file, and reads it back. */
    fun export(library: Library, out: OutputStream)

    fun restore(source: InputStream): Library
}

class PhoneStore(context: Context) : Store {
    private val folder = context.filesDir
    private val file = AtomicFile(File(folder, "library.json"))
    override val covers = File(folder, "covers").apply { mkdirs() }

    // Lives as long as the app, so closing a screen never interrupts saving. One at a time, in order.
    private val saving = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    override fun load(): Library {
        if (!file.baseFile.exists()) return Library()
        return try {
            RegalJson.decodeFromString(Library.serializer(), file.readFully().decodeToString()).also(::tidy)
        } catch (e: SerializationException) {
            // Never overwrite what can't be read.
            Log.e("Regal", "The library can't be read", e)
            file.baseFile.copyTo(File(folder, "library-unreadable-${System.currentTimeMillis()}.json"))
            Library()
        } catch (e: IOException) {
            Log.e("Regal", "The library can't be opened", e)
            Library()
        }
    }

    override fun save(library: Library) {
        saving.launch {
            var out: FileOutputStream? = null
            try {
                out = file.startWrite()
                out.write(RegalJson.encodeToString(Library.serializer(), library).encodeToByteArray())
                file.finishWrite(out)
            } catch (e: IOException) {
                Log.e("Regal", "Saving failed", e)
                if (out != null) file.failWrite(out)
            }
        }
    }

    override fun keep(name: String, bytes: ByteArray): Kept? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply { inSampleSize = (minOf(bounds.outWidth, bounds.outHeight) / 600).coerceAtLeast(1).takeHighestOneBit() }
        val picture = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val side = minOf(picture.width, picture.height)
        val square = Bitmap.createBitmap(picture, (picture.width - side) / 2, (picture.height - side) / 2, side, side)
        val small = if (side > 600) square.scale(600, 600) else square
        val jpeg = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
        try {
            File(covers, name).writeBytes(jpeg)
        } catch (e: IOException) {
            Log.e("Regal", "The cover can't be kept", e)
            return null
        }
        val tiny = small.scale(32, 32)
        val pixels = IntArray(32 * 32).also { tiny.getPixels(it, 0, 32, 0, 0, 32, 32) }
        return Kept(name, mainColor(pixels))
    }

    override fun export(library: Library, out: OutputStream) = Backup.write(library, covers, out)

    override fun restore(source: InputStream): Library = Backup.read(source, covers)

    /** Covers of deleted albums go when the app starts; until then deleting can be undone. */
    private fun tidy(library: Library) {
        val used = library.albums.mapNotNull { it.cover }.toSet()
        covers.listFiles()?.filter { it.name !in used }?.forEach { it.delete() }
    }
}

/** The file for moving to another phone: a zip with the albums and their covers. */
object Backup {
    private const val LIBRARY = "library.json"
    private const val LARGEST = 64 * 1024 * 1024
    private val COVER = Regex("covers/([A-Za-z0-9_-]{1,80}\\.jpg)")

    fun write(library: Library, covers: File, out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(LIBRARY))
            zip.write(RegalJson.encodeToString(Library.serializer(), library).encodeToByteArray())
            zip.closeEntry()
            library.albums.mapNotNull { it.cover }.distinct().map { File(covers, it) }.filter { it.isFile }.forEach { cover ->
                zip.putNextEntry(ZipEntry("covers/${cover.name}"))
                cover.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** @throws IOException when it isn't a file from this app. */
    fun read(source: InputStream, covers: File): Library {
        var library: Library? = null
        ZipInputStream(source).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val cover = COVER.matchEntire(entry.name)?.groupValues?.get(1)
                if (entry.name == LIBRARY) {
                    library = try {
                        RegalJson.decodeFromString(Library.serializer(), limited(zip).decodeToString())
                    } catch (e: SerializationException) {
                        throw IOException(e)
                    }
                } else if (cover != null) {
                    File(covers, cover).writeBytes(limited(zip))
                }
            }
        }
        return library?.let(::cleaned) ?: throw IOException("Not a Regal file")
    }

    /** A file may come from anywhere: no album twice, and covers only from our own folder. */
    private fun cleaned(library: Library) = library.copy(
        albums = library.albums.distinctBy { it.id }.map { if (it.cover == null || COVER.matches("covers/${it.cover}")) it else it.copy(cover = null) },
        mixes = library.mixes.distinctBy { it.id }.map { it.copy(songs = it.songs.distinct()) },
    )

    private fun limited(source: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = source.read(buffer)
            if (n < 0) return out.toByteArray()
            out.write(buffer, 0, n)
            if (out.size() > LARGEST) throw IOException("Too large")
        }
    }
}
