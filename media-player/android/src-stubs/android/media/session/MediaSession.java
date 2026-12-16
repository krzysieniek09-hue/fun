package android.media.session;

import android.content.Context;
import android.media.MediaMetadata;
import android.os.Bundle;

/** COMPILE-TIME STUB (API 21+) — never packaged into the APK. */
public final class MediaSession {
    public static final int FLAG_HANDLES_MEDIA_BUTTONS = 1 << 0;
    public static final int FLAG_HANDLES_TRANSPORT_CONTROLS = 1 << 1;

    public MediaSession(Context context, String tag) {}
    public void setCallback(Callback callback) {}
    public void setFlags(int flags) {}
    public void setActive(boolean active) {}
    public void setPlaybackState(PlaybackState state) {}
    public void setMetadata(MediaMetadata metadata) {}
    public Token getSessionToken() { return null; }
    public void release() {}

    public static final class Token {}

    public static abstract class Callback {
        public void onPlay() {}
        public void onPause() {}
        public void onSkipToNext() {}
        public void onSkipToPrevious() {}
        public void onStop() {}
        public void onSeekTo(long pos) {}
        public void onCustomAction(String action, Bundle extras) {}
    }
}
