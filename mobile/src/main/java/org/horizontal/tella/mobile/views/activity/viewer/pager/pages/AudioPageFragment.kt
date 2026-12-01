package org.horizontal.tella.mobile.views.activity.viewer.pager.pages

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.PlaybackException
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.audio.AudioAttributes
import com.google.android.exoplayer2.source.ProgressiveMediaSource
import com.hzontal.tella_vault.VaultFile
import org.horizontal.tella.mobile.R
import org.horizontal.tella.mobile.databinding.ContentAudioPlayBinding
import org.horizontal.tella.mobile.media.MediaFileHandler
import org.horizontal.tella.mobile.media.exo.MediaFileDataSourceFactory
import org.hzontal.shared_ui.utils.DialogUtils
import java.util.Locale

class AudioPageFragment : ViewerPageFragment() {
    private var binding: ContentAudioPlayBinding? = null
    private var player: ExoPlayer? = null
    private var position = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val updateProgress = object : Runnable {
        override fun run() {
            updateControls()
            if (player != null) handler.postDelayed(this, 250)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ContentAudioPlayBinding.inflate(inflater, container, false).also { content ->
            binding = content
            position = savedInstanceState?.getLong("position") ?: position
            content.root.setPadding(content.root.paddingLeft, 0, content.root.paddingRight, content.root.paddingBottom)
            content.root.setOnClickListener { viewerHost.toggleChrome() }
            content.playAudio.setOnClickListener {
                player?.let {
                    if (it.isPlaying) it.pause() else {
                        if (it.playbackState == Player.STATE_ENDED) it.seekTo(0)
                        it.play()
                    }
                }
            }
            content.rwdButton.setOnClickListener { player?.seekBack() }
            content.fwdButton.setOnClickListener { player?.seekForward() }
        }.root

    override fun bind(file: VaultFile) = Unit

    override fun onPageActive() {
        if (player != null) return
        val file = vaultFile ?: return
        val context = requireContext()
        player = ExoPlayer.Builder(context)
            .setSeekBackIncrementMs(15_000)
            .setSeekForwardIncrementMs(15_000)
            .build().also { audio ->
                audio.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
                audio.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) { updateControls() }
                    override fun onPlaybackStateChanged(playbackState: Int) { updateControls() }
                    override fun onPlayerError(error: PlaybackException) {
                        if (isResumed) DialogUtils.showBottomMessage(requireActivity(), getString(R.string.Vault_Viewer_Cannot_Open_File), true)
                    }
                })
                val source = ProgressiveMediaSource.Factory(MediaFileDataSourceFactory(context, file, null))
                    .createMediaSource(MediaItem.fromUri(MediaFileHandler.getEncryptedUri(context, file)))
                audio.setMediaSource(source)
                audio.seekTo(position)
                audio.prepare()
            }
        onChromeVisibilityChanged(viewerHost.isChromeVisible)
        handler.post(updateProgress)
    }

    private fun updateControls() {
        val audio = player
        binding?.apply {
            val playing = audio?.isPlaying == true
            audioTime.text = formatTime(audio?.currentPosition ?: position)
            duration.text = formatTime(audio?.duration?.takeIf { it > 0 } ?: 0)
            playAudio.setImageResource(if (playing) R.drawable.big_white_pause_24p else R.drawable.ic_play_arrow_white_24dp)
            playAudio.setBackgroundResource(if (playing) R.drawable.bg_play_circle else R.drawable.audio_record_button_background)
            playAudio.contentDescription = getString(if (playing) R.string.action_pause else R.string.action_play)
            playAudio.isEnabled = audio != null
            val seekable = audio?.isCurrentMediaItemSeekable == true
            rwdButton.isEnabled = seekable
            fwdButton.isEnabled = seekable
            rewind.alpha = if (seekable) 1f else .3f
            forward.alpha = if (seekable) 1f else .3f
            root.keepScreenOn = playing
        }
    }

    override fun onChromeVisibilityChanged(visible: Boolean) {
        binding?.apply {
            rewind.isVisible = visible
            recordAudioLayout.isVisible = visible
            forward.isVisible = visible
        }
    }

    override fun onPageInactive() = release()

    override fun release() {
        handler.removeCallbacks(updateProgress)
        player?.let { position = it.currentPosition; it.release() }
        player = null
        binding?.root?.keepScreenOn = false
        updateControls()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong("position", player?.currentPosition ?: position)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        release()
        binding = null
        super.onDestroyView()
    }

    private fun formatTime(milliseconds: Long): String {
        val seconds = milliseconds.coerceAtLeast(0) / 1000
        return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    }
}
