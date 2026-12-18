package io.github.conditionstech.sdm.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.util.Size
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import io.github.conditionstech.sdm.R
import java.util.concurrent.Executors

/**
 * The picture for the music notification, the lock screen and Xiaomi's island: the song's own
 * cover, or SDM's blue tile with a note. The phone colours its music panel from this picture;
 * without one the panel was plain white (owner's report, 2026-12-19).
 */
@UnstableApi
class SongCovers(private val context: Context) : BitmapLoader {
    private val worker = Executors.newSingleThreadExecutor()

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        work { BitmapFactory.decodeByteArray(data, 0, data.size) ?: tile() }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = work {
        runCatching<Bitmap> { context.contentResolver.loadThumbnail(uri, Size(PIXELS, PIXELS), null) }.getOrElse { tile() }
    }

    fun close() = worker.shutdown()

    private fun work(make: () -> Bitmap): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        worker.execute { runCatching(make).onSuccess { future.set(it) }.onFailure { future.setException(it) } }
        return future
    }

    private fun tile(): Bitmap {
        val bitmap = Bitmap.createBitmap(PIXELS, PIXELS, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val size = PIXELS.toFloat()
        val paint = Paint().apply { shader = LinearGradient(0f, 0f, size, size, TOP, BOTTOM, Shader.TileMode.CLAMP) }
        canvas.drawRect(0f, 0f, size, size, paint)
        context.getDrawable(R.drawable.ic_tab_music)?.mutate()?.let {
            it.setTint(android.graphics.Color.WHITE)
            it.setBounds(PIXELS / 4, PIXELS / 4, PIXELS * 3 / 4, PIXELS * 3 / 4)
            it.draw(canvas)
        }
        return bitmap
    }

    private companion object {
        const val PIXELS = 512
        const val TOP = 0xFF1D4ED8.toInt()
        const val BOTTOM = 0xFF0B1228.toInt()
    }
}
