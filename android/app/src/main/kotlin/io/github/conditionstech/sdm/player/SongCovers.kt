package io.github.conditionstech.sdm.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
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
 * cover, or a tile in the glow's colours with a note. The phone draws the panel around it; on
 * HyperOS that stays plain dark, whatever the picture (seen on the owner's phone, 2026-12-19).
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
        canvas.drawColor(BACK)
        for ((x, y, color) in CLOUDS) { // the app's glow, standing still
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
            paint.shader = RadialGradient(x * size, y * size, size * 0.8f, color, color and 0x00FFFFFF, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, size, size, paint)
        }
        context.getDrawable(R.drawable.ic_tab_music)?.mutate()?.let {
            it.setTint(android.graphics.Color.WHITE)
            it.setBounds(PIXELS / 4, PIXELS / 4, PIXELS * 3 / 4, PIXELS * 3 / 4)
            it.draw(canvas)
        }
        return bitmap
    }

    private companion object {
        const val PIXELS = 512
        const val BACK = 0xFF0A0A12.toInt()

        /** Where each colour sits (0..1), a little brighter than in the app: the tile is small. */
        val CLOUDS = listOf(
            Triple(0.05f, 0.1f, 0xFF2459F0.toInt()),
            Triple(1f, 0.05f, 0xFFB0308F.toInt()),
            Triple(0.05f, 1f, 0xFF0FA3BF.toInt()),
            Triple(1f, 1f, 0xFF6A35E8.toInt()),
        )
    }
}
