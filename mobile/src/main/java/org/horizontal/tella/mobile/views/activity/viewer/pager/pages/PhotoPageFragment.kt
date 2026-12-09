package org.horizontal.tella.mobile.views.activity.viewer.pager.pages

import android.graphics.RectF
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.hzontal.tella_vault.VaultFile
import org.horizontal.tella.mobile.media.MediaFileHandler
import org.horizontal.tella.mobile.views.custom.ZoomImageView

class PhotoPageFragment : ViewerPageFragment() {

    private var imageView: ZoomImageView? = null
    private var boundFileId: String? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = ZoomImageView(requireContext()).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        disallowPagingWhenZoomed = true
        setOnClickListener { viewerHost.toggleChrome() }
    }.also { imageView = it }

    override fun canStartDismiss(): Boolean =
        (imageView?.currentZoom ?: ZoomImageView.MIN_SCALE) <= ZoomImageView.MIN_SCALE

    override fun canStartPaging(): Boolean = canStartDismiss()

    override fun displayedContentBounds(): RectF? = imageView?.displayedImageRect

    override fun bind(file: VaultFile) {
        val target = imageView ?: return
        target.contentDescription = file.name
        if (boundFileId == file.id) return
        boundFileId = file.id
        Glide.with(this)
            .load(MediaFileHandler.getEncryptedUri(requireContext(), file))
            .diskCacheStrategy(DiskCacheStrategy.NONE)
            .skipMemoryCache(true)
            .into(target)
    }

    override fun release() {
        boundFileId = null
        imageView?.let {
            it.resetZoom()
            Glide.with(this).clear(it)
            it.setImageDrawable(null)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        imageView = null
    }
}
