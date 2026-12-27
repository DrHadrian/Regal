package com.drhadrian.ratings

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

/** Where the library is kept. */
interface Store {
    fun load(): Library

    fun save(library: Library)
}

/** One small file. Android's own backup takes it along; pictures are not part of it and are loaded again. */
class PhoneStore(context: Context) : Store {
    private val folder = context.filesDir
    private val file = AtomicFile(File(folder, "ratings.json"))

    // Lives as long as the app, so closing a screen never interrupts saving. One at a time, in order.
    private val saving = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    override fun load(): Library {
        if (!file.baseFile.exists()) return Library()
        return try {
            AppJson.decodeFromString(Library.serializer(), file.readFully().decodeToString())
        } catch (e: SerializationException) {
            // Never overwrite what can't be read.
            Log.e("Ratings", "The library can't be read", e)
            file.baseFile.copyTo(File(folder, "ratings-unreadable-${System.currentTimeMillis()}.json"))
            Library()
        } catch (e: IOException) {
            Log.e("Ratings", "The library can't be opened", e)
            Library()
        }
    }

    override fun save(library: Library) {
        saving.launch {
            var out: FileOutputStream? = null
            try {
                out = file.startWrite()
                out.write(AppJson.encodeToString(Library.serializer(), library).encodeToByteArray())
                file.finishWrite(out)
            } catch (e: IOException) {
                Log.e("Ratings", "Saving failed", e)
                if (out != null) file.failWrite(out)
            }
        }
    }
}
