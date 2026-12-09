package org.horizontal.tella.mobile.views.activity.viewer.pager.pages

import android.graphics.RectF
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.PlaybackException
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.audio.AudioAttributes
import com.google.android.exoplayer2.source.ProgressiveMediaSource
import com.google.android.exoplayer2.ui.StyledPlayerView
import com.hzontal.tella_vault.VaultFile
import org.horizontal.tella.mobile.R
import org.horizontal.tella.mobile.media.MediaFileHandler
import org.horizontal.tella.mobile.media.exo.MediaFileDataSourceFactory
import org.horizontal.tella.mobile.views.custom.ZoomablePlayerView
import org.hzontal.shared_ui.utils.DialogUtils

class VideoPageFragment : ViewerPageFragment() {

    private var playerView: ZoomablePlayerView? = null
    private var player: ExoPlayer? = null
    private var position = 0L
    private var updatingChrome = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = (inflater.inflate(R.layout.view_zoomable_player, container, false) as ZoomablePlayerView).apply {
        position = savedInstanceState?.getLong("position") ?: position
        controllerShowTimeoutMs = 0
        setShowPreviousButton(false)
        setShowNextButton(false)
        setControllerVisibilityListener(StyledPlayerView.ControllerVisibilityListener { visibility ->
            val visible = visibility == View.VISIBLE
            if (isResumed && player != null && !updatingChrome && visible != viewerHost.isChromeVisible) {
                viewerHost.setChromeVisible(visible)
            }
        })
    }.also { playerView = it }

    override fun canStartDismiss(): Boolean = playerView?.isZoomed != true

    override fun canStartPaging(): Boolean = canStartDismiss()

    override fun displayedContentBounds(): RectF? = playerView?.displayedContentRect

    override fun bind(file: VaultFile) {}

    override fun onPageActive() {
        if (player != null) return
        val file = vaultFile ?: return
        val context = requireContext()
        val mediaSource = ProgressiveMediaSource.Factory(
            MediaFileDataSourceFactory(context, file, null)
        ).createMediaSource(MediaItem.fromUri(MediaFileHandler.getEncryptedUri(context, file)))
        updatingChrome = true
        player = ExoPlayer.Builder(context)
            .setSeekBackIncrementMs(15_000)
            .setSeekForwardIncrementMs(15_000)
            .setHandleAudioBecomingNoisy(true)
            .build().also {
            it.setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true
            )
            it.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    playerView?.keepScreenOn = isPlaying
                }
                override fun onPlayerError(error: PlaybackException) {
                    if (isResumed) DialogUtils.showBottomMessage(requireActivity(), getString(R.string.Vault_Viewer_Cannot_Open_File), true)
                }
            })
            playerView?.player = it
            it.setMediaSource(mediaSource)
            it.seekTo(position)
            it.prepare()
            it.playWhenReady = true
        }
        updatingChrome = false
        onChromeVisibilityChanged(viewerHost.isChromeVisible)
    }

    override fun onChromeVisibilityChanged(visible: Boolean) {
        updatingChrome = true
        if (visible) playerView?.showController() else playerView?.hideController()
        updatingChrome = false
    }

    override fun onPageInactive() = releasePlayer()

    override fun release() = releasePlayer()

    private fun releasePlayer() {
        updatingChrome = true
        player?.let { position = if (it.playbackState == Player.STATE_ENDED) 0L else it.currentPosition }
        playerView?.player = null
        player?.release()
        player = null
        playerView?.keepScreenOn = false
        updatingChrome = false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong("position", player?.currentPosition ?: position)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        releasePlayer()
        playerView = null
        super.onDestroyView()
    }
}
