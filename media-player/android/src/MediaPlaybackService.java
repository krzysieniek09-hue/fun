package com.playwave.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Base64;

/**
 * Foreground media service powering Playwave's Android notification card,
 * lock-screen player, and Samsung One UI Now Bar / expanded media player.
 *
 * Supplies duration, live playback position, seek support, high-res artwork,
 * Playwave's monochrome emblem, and Shuffle + Like custom actions so One UI
 * renders the full 5-button expanded media layout and live seek bar.
 */
public class MediaPlaybackService extends Service {

    public interface ActionListener {
        void onMediaAction(String action);
    }

    private static final String CHANNEL_ID = "playwave_playback";
    private static final int NOTIF_ID = 1001;
    private static final int FLAG_IMMUTABLE = 0x04000000; // PendingIntent.FLAG_IMMUTABLE (API 23+)
    private static final int FGS_TYPE_MEDIA_PLAYBACK = 2; // ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK

    private static final String ACTION_UPDATE = "com.playwave.app.ACTION_UPDATE";
    private static final String ACTION_PREV = "com.playwave.app.ACTION_PREV";
    private static final String ACTION_TOGGLE = "com.playwave.app.ACTION_TOGGLE";
    private static final String ACTION_NEXT = "com.playwave.app.ACTION_NEXT";
    private static final String ACTION_SHUFFLE = "com.playwave.app.ACTION_SHUFFLE";
    private static final String ACTION_LIKE = "com.playwave.app.ACTION_LIKE";
    private static final String ACTION_STOP = "com.playwave.app.ACTION_STOP";

    private static final class MediaState {
        String title = "Playwave";
        String artist = "";
        String album = "";
        boolean playing = false;
        long positionMs = 0L;
        long durationMs = 0L;
        boolean shuffle = false;
        boolean liked = false;
        Bitmap cover = null;
        String coverDataUrl = null;
    }

    private static volatile ActionListener actionListener;
    private static volatile MediaPlaybackService activeInstance;
    private static final MediaState latest = new MediaState();

    private MediaSession mediaSession;
    private boolean isForeground = false;

    public static void setActionListener(ActionListener listener) {
        actionListener = listener;
    }

    public static void update(Context ctx, String title, String artist, String album,
            boolean playing, long positionMs, long durationMs,
            boolean shuffle, boolean liked, String coverDataUrl) {
        synchronized (latest) {
            latest.title = (title != null && title.length() > 0) ? title : "Playwave";
            latest.artist = artist != null ? artist : "";
            latest.album = album != null ? album : "";
            latest.playing = playing;
            latest.positionMs = Math.max(0L, positionMs);
            latest.durationMs = Math.max(0L, durationMs);
            latest.shuffle = shuffle;
            latest.liked = liked;
            if (coverDataUrl == null || coverDataUrl.length() == 0) {
                latest.coverDataUrl = null;
                latest.cover = null;
            } else if (!coverDataUrl.equals(latest.coverDataUrl)) {
                latest.coverDataUrl = coverDataUrl;
                latest.cover = decodeCover(coverDataUrl);
            }
        }

        MediaPlaybackService inst = activeInstance;
        if (inst != null) {
            inst.refreshNotification();
            return;
        }

        Intent intent = new Intent(ctx, MediaPlaybackService.class).setAction(ACTION_UPDATE);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                Context.class.getMethod("startForegroundService", Intent.class).invoke(ctx, intent);
            } else {
                ctx.startService(intent);
            }
        } catch (Exception e) {
            try {
                ctx.startService(intent);
            } catch (Exception ignored) {
            }
        }
    }

    public static void stop(Context ctx) {
        MediaPlaybackService inst = activeInstance;
        if (inst != null) {
            inst.shutdown();
            return;
        }
        try {
            ctx.stopService(new Intent(ctx, MediaPlaybackService.class));
        } catch (Exception ignored) {
        }
    }

    private static Bitmap decodeCover(String dataUrl) {
        try {
            int comma = dataUrl.indexOf(',');
            String b64 = comma >= 0 ? dataUrl.substring(comma + 1) : dataUrl;
            byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        } catch (Exception e) {
            return null;
        }
    }

    private int drawableRes(String name, int fallback) {
        try {
            int id = getResources().getIdentifier(name, "drawable", getPackageName());
            return id != 0 ? id : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        activeInstance = this;
        ensureChannel();
        initMediaSession();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_UPDATE;
        if (ACTION_STOP.equals(action)) {
            dispatchAction("stop");
            shutdown();
            return START_NOT_STICKY;
        }
        if (ACTION_PREV.equals(action)) {
            dispatchAction("prev");
        } else if (ACTION_TOGGLE.equals(action)) {
            dispatchAction("toggle");
        } else if (ACTION_NEXT.equals(action)) {
            dispatchAction("next");
        } else if (ACTION_SHUFFLE.equals(action)) {
            dispatchAction("shuffle");
        } else if (ACTION_LIKE.equals(action)) {
            dispatchAction("like");
        }
        refreshNotification();
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        shutdown();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        activeInstance = null;
        if (mediaSession != null) {
            try {
                mediaSession.setActive(false);
                mediaSession.release();
            } catch (Exception ignored) {
            }
            mediaSession = null;
        }
        super.onDestroy();
    }

    private void dispatchAction(String action) {
        ActionListener l = actionListener;
        if (l != null) l.onMediaAction(action);
    }

    private void shutdown() {
        isForeground = false;
        try {
            stopForeground(true);
        } catch (Exception ignored) {
        }
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_ID);
        } catch (Exception ignored) {
        }
        if (mediaSession != null) {
            try {
                mediaSession.setActive(false);
            } catch (Exception ignored) {
            }
        }
        stopSelf();
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Playback", 2); // IMPORTANCE_LOW
            ch.setShowBadge(false);
            ch.setLockscreenVisibility(1); // VISIBILITY_PUBLIC
            NotificationManager.class
                .getMethod("createNotificationChannel", NotificationChannel.class)
                .invoke(nm, ch);
        } catch (Exception ignored) {
        }
    }

    private void initMediaSession() {
        try {
            mediaSession = new MediaSession(this, "PlaywaveSession");
            mediaSession.setFlags(
                MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
            );
            mediaSession.setCallback(new MediaSession.Callback() {
                @Override public void onPlay() { dispatchAction("play"); }
                @Override public void onPause() { dispatchAction("pause"); }
                @Override public void onSkipToPrevious() { dispatchAction("prev"); }
                @Override public void onSkipToNext() { dispatchAction("next"); }
                @Override public void onStop() { dispatchAction("stop"); shutdown(); }
                @Override public void onSeekTo(long pos) {
                    dispatchAction("seek:" + Math.max(0L, pos));
                }
                @Override public void onCustomAction(String action, Bundle extras) {
                    if (ACTION_SHUFFLE.equals(action)) dispatchAction("shuffle");
                    else if (ACTION_LIKE.equals(action)) dispatchAction("like");
                }
            });
            mediaSession.setActive(true);
        } catch (Exception ignored) {
        }
    }

    private void refreshNotification() {
        String title;
        String artist;
        String album;
        boolean playing;
        long positionMs;
        long durationMs;
        boolean shuffle;
        boolean liked;
        Bitmap cover;
        synchronized (latest) {
            title = latest.title;
            artist = latest.artist;
            album = latest.album;
            playing = latest.playing;
            positionMs = latest.positionMs;
            durationMs = latest.durationMs;
            shuffle = latest.shuffle;
            liked = latest.liked;
            cover = latest.cover;
        }

        int shuffleIcon = drawableRes(
            shuffle ? "ic_action_shuffle_on" : "ic_action_shuffle",
            android.R.drawable.ic_menu_sort_by_size
        );
        int likeIcon = drawableRes(
            liked ? "ic_action_like_on" : "ic_action_like",
            android.R.drawable.btn_star_big_off
        );

        if (mediaSession != null) {
            try {
                MediaMetadata.Builder mb = new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                    .putString(MediaMetadata.METADATA_KEY_ALBUM, album);
                if (durationMs > 0L) {
                    mb.putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs);
                }
                if (cover != null) {
                    mb.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover);
                    mb.putBitmap(MediaMetadata.METADATA_KEY_ART, cover);
                }
                mediaSession.setMetadata(mb.build());

                long actions = PlaybackState.ACTION_PLAY
                    | PlaybackState.ACTION_PAUSE
                    | PlaybackState.ACTION_PLAY_PAUSE
                    | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                    | PlaybackState.ACTION_SKIP_TO_NEXT
                    | PlaybackState.ACTION_SEEK_TO
                    | PlaybackState.ACTION_STOP;
                PlaybackState.Builder pb = new PlaybackState.Builder()
                    .setActions(actions)
                    .setState(
                        playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        durationMs > 0L ? positionMs : PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                        playing ? 1.0f : 0.0f
                    );

                // Android 13+ / One UI expanded card slots: [Custom 0 = Shuffle, Prev, Play, Next, Custom 1 = Like]
                pb.addCustomAction(
                    new PlaybackState.CustomAction.Builder(
                        ACTION_SHUFFLE,
                        shuffle ? "Shuffle on" : "Shuffle",
                        shuffleIcon
                    ).build()
                );
                pb.addCustomAction(
                    new PlaybackState.CustomAction.Builder(
                        ACTION_LIKE,
                        liked ? "Liked" : "Like",
                        likeIcon
                    ).build()
                );

                mediaSession.setPlaybackState(pb.build());
                mediaSession.setActive(true);
            } catch (Exception ignored) {
            }
        }

        Notification notif = buildNotification(title, artist, playing, shuffle, liked, shuffleIcon, likeIcon, cover);
        if (notif == null) return;

        if (playing || !isForeground) {
            startAsForeground(notif);
            if (!playing) {
                try {
                    stopForeground(false);
                    isForeground = false;
                } catch (Exception ignored) {
                }
            }
        } else {
            try {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) nm.notify(NOTIF_ID, notif);
            } catch (Exception ignored) {
            }
        }
    }

    private void startAsForeground(Notification notif) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                Service.class
                    .getMethod("startForeground", int.class, Notification.class, int.class)
                    .invoke(this, NOTIF_ID, notif, FGS_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIF_ID, notif);
            }
            isForeground = true;
        } catch (Exception e) {
            try {
                startForeground(NOTIF_ID, notif);
                isForeground = true;
            } catch (Exception ignored) {
            }
        }
    }

    private PendingIntent serviceAction(String action, int reqCode) {
        Intent i = new Intent(this, MediaPlaybackService.class).setAction(action);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= FLAG_IMMUTABLE;
        return PendingIntent.getService(this, reqCode, i, flags);
    }

    private Notification buildNotification(String title, String artist, boolean playing,
            boolean shuffle, boolean liked, int shuffleIcon, int likeIcon, Bitmap cover) {
        try {
            Notification.Builder b = new Notification.Builder(this);
            if (Build.VERSION.SDK_INT >= 26) {
                try {
                    Notification.Builder.class
                        .getMethod("setChannelId", String.class)
                        .invoke(b, CHANNEL_ID);
                    Notification.Builder.class
                        .getMethod("setColorized", boolean.class)
                        .invoke(b, true);
                } catch (Exception ignored) {
                }
            }

            Intent openIntent = new Intent(this, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int openFlags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) openFlags |= FLAG_IMMUTABLE;
            PendingIntent openPi = PendingIntent.getActivity(this, 0, openIntent, openFlags);

            int smallIcon = drawableRes("ic_stat_playwave", android.R.drawable.ic_media_play);
            b.setSmallIcon(smallIcon);
            b.setContentTitle(title);
            b.setContentText(artist);
            b.setContentIntent(openPi);
            b.setOngoing(playing);
            if (cover != null) b.setLargeIcon(cover);

            try {
                Notification.Builder.class.getMethod("setShowWhen", boolean.class).invoke(b, false);
                Notification.Builder.class.getMethod("setVisibility", int.class).invoke(b, 1); // VISIBILITY_PUBLIC
            } catch (Exception ignored) {
            }

            // 5 notification actions for older Android fallback alongside MediaSession CustomActions
            b.addAction(shuffleIcon, shuffle ? "Shuffle on" : "Shuffle", serviceAction(ACTION_SHUFFLE, 4));
            b.addAction(android.R.drawable.ic_media_previous, "Previous", serviceAction(ACTION_PREV, 1));
            b.addAction(
                playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                playing ? "Pause" : "Play",
                serviceAction(ACTION_TOGGLE, 2)
            );
            b.addAction(android.R.drawable.ic_media_next, "Next", serviceAction(ACTION_NEXT, 3));
            b.addAction(likeIcon, liked ? "Liked" : "Like", serviceAction(ACTION_LIKE, 5));

            if (mediaSession != null) {
                try {
                    Class<?> mediaStyleCls = Class.forName("android.app.Notification$MediaStyle");
                    Object style = mediaStyleCls.getConstructor().newInstance();
                    mediaStyleCls
                        .getMethod("setMediaSession", MediaSession.Token.class)
                        .invoke(style, mediaSession.getSessionToken());
                    mediaStyleCls
                        .getMethod("setShowActionsInCompactView", int[].class)
                        .invoke(style, (Object) new int[] { 1, 2, 3 });
                    Notification.Builder.class
                        .getMethod("setStyle", Class.forName("android.app.Notification$Style"))
                        .invoke(b, style);
                } catch (Exception ignored) {
                }
            }

            return b.build();
        } catch (Exception e) {
            return null;
        }
    }
}
