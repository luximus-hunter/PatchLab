package app.patchlab.music.aidj;

import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

/**
 * Tracks live musical context from YouTube Music's MediaSession metadata, playback state,
 * and upcoming playback queue without collecting PII or fabricating missing fields.
 */
public final class DjContextEngine {

    public static final class TrackInfo {
        public final String mediaId;
        public final String title;
        public final String artist;
        public final String album;
        public final long durationMs;

        public TrackInfo(String mediaId, String title, String artist, String album, long durationMs) {
            this.mediaId = mediaId == null ? "" : mediaId;
            this.title = title == null ? "" : title;
            this.artist = artist == null ? "" : artist;
            this.album = album == null ? "" : album;
            this.durationMs = Math.max(0L, durationMs);
        }

        public boolean isValid() {
            return !title.isEmpty();
        }

        public String identityKey() {
            String t = title.toLowerCase(Locale.ROOT).trim();
            String a = artist.toLowerCase(Locale.ROOT).trim();
            if (!t.isEmpty()) return t + "|" + a;
            return mediaId;
        }

        @Override
        public String toString() {
            return artist.isEmpty() ? title : (title + " - " + artist);
        }
    }

    public static final class ContextSnapshot {
        public final TrackInfo current;
        public final TrackInfo previous;
        public final TrackInfo next;
        public final List<TrackInfo> recentHistory;
        public final int playbackState;
        public final long positionMs;
        public final int tracksPlayedInSession;
        public final String timeBucket;
        public final String resolvedLang;

        public ContextSnapshot(
                TrackInfo current,
                TrackInfo previous,
                TrackInfo next,
                List<TrackInfo> recentHistory,
                int playbackState,
                long positionMs,
                int tracksPlayedInSession,
                String timeBucket,
                String resolvedLang
        ) {
            this.current = current;
            this.previous = previous;
            this.next = next;
            this.recentHistory = recentHistory;
            this.playbackState = playbackState;
            this.positionMs = positionMs;
            this.tracksPlayedInSession = tracksPlayedInSession;
            this.timeBucket = timeBucket;
            this.resolvedLang = resolvedLang;
        }
    }

    private static final int MAX_HISTORY = 15;
    private static final int MAX_QUEUE = 8;

    private final Object lock = new Object();
    private TrackInfo currentTrack = null;
    private TrackInfo previousTrack = null;
    private final LinkedList<TrackInfo> recentHistory = new LinkedList<>();
    private final ArrayList<TrackInfo> upcomingQueue = new ArrayList<>();
    private int playbackState = PlaybackState.STATE_NONE;
    private long positionMs = 0L;
    private long lastStateUpdateMs = 0L;
    private float playbackSpeed = 1.0f;
    private int tracksPlayedInSession = 0;
    private long lastTrackChangeMs = 0L;
    private int rapidSkipCount = 0;

    /**
     * Updates current track from MediaMetadata. Returns true if this is a genuinely new track.
     */
    public boolean onMetadataChanged(MediaMetadata metadata) {
        if (metadata == null) return false;
        String title = DjSecurity.sanitizeMetadata(metadata.getString(MediaMetadata.METADATA_KEY_TITLE), 120);
        if (title.isEmpty()) {
            title = DjSecurity.sanitizeMetadata(metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE), 120);
        }
        String artist = DjSecurity.sanitizeMetadata(metadata.getString(MediaMetadata.METADATA_KEY_ARTIST), 100);
        if (artist.isEmpty()) {
            artist = DjSecurity.sanitizeMetadata(metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE), 100);
        }
        if (artist.isEmpty()) {
            artist = DjSecurity.sanitizeMetadata(metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST), 100);
        }
        String album = DjSecurity.sanitizeMetadata(metadata.getString(MediaMetadata.METADATA_KEY_ALBUM), 100);
        String mediaId = DjSecurity.sanitizeMetadata(metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID), 64);
        long duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION);

        if (title.isEmpty()) return false;
        TrackInfo incoming = new TrackInfo(mediaId, title, artist, album, duration);
        return updateTrack(incoming);
    }

    public boolean updateTrack(TrackInfo incoming) {
        if (incoming == null || !incoming.isValid()) return false;
        synchronized (lock) {
            if (currentTrack != null) {
                boolean sameTitle = currentTrack.title.equalsIgnoreCase(incoming.title);
                boolean sameKey = currentTrack.identityKey().equals(incoming.identityKey());
                // Also avoid duplicate trigger when artist/duration arrives 200ms after title-only metadata
                boolean metadataEnrichment = sameTitle && (currentTrack.artist.isEmpty() || incoming.artist.isEmpty()
                        || currentTrack.artist.equalsIgnoreCase(incoming.artist));
                if (sameKey || metadataEnrichment) {
                    String mergedArtist = !incoming.artist.isEmpty() ? incoming.artist : currentTrack.artist;
                    String mergedAlbum = !incoming.album.isEmpty() ? incoming.album : currentTrack.album;
                    String mergedId = !incoming.mediaId.isEmpty() ? incoming.mediaId : currentTrack.mediaId;
                    long mergedDur = incoming.durationMs > 0 ? incoming.durationMs : currentTrack.durationMs;
                    currentTrack = new TrackInfo(mergedId, incoming.title, mergedArtist, mergedAlbum, mergedDur);
                    return false;
                }
            }
            long now = System.currentTimeMillis();
            // Only count true frantic skips (< 3.5s apart) so normal manual song switching still triggers DJ
            if (lastTrackChangeMs > 0 && (now - lastTrackChangeMs) < 3_500L) {
                rapidSkipCount++;
            } else {
                rapidSkipCount = 0;
            }
            lastTrackChangeMs = now;

            if (currentTrack != null) {
                previousTrack = currentTrack;
                recentHistory.addFirst(currentTrack);
                while (recentHistory.size() > MAX_HISTORY) {
                    recentHistory.removeLast();
                }
            }
            currentTrack = incoming;
            tracksPlayedInSession++;
            positionMs = 0L;
            lastStateUpdateMs = now;
            return true;
        }
    }

    public void onPlaybackStateChanged(PlaybackState state) {
        if (state == null) return;
        synchronized (lock) {
            playbackState = state.getState();
            positionMs = Math.max(0L, state.getPosition());
            playbackSpeed = state.getPlaybackSpeed() > 0f ? state.getPlaybackSpeed() : 1.0f;
            lastStateUpdateMs = System.currentTimeMillis();
        }
    }

    public void onQueueChanged(List<?> rawQueue) {
        synchronized (lock) {
            upcomingQueue.clear();
            if (rawQueue == null || rawQueue.isEmpty()) return;
            for (Object item : rawQueue) {
                if (upcomingQueue.size() >= MAX_QUEUE) break;
                if (item instanceof MediaSession.QueueItem) {
                    MediaDescription desc = ((MediaSession.QueueItem) item).getDescription();
                    if (desc != null) {
                        String t = DjSecurity.sanitizeMetadata(desc.getTitle() != null ? desc.getTitle().toString() : "", 120);
                        String a = DjSecurity.sanitizeMetadata(desc.getSubtitle() != null ? desc.getSubtitle().toString() : "", 100);
                        String id = DjSecurity.sanitizeMetadata(desc.getMediaId(), 64);
                        if (!t.isEmpty()) {
                            upcomingQueue.add(new TrackInfo(id, t, a, "", 0L));
                        }
                    }
                }
            }
        }
    }

    public void setUpcomingQueueForTest(List<TrackInfo> queue) {
        synchronized (lock) {
            upcomingQueue.clear();
            if (queue != null) upcomingQueue.addAll(queue);
        }
    }

    public TrackInfo findNextTrack() {
        synchronized (lock) {
            if (upcomingQueue.isEmpty()) return null;
            if (currentTrack == null) return upcomingQueue.get(0);
            String curKey = currentTrack.identityKey();
            for (int i = 0; i < upcomingQueue.size(); i++) {
                if (upcomingQueue.get(i).identityKey().equals(curKey)) {
                    if (i + 1 < upcomingQueue.size()) {
                        return upcomingQueue.get(i + 1);
                    }
                    return null;
                }
            }
            TrackInfo first = upcomingQueue.get(0);
            return first.identityKey().equals(curKey) ? null : first;
        }
    }

    public boolean isPlaying() {
        synchronized (lock) {
            return playbackState == PlaybackState.STATE_PLAYING;
        }
    }

    /**
     * Returns true ONLY when the user explicitly paused/stopped playback or playback errored.
     * Transient streaming states (STATE_BUFFERING, STATE_CONNECTING, STATE_SKIPPING_TO_NEXT)
     * MUST NOT cancel an active or pending AI DJ intervention!
     */
    public boolean isExplicitlyPausedOrStopped() {
        synchronized (lock) {
            return playbackState == PlaybackState.STATE_PAUSED
                    || playbackState == PlaybackState.STATE_STOPPED
                    || playbackState == PlaybackState.STATE_ERROR;
        }
    }

    public long getEstimatedPositionMs() {
        synchronized (lock) {
            if (playbackState == PlaybackState.STATE_PLAYING && lastStateUpdateMs > 0) {
                long elapsed = Math.max(0L, System.currentTimeMillis() - lastStateUpdateMs);
                return positionMs + (long) (elapsed * playbackSpeed);
            }
            return positionMs;
        }
    }

    public int getRapidSkipCount() {
        synchronized (lock) {
            return rapidSkipCount;
        }
    }

    public ContextSnapshot snapshot() {
        synchronized (lock) {
            TrackInfo next = findNextTrack();
            List<TrackInfo> histCopy = Collections.unmodifiableList(new ArrayList<>(recentHistory));
            String bucket = DjSettings.isAllowLocalTime() ? computeTimeBucket() : "";
            String lang = resolveLanguage(currentTrack);
            return new ContextSnapshot(
                    currentTrack,
                    previousTrack,
                    next,
                    histCopy,
                    playbackState,
                    getEstimatedPositionMs(),
                    tracksPlayedInSession,
                    bucket,
                    lang
            );
        }
    }

    private static String computeTimeBucket() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour >= 5 && hour < 12) return "morning";
        if (hour >= 12 && hour < 18) return "afternoon";
        if (hour >= 18 && hour < 22) return "evening";
        return "late_night";
    }

    private static String resolveLanguage(TrackInfo track) {
        DjSettings.Language pref = DjSettings.getLanguage();
        if (pref == DjSettings.Language.ES) return "es";
        if (pref == DjSettings.Language.EN) return "en";
        String sys = Locale.getDefault().getLanguage();
        return "en".equalsIgnoreCase(sys) ? "en" : "es";
    }
}
