package org.horizontal.tella.mobile.media;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;

import androidx.annotation.NonNull;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.ExoPlayer;
import com.google.android.exoplayer2.MediaItem;
import com.google.android.exoplayer2.PlaybackException;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.audio.AudioAttributes;
import com.google.android.exoplayer2.extractor.DefaultExtractorsFactory;
import com.google.android.exoplayer2.source.ProgressiveMediaSource;
import com.hzontal.tella_vault.VaultFile;

import java.lang.ref.WeakReference;

import org.horizontal.tella.mobile.media.exo.MediaFileDataSourceFactory;
import org.horizontal.tella.mobile.util.ThreadUtil;
import timber.log.Timber;


public class AudioPlayer {
    private final Context context;
    private final WeakReference<Listener> listener;

    private ExoPlayer player;
    private VaultFile vaultFile;
    private final ProgressEventHandler progressEventHandler;

    private int pausedTime = 0;
    private boolean started = false;

    public interface Listener {
        void onStart(int duration);

        void onStop();

        void onProgress(int currentPosition);
    }


    public AudioPlayer(@NonNull Context context, @NonNull Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = new WeakReference<>(listener);
        this.progressEventHandler = new ProgressEventHandler(this);
    }

    public void play(VaultFile vaultFile) {
        if (player != null) return;

        this.vaultFile = vaultFile;
        started = false;

        player = new ExoPlayer.Builder(context).build();
        player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(), false);

        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_READY && !started) {
                    started = true;
                    notifyOnStart(getDuration());
                    progressEventHandler.sendEmptyMessage(0);
                } else if (playbackState == Player.STATE_ENDED) {
                    pausedTime = 0;
                    notifyOnStop();
                    progressEventHandler.removeMessages(0);
                }
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                if (isPlaying) {
                    progressEventHandler.removeMessages(0);
                    progressEventHandler.sendEmptyMessage(0);
                }
            }

            @Override
            public void onPlayerError(@NonNull PlaybackException error) {
                Timber.e(error);
                notifyOnStop();
                progressEventHandler.removeMessages(0);
            }
        });

        ProgressiveMediaSource source = new ProgressiveMediaSource.Factory(
                new MediaFileDataSourceFactory(context, vaultFile, null),
                new DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true))
                .createMediaSource(MediaItem.fromUri(MediaFileHandler.getEncryptedUri(context, vaultFile)));

        player.setMediaSource(source);
        player.seekTo(pausedTime);
        player.setPlayWhenReady(true);
        player.prepare();
    }

    public void ffwd(int delay) {
        if (player != null) {
            seekTo(player.getCurrentPosition() + delay);
        }
    }

    public void rwd(int delay) {
        if (player != null) {
            seekTo(player.getCurrentPosition() - delay);
        }
    }

    public void pause() {
        if (player != null) {
            player.pause();
            pausedTime = getCurrentPosition();
        }
    }

    public void resume() {
        if (player == null) {
            if (vaultFile != null) {
                play(vaultFile);
            }
            return;
        }

        player.play();
        notifyOnStart(getDuration());
        progressEventHandler.sendEmptyMessage(0);
    }

    public void stop() {
        progressEventHandler.removeMessages(0);

        if (player != null) {
            player.stop();
            player.release();
            player = null;
        }
    }

    private void seekTo(long position) {
        long duration = player.getDuration();
        long target = Math.max(0, position);
        if (duration != C.TIME_UNSET) {
            target = Math.min(target, duration);
        }
        player.seekTo(target);
    }

    private int getDuration() {
        if (player == null || player.getDuration() == C.TIME_UNSET) {
            return 0;
        }
        return (int) player.getDuration();
    }

    @NonNull
    private Listener getListener() {
        Listener target = listener.get();

        if (target != null) {
            return target;
        } else {
            return new Listener() {
                @Override
                public void onStart(int duration) {
                }

                @Override
                public void onStop() {
                }

                @Override
                public void onProgress(int currentPosition) {
                }
            };
        }
    }

    private void notifyOnStart(final int duration) {
        ThreadUtil.runOnMain(() -> getListener().onStart(duration));
    }

    private void notifyOnStop() {
        ThreadUtil.runOnMain(() -> getListener().onStop());
    }

    private void notifyOnProgress(final int currentPosition) {
        ThreadUtil.runOnMain(() -> getListener().onProgress(currentPosition));
    }

    private int getCurrentPosition() {
        if (player == null || player.getCurrentPosition() <= 0) {
            return 0;
        } else {
            return (int) player.getCurrentPosition();
        }
    }

    private static class ProgressEventHandler extends Handler {
        private final WeakReference<AudioPlayer> playerReference;

        private ProgressEventHandler(@NonNull AudioPlayer player) {
            super(Looper.getMainLooper());
            this.playerReference = new WeakReference<>(player);
        }

        @Override
        public void handleMessage(Message msg) {
            AudioPlayer player = playerReference.get();

            if (player == null || player.player == null || !player.player.isPlaying()) {
                return;
            }

            player.notifyOnProgress(player.getCurrentPosition());

            sendEmptyMessageDelayed(0, 50);
        }
    }
}
