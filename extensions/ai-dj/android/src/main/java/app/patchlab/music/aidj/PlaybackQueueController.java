package app.patchlab.music.aidj;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Manages the AI DJ's validated planned track block and performs authorized playback handoff
 * inside YouTube Music via internal `Intent.ACTION_VIEW` targeted strictly at this app's package.
 * Never alters YouTube Music's private obfuscated manual queue directly without user opt-in.
 */
public final class PlaybackQueueController {
    private static final String TAG = "PatchLabAiDjQueue";

    private final Deque<MusicCandidateRetrieval.CandidateTrack> plannedQueue = new ArrayDeque<>();

    public synchronized void replacePlannedBlock(List<MusicCandidateRetrieval.CandidateTrack> validated) {
        plannedQueue.clear();
        if (validated != null) {
            for (MusicCandidateRetrieval.CandidateTrack c : validated) {
                if (c != null && MusicCandidateRetrieval.isValidVideoId(c.videoId)) {
                    plannedQueue.addLast(c);
                }
            }
        }
    }

    public synchronized void clear() {
        plannedQueue.clear();
    }

    public synchronized int size() {
        return plannedQueue.size();
    }

    public synchronized MusicCandidateRetrieval.CandidateTrack peekNext() {
        return plannedQueue.peekFirst();
    }

    public synchronized List<MusicCandidateRetrieval.CandidateTrack> snapshot() {
        return new ArrayList<>(plannedQueue);
    }

    /**
     * Launches the next validated track from the AI DJ planned block inside YouTube Music.
     * Returns the track launched, or null if queue is empty / automation disabled.
     */
    public synchronized MusicCandidateRetrieval.CandidateTrack playNextPlannedTrack(Context ctx) {
        if (ctx == null || !DjSettings.isAllowQueueAutomation()) return null;
        while (!plannedQueue.isEmpty()) {
            MusicCandidateRetrieval.CandidateTrack next = plannedQueue.pollFirst();
            if (next == null || !MusicCandidateRetrieval.isValidVideoId(next.videoId)) continue;
            if (launchVideoIdInYtm(ctx, next.videoId)) {
                Log.i(TAG, "Playing validated DJ track: " + next.title + " - " + next.artist + " (" + next.videoId + ")");
                return next;
            }
        }
        return null;
    }

    public static boolean launchVideoIdInYtm(Context ctx, String videoId) {
        if (ctx == null || !MusicCandidateRetrieval.isValidVideoId(videoId)) return false;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/watch?v=" + videoId));
            intent.setPackage(ctx.getPackageName());
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            ctx.startActivity(intent);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "Failed to hand off track " + videoId + ": " + t.getClass().getSimpleName());
            return false;
        }
    }
}
