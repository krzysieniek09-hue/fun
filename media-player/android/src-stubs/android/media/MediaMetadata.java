package android.media;

import android.graphics.Bitmap;

/** COMPILE-TIME STUB (API 21+) — never packaged into the APK. */
public final class MediaMetadata {
    public static final String METADATA_KEY_TITLE = "android.media.metadata.TITLE";
    public static final String METADATA_KEY_ARTIST = "android.media.metadata.ARTIST";
    public static final String METADATA_KEY_ALBUM = "android.media.metadata.ALBUM";
    public static final String METADATA_KEY_ALBUM_ART = "android.media.metadata.ALBUM_ART";

    public static final class Builder {
        public Builder() {}
        public Builder putString(String key, String value) { return this; }
        public Builder putBitmap(String key, Bitmap value) { return this; }
        public MediaMetadata build() { return null; }
    }
}
