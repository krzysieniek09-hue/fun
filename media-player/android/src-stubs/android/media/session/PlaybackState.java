package android.media.session;

/** COMPILE-TIME STUB (API 21+) — never packaged into the APK. */
public final class PlaybackState {
    public static final int STATE_STOPPED = 1;
    public static final int STATE_PAUSED = 2;
    public static final int STATE_PLAYING = 3;
    public static final long PLAYBACK_POSITION_UNKNOWN = -1L;

    public static final long ACTION_STOP = 1L << 0;
    public static final long ACTION_PAUSE = 1L << 1;
    public static final long ACTION_PLAY = 1L << 2;
    public static final long ACTION_SKIP_TO_PREVIOUS = 1L << 4;
    public static final long ACTION_SKIP_TO_NEXT = 1L << 5;
    public static final long ACTION_SEEK_TO = 1L << 8;
    public static final long ACTION_PLAY_PAUSE = 1L << 9;

    public static final class CustomAction {
        public static final class Builder {
            public Builder(String action, CharSequence name, int icon) {}
            public CustomAction build() { return null; }
        }
    }

    public static final class Builder {
        public Builder() {}
        public Builder setActions(long capabilities) { return this; }
        public Builder setState(int state, long position, float playbackSpeed) { return this; }
        public Builder addCustomAction(CustomAction customAction) { return this; }
        public PlaybackState build() { return null; }
    }
}
