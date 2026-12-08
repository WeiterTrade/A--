package kz.adisk.app.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable

/**
 * Открытый PDF-файл. Рисует страницы через встроенный в Android PdfRenderer.
 * PdfRenderer нельзя трогать из нескольких потоков сразу, поэтому всё под одной блокировкой.
 */
class PdfDocument private constructor(
    private val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    /** Размеры страниц в пунктах PDF: ширина и высота. */
    val pageSizes: List<Pair<Int, Int>>,
) : Closeable {

    private val lock = Any()
    private var closed = false

    val pageCount: Int get() = pageSizes.size

    /** Рисует страницу шириной [widthPx] пикселей. Возвращает null, если документ уже закрыт. */
    suspend fun render(index: Int, widthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (closed) return@withContext null
            val page = renderer.openPage(index)
            try {
                val width = widthPx.coerceIn(100, MAX_WIDTH_PX)
                val height = (width.toLong() * page.height / page.width).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            } finally {
                page.close()
            }
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            renderer.close()
            descriptor.close()
        }
    }

    companion object {
        private const val MAX_WIDTH_PX = 2000

        suspend fun open(context: Context, uri: Uri): PdfDocument = withContext(Dispatchers.IO) {
            val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
                ?: throw IllegalStateException("Файл недоступен")
            val renderer = try {
                PdfRenderer(descriptor)
            } catch (e: Exception) {
                descriptor.close()
                throw IllegalStateException("Файл повреждён или защищён паролем", e)
            }
            val sizes = (0 until renderer.pageCount).map { i ->
                val page = renderer.openPage(i)
                try {
                    page.width to page.height
                } finally {
                    page.close()
                }
            }
            PdfDocument(descriptor, renderer, sizes)
        }
    }
}
