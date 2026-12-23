package org.horizontal.tella.mobile.views.activity.viewer.pager.pages

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.hzontal.tella_vault.VaultFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.horizontal.tella.mobile.R
import org.horizontal.tella.mobile.media.MediaFileHandler
import org.horizontal.tella.mobile.views.activity.viewer.PDFReaderActivity
import org.horizontal.tella.mobile.views.activity.viewer.pager.pdf.MemoryPdfDescriptor
import org.horizontal.tella.mobile.views.activity.viewer.pager.pdf.PdfMemoryBuffer
import org.horizontal.tella.mobile.views.activity.viewer.pager.pdf.PdfTooLargeException
import java.io.Closeable
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Each PDF owns its memory-backed descriptor and rendered pages. No plaintext is written to disk. */
class PdfPageFragment : ViewerPageFragment() {
    private var root: FrameLayout? = null
    private var pages: RecyclerView? = null
    private var loading: ProgressBar? = null
    private var document: Document? = null
    private var loadJob: Job? = null
    private var pageAdapter: PageAdapter? = null
    private var scrollState: Parcelable? = null
    private var errorMessage: TextView? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return FrameLayout(requireContext()).apply {
            setBackgroundColor(Color.WHITE)
            pages = RecyclerView(context).also {
                it.layoutManager = LinearLayoutManager(context)
                it.overScrollMode = View.OVER_SCROLL_NEVER
                // Pages are rendered at the list's width, so re-render after rotation. Keyed on
                // orientation: hiding the side nav bar in landscape also changes the width.
                var orientation = it.resources.configuration.orientation
                it.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
                    val current = it.resources.configuration.orientation
                    if (current != orientation && right - left != oldRight - oldLeft) {
                        orientation = current
                        it.post { pageAdapter?.notifyDataSetChanged() }
                    }
                }
                addView(it, FrameLayout.LayoutParams(-1, -1))
            }
            loading = ProgressBar(context).also {
                addView(it, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            }
        }.also { root = it }
    }

    override fun bind(file: VaultFile) = Unit

    override fun onPageActive() {
        val file = vaultFile ?: return
        if (document != null || loadJob?.isActive == true) return
        root?.removeView(errorMessage)
        errorMessage = null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            showError(R.string.viewer_pdf_open_legacy) { openLegacyReader(file) }
            return
        }
        val context = requireContext().applicationContext
        loading?.visibility = View.VISIBLE
        loadJob = viewLifecycleOwner.lifecycleScope.launch {
            var opened: Document? = null
            try {
                withContext(Dispatchers.IO) { opened = Document.open(context, file) }
                val ready = opened ?: return@launch
                document = ready
                opened = null
                pageAdapter = PageAdapter(ready)
                pages?.adapter = pageAdapter
                pages?.layoutManager?.onRestoreInstanceState(scrollState)
                loading?.visibility = View.GONE
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: PdfTooLargeException) {
                showError(R.string.viewer_pdf_preview_too_large)
            } catch (_: Exception) {
                showError(R.string.Vault_Viewer_Cannot_Open_File)
            } finally {
                opened?.close()
            }
        }
    }

    private fun openLegacyReader(file: VaultFile) {
        startActivity(
            Intent(requireContext(), PDFReaderActivity::class.java)
                .putExtra(PDFReaderActivity.VIEW_PDF, file)
                .putExtra(PDFReaderActivity.HIDE_MENU, true)
        )
    }

    private fun showError(message: Int, onClick: (() -> Unit)? = null) {
        loading?.visibility = View.GONE
        root?.removeView(errorMessage)
        errorMessage = TextView(requireContext()).apply {
            text = getString(message)
            setTextColor(Color.DKGRAY)
            gravity = Gravity.CENTER
            val padding = (24 * resources.displayMetrics.density).roundToInt()
            setPadding(padding, padding, padding, padding)
            setOnClickListener { onClick?.invoke() ?: viewerHost.toggleChrome() }
        }
        root?.addView(errorMessage, FrameLayout.LayoutParams(-1, -1))
    }

    override fun onPageInactive() = release()

    // A downward pull closes the viewer only at the top; elsewhere it scrolls the document.
    override fun canStartDismiss(): Boolean = pages?.canScrollVertically(-1) != true

    override fun canStartPinchDismiss(): Boolean = true

    override fun displayedContentBounds(): RectF? {
        val view = root?.takeIf { it.width > 0 && it.height > 0 } ?: return null
        val side = minOf(view.width, view.height).toFloat()
        val left = (view.width - side) / 2f
        val top = (view.height - side) / 2f
        return RectF(left, top, left + side, top + side)
    }

    override fun release() {
        scrollState = pages?.layoutManager?.onSaveInstanceState()
        loadJob?.cancel()
        loadJob = null
        pages?.adapter = null
        pageAdapter?.clear()
        pageAdapter = null
        document?.close()
        document = null
    }

    override fun onDestroyView() {
        release()
        pages = null
        loading = null
        root = null
        errorMessage = null
        super.onDestroyView()
    }

    private inner class PageAdapter(private val pdf: Document) : RecyclerView.Adapter<PageHolder>() {
        private val holders = mutableSetOf<PageHolder>()
        override fun getItemCount(): Int = pdf.pageCount

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageHolder {
            return PageHolder(ImageView(parent.context).apply {
                setBackgroundColor(Color.WHITE)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = RecyclerView.LayoutParams(
                    -1,
                    parent.height.takeIf { it > 0 } ?: parent.resources.displayMetrics.heightPixels
                )
                setOnClickListener { viewerHost.toggleChrome() }
            }).also { holders.add(it) }
        }

        override fun onBindViewHolder(holder: PageHolder, position: Int) {
            holder.clear()
            val width = (pages?.width?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels)
            holder.image.contentDescription = getString(R.string.Vault_Viewer_Pdf_Page, position + 1, itemCount)
            holder.job = viewLifecycleOwner.lifecycleScope.launch {
                var rendered: Bitmap? = null
                try {
                    withContext(Dispatchers.Default) { rendered = pdf.render(position, width) }
                    val bitmap = rendered ?: return@launch
                    holder.image.layoutParams = holder.image.layoutParams.apply {
                        height = (width.toFloat() * bitmap.height / bitmap.width).roundToInt().coerceAtLeast(1)
                    }
                    holder.bitmap = bitmap
                    holder.image.setImageBitmap(bitmap)
                    rendered = null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    holder.image.contentDescription = getString(R.string.Vault_Viewer_Cannot_Open_File)
                } finally {
                    rendered?.recycle()
                }
            }
        }

        override fun onViewRecycled(holder: PageHolder) { holder.clear() }
        fun clear() { holders.forEach { it.clear() }; holders.clear() }
    }

    private class PageHolder(val image: ImageView) : RecyclerView.ViewHolder(image) {
        var job: Job? = null
        var bitmap: Bitmap? = null
        fun clear() {
            job?.cancel()
            job = null
            image.setImageDrawable(null)
            bitmap?.recycle()
            bitmap = null
        }
    }

    private class Document(private val renderer: PdfRenderer, private val memory: Closeable) : Closeable {
        val pageCount = renderer.pageCount
        private var closed = false

        @Synchronized
        fun render(index: Int, requestedWidth: Int): Bitmap? {
            if (closed) return null
            return renderer.openPage(index).use { page ->
                val width = requestedWidth.coerceIn(1, 1440)
                val height = (width.toDouble() * page.height / page.width).coerceAtLeast(1.0)
                // Bound memory even for an unusually long PDF page.
                val scale = minOf(1.0, sqrt(4_000_000.0 / (width * height)), 8192.0 / height)
                val bitmap = Bitmap.createBitmap((width * scale).roundToInt().coerceAtLeast(1),
                    (height * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                } catch (error: Throwable) {
                    bitmap.recycle()
                    throw error
                }
            }
        }

        @Synchronized
        override fun close() {
            if (!closed) {
                closed = true
                try { renderer.close() } finally { memory.close() }
            }
        }

        companion object {
            suspend fun open(context: Context, vaultFile: VaultFile): Document {
                check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                if (vaultFile.size > PdfMemoryBuffer.MAX_BYTES) throw PdfTooLargeException()
                val coroutineContext = currentCoroutineContext()
                val stream = MediaFileHandler.getStream(vaultFile) ?: throw IOException("PDF stream unavailable")
                var contents: PdfMemoryBuffer? = null
                try {
                    stream.use { input ->
                        contents = PdfMemoryBuffer.load(input) { coroutineContext.ensureActive() }
                    }
                    coroutineContext.ensureActive()
                    val memory = MemoryPdfDescriptor.open(context, checkNotNull(contents))
                    return try {
                        Document(PdfRenderer(memory.descriptor), memory)
                    } catch (error: Throwable) {
                        try { memory.descriptor.close() } finally { memory.close() }
                        throw error
                    }
                } catch (error: Throwable) {
                    contents?.close()
                    throw error
                }
            }
        }
    }
}
