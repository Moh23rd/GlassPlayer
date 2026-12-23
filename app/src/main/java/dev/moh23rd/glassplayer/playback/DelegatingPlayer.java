package dev.moh23rd.glassplayer.playback;

import android.os.Looper;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.DeviceInfo;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.Timeline;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.text.CueGroup;
import androidx.media3.common.util.Size;
import androidx.media3.common.util.UnstableApi;
import java.util.List;

/**
 * Forwards every Player method to {@link #delegate()}.
 *
 * This is a small, hand-maintained copy of the method list of media3's
 * ForwardingPlayer (Apache 2.0), with one difference: the delegate comes from
 * an overridable method instead of a final field, so a subclass can switch
 * which player receives the calls. CrossfadePlayer uses it to swap its two
 * audio decks behind one media session.
 */
@UnstableApi
@SuppressWarnings("deprecation")
public abstract class DelegatingPlayer implements Player {

  /** The player that receives the forwarded calls. */
  protected abstract Player delegate();

  @Override
  public Looper getApplicationLooper() {
    return delegate().getApplicationLooper();
  }

  @Override
  public void addListener(Listener listener) {
    delegate().addListener(listener);
  }

  @Override
  public void removeListener(Listener listener) {
    delegate().removeListener(listener);
  }

  @Override
  public void setMediaItems(List<MediaItem> mediaItems) {
    delegate().setMediaItems(mediaItems);
  }

  @Override
  public void setMediaItems(List<MediaItem> mediaItems, boolean resetPosition) {
    delegate().setMediaItems(mediaItems, resetPosition);
  }

  @Override
  public void setMediaItems(List<MediaItem> mediaItems, int startIndex, long startPositionMs) {
    delegate().setMediaItems(mediaItems, startIndex, startPositionMs);
  }

  @Override
  public void setMediaItem(MediaItem mediaItem) {
    delegate().setMediaItem(mediaItem);
  }

  @Override
  public void setMediaItem(MediaItem mediaItem, long startPositionMs) {
    delegate().setMediaItem(mediaItem, startPositionMs);
  }

  @Override
  public void setMediaItem(MediaItem mediaItem, boolean resetPosition) {
    delegate().setMediaItem(mediaItem, resetPosition);
  }

  @Override
  public void addMediaItem(MediaItem mediaItem) {
    delegate().addMediaItem(mediaItem);
  }

  @Override
  public void addMediaItem(int index, MediaItem mediaItem) {
    delegate().addMediaItem(index, mediaItem);
  }

  @Override
  public void addMediaItems(List<MediaItem> mediaItems) {
    delegate().addMediaItems(mediaItems);
  }

  @Override
  public void addMediaItems(int index, List<MediaItem> mediaItems) {
    delegate().addMediaItems(index, mediaItems);
  }

  @Override
  public void moveMediaItem(int currentIndex, int newIndex) {
    delegate().moveMediaItem(currentIndex, newIndex);
  }

  @Override
  public void moveMediaItems(int fromIndex, int toIndex, int newIndex) {
    delegate().moveMediaItems(fromIndex, toIndex, newIndex);
  }

  @Override
  public void replaceMediaItem(int index, MediaItem mediaItem) {
    delegate().replaceMediaItem(index, mediaItem);
  }

  @Override
  public void replaceMediaItems(int fromIndex, int toIndex, List<MediaItem> mediaItems) {
    delegate().replaceMediaItems(fromIndex, toIndex, mediaItems);
  }

  @Override
  public void removeMediaItem(int index) {
    delegate().removeMediaItem(index);
  }

  @Override
  public void removeMediaItems(int fromIndex, int toIndex) {
    delegate().removeMediaItems(fromIndex, toIndex);
  }

  @Override
  public void clearMediaItems() {
    delegate().clearMediaItems();
  }

  @Override
  public boolean isCommandAvailable(int command) {
    return delegate().isCommandAvailable(command);
  }

  @Override
  public boolean canAdvertiseSession() {
    return delegate().canAdvertiseSession();
  }

  @Override
  public Player.Commands getAvailableCommands() {
    return delegate().getAvailableCommands();
  }

  @Override
  public void prepare() {
    delegate().prepare();
  }

  @Override
  public int getPlaybackState() {
    return delegate().getPlaybackState();
  }

  @Override
  public int getPlaybackSuppressionReason() {
    return delegate().getPlaybackSuppressionReason();
  }

  @Override
  public boolean isPlaying() {
    return delegate().isPlaying();
  }

  @Override
  public PlaybackException getPlayerError() {
    return delegate().getPlayerError();
  }

  @Override
  public void play() {
    delegate().play();
  }

  @Override
  public void pause() {
    delegate().pause();
  }

  @Override
  public void setPlayWhenReady(boolean playWhenReady) {
    delegate().setPlayWhenReady(playWhenReady);
  }

  @Override
  public boolean getPlayWhenReady() {
    return delegate().getPlayWhenReady();
  }

  @Override
  public void setRepeatMode(int repeatMode) {
    delegate().setRepeatMode(repeatMode);
  }

  @Override
  public int getRepeatMode() {
    return delegate().getRepeatMode();
  }

  @Override
  public void setShuffleModeEnabled(boolean shuffleModeEnabled) {
    delegate().setShuffleModeEnabled(shuffleModeEnabled);
  }

  @Override
  public boolean getShuffleModeEnabled() {
    return delegate().getShuffleModeEnabled();
  }

  @Override
  public boolean isLoading() {
    return delegate().isLoading();
  }

  @Override
  public void seekToDefaultPosition() {
    delegate().seekToDefaultPosition();
  }

  @Override
  public void seekToDefaultPosition(int mediaItemIndex) {
    delegate().seekToDefaultPosition(mediaItemIndex);
  }

  @Override
  public void seekTo(long positionMs) {
    delegate().seekTo(positionMs);
  }

  @Override
  public void seekTo(int mediaItemIndex, long positionMs) {
    delegate().seekTo(mediaItemIndex, positionMs);
  }

  @Override
  public long getSeekBackIncrement() {
    return delegate().getSeekBackIncrement();
  }

  @Override
  public void seekBack() {
    delegate().seekBack();
  }

  @Override
  public long getSeekForwardIncrement() {
    return delegate().getSeekForwardIncrement();
  }

  @Override
  public void seekForward() {
    delegate().seekForward();
  }

  @Override
  public boolean hasPreviousMediaItem() {
    return delegate().hasPreviousMediaItem();
  }

  @Override
  public void seekToPreviousMediaItem() {
    delegate().seekToPreviousMediaItem();
  }

  @Override
  public void seekToPrevious() {
    delegate().seekToPrevious();
  }

  @Override
  public long getMaxSeekToPreviousPosition() {
    return delegate().getMaxSeekToPreviousPosition();
  }

  @Override
  public boolean hasNextMediaItem() {
    return delegate().hasNextMediaItem();
  }

  @Override
  public void seekToNextMediaItem() {
    delegate().seekToNextMediaItem();
  }

  @Override
  public void seekToNext() {
    delegate().seekToNext();
  }

  @Override
  public void setPlaybackParameters(PlaybackParameters playbackParameters) {
    delegate().setPlaybackParameters(playbackParameters);
  }

  @Override
  public void setPlaybackSpeed(float speed) {
    delegate().setPlaybackSpeed(speed);
  }

  @Override
  public PlaybackParameters getPlaybackParameters() {
    return delegate().getPlaybackParameters();
  }

  @Override
  public void stop() {
    delegate().stop();
  }

  @Override
  public void release() {
    delegate().release();
  }

  @Override
  public Tracks getCurrentTracks() {
    return delegate().getCurrentTracks();
  }

  @Override
  public TrackSelectionParameters getTrackSelectionParameters() {
    return delegate().getTrackSelectionParameters();
  }

  @Override
  public void setTrackSelectionParameters(TrackSelectionParameters parameters) {
    delegate().setTrackSelectionParameters(parameters);
  }

  @Override
  public MediaMetadata getMediaMetadata() {
    return delegate().getMediaMetadata();
  }

  @Override
  public MediaMetadata getPlaylistMetadata() {
    return delegate().getPlaylistMetadata();
  }

  @Override
  public void setPlaylistMetadata(MediaMetadata mediaMetadata) {
    delegate().setPlaylistMetadata(mediaMetadata);
  }

  @Override
  public Object getCurrentManifest() {
    return delegate().getCurrentManifest();
  }

  @Override
  public Timeline getCurrentTimeline() {
    return delegate().getCurrentTimeline();
  }

  @Override
  public int getCurrentPeriodIndex() {
    return delegate().getCurrentPeriodIndex();
  }

  @Override
  public int getCurrentWindowIndex() {
    return delegate().getCurrentWindowIndex();
  }

  @Override
  public int getCurrentMediaItemIndex() {
    return delegate().getCurrentMediaItemIndex();
  }

  @Override
  public int getNextWindowIndex() {
    return delegate().getNextWindowIndex();
  }

  @Override
  public int getNextMediaItemIndex() {
    return delegate().getNextMediaItemIndex();
  }

  @Override
  public int getPreviousWindowIndex() {
    return delegate().getPreviousWindowIndex();
  }

  @Override
  public int getPreviousMediaItemIndex() {
    return delegate().getPreviousMediaItemIndex();
  }

  @Override
  public MediaItem getCurrentMediaItem() {
    return delegate().getCurrentMediaItem();
  }

  @Override
  public int getMediaItemCount() {
    return delegate().getMediaItemCount();
  }

  @Override
  public MediaItem getMediaItemAt(int index) {
    return delegate().getMediaItemAt(index);
  }

  @Override
  public long getDuration() {
    return delegate().getDuration();
  }

  @Override
  public long getCurrentPosition() {
    return delegate().getCurrentPosition();
  }

  @Override
  public long getBufferedPosition() {
    return delegate().getBufferedPosition();
  }

  @Override
  public int getBufferedPercentage() {
    return delegate().getBufferedPercentage();
  }

  @Override
  public long getTotalBufferedDuration() {
    return delegate().getTotalBufferedDuration();
  }

  @Override
  public boolean isCurrentWindowDynamic() {
    return delegate().isCurrentWindowDynamic();
  }

  @Override
  public boolean isCurrentMediaItemDynamic() {
    return delegate().isCurrentMediaItemDynamic();
  }

  @Override
  public boolean isCurrentWindowLive() {
    return delegate().isCurrentWindowLive();
  }

  @Override
  public boolean isCurrentMediaItemLive() {
    return delegate().isCurrentMediaItemLive();
  }

  @Override
  public long getCurrentLiveOffset() {
    return delegate().getCurrentLiveOffset();
  }

  @Override
  public boolean isCurrentWindowSeekable() {
    return delegate().isCurrentWindowSeekable();
  }

  @Override
  public boolean isCurrentMediaItemSeekable() {
    return delegate().isCurrentMediaItemSeekable();
  }

  @Override
  public boolean isPlayingAd() {
    return delegate().isPlayingAd();
  }

  @Override
  public int getCurrentAdGroupIndex() {
    return delegate().getCurrentAdGroupIndex();
  }

  @Override
  public int getCurrentAdIndexInAdGroup() {
    return delegate().getCurrentAdIndexInAdGroup();
  }

  @Override
  public long getContentDuration() {
    return delegate().getContentDuration();
  }

  @Override
  public long getContentPosition() {
    return delegate().getContentPosition();
  }

  @Override
  public long getContentBufferedPosition() {
    return delegate().getContentBufferedPosition();
  }

  @Override
  public AudioAttributes getAudioAttributes() {
    return delegate().getAudioAttributes();
  }

  @Override
  public int getAudioSessionId() {
    return delegate().getAudioSessionId();
  }

  @Override
  public void setVolume(float volume) {
    delegate().setVolume(volume);
  }

  @Override
  public float getVolume() {
    return delegate().getVolume();
  }

  @Override
  public void mute() {
    delegate().mute();
  }

  @Override
  public void unmute() {
    delegate().unmute();
  }

  @Override
  public VideoSize getVideoSize() {
    return delegate().getVideoSize();
  }

  @Override
  public Size getSurfaceSize() {
    return delegate().getSurfaceSize();
  }

  @Override
  public void clearVideoSurface() {
    delegate().clearVideoSurface();
  }

  @Override
  public void clearVideoSurface(Surface surface) {
    delegate().clearVideoSurface(surface);
  }

  @Override
  public void setVideoSurface(Surface surface) {
    delegate().setVideoSurface(surface);
  }

  @Override
  public void setVideoSurfaceHolder(SurfaceHolder surfaceHolder) {
    delegate().setVideoSurfaceHolder(surfaceHolder);
  }

  @Override
  public void clearVideoSurfaceHolder(SurfaceHolder surfaceHolder) {
    delegate().clearVideoSurfaceHolder(surfaceHolder);
  }

  @Override
  public void setVideoSurfaceView(SurfaceView surfaceView) {
    delegate().setVideoSurfaceView(surfaceView);
  }

  @Override
  public void clearVideoSurfaceView(SurfaceView surfaceView) {
    delegate().clearVideoSurfaceView(surfaceView);
  }

  @Override
  public void setVideoTextureView(TextureView textureView) {
    delegate().setVideoTextureView(textureView);
  }

  @Override
  public void clearVideoTextureView(TextureView textureView) {
    delegate().clearVideoTextureView(textureView);
  }

  @Override
  public CueGroup getCurrentCues() {
    return delegate().getCurrentCues();
  }

  @Override
  public DeviceInfo getDeviceInfo() {
    return delegate().getDeviceInfo();
  }

  @Override
  public int getDeviceVolume() {
    return delegate().getDeviceVolume();
  }

  @Override
  public boolean isDeviceMuted() {
    return delegate().isDeviceMuted();
  }

  @Override
  public void setDeviceVolume(int volume) {
    delegate().setDeviceVolume(volume);
  }

  @Override
  public void setDeviceVolume(int volume, int flags) {
    delegate().setDeviceVolume(volume, flags);
  }

  @Override
  public void increaseDeviceVolume() {
    delegate().increaseDeviceVolume();
  }

  @Override
  public void increaseDeviceVolume(int flags) {
    delegate().increaseDeviceVolume(flags);
  }

  @Override
  public void decreaseDeviceVolume() {
    delegate().decreaseDeviceVolume();
  }

  @Override
  public void decreaseDeviceVolume(int flags) {
    delegate().decreaseDeviceVolume(flags);
  }

  @Override
  public void setDeviceMuted(boolean muted) {
    delegate().setDeviceMuted(muted);
  }

  @Override
  public void setDeviceMuted(boolean muted, int flags) {
    delegate().setDeviceMuted(muted, flags);
  }

  @Override
  public void setAudioAttributes(AudioAttributes audioAttributes, boolean handleAudioFocus) {
    delegate().setAudioAttributes(audioAttributes, handleAudioFocus);
  }

}
