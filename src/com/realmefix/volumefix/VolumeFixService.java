package com.realmefix.volumefix;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.DynamicsProcessing;
import android.media.audiofx.LoudnessEnhancer;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;

import java.util.List;
import java.util.Locale;

public class VolumeFixService extends Service {
    public static final String ACTION_START = "com.realmefix.volumefix.ACTION_START";
    public static final String ACTION_STOP = "com.realmefix.volumefix.ACTION_STOP";
    public static final String ACTION_UPDATE = "com.realmefix.volumefix.ACTION_UPDATE";

    private static final String CHANNEL_ID = "realme_volume_fix_channel";
    private static final int NOTIFICATION_ID = 1001;
    private static final String VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION";

    public static volatile boolean isRunning = false;
    public static volatile String lastStatus = "Stopped";
    public static volatile int currentVolume = 0;
    public static volatile int maxVolume = 16;
    public static volatile int appliedGainMb = 0;

    private static volatile StatusListener statusListener;

    private AudioManager audioManager;
    private DynamicsProcessing dynamicsProcessing;
    private LoudnessEnhancer loudnessEnhancer;
    private BroadcastReceiver volumeReceiver;
    private BroadcastReceiver sessionReceiver;
    private AudioManager.AudioPlaybackCallback playbackCallback;
    private ContentObserver settingsObserver;
    private NotificationManager notificationManager;
    private Handler mainHandler;
    private boolean receiversRegistered = false;

    public interface StatusListener {
        void onStatusChanged();
    }

    public static void setStatusListener(StatusListener listener) {
        statusListener = listener;
    }

    public static int computeGainMb(int currentVol, int maxVol, int maxBoostDb, boolean adaptive) {
        if (currentVol <= 0 || maxVol <= 0 || maxBoostDb <= 0) {
            return 0;
        }
        int maxGainMb = maxBoostDb * 100;
        if (!adaptive) {
            return maxGainMb;
        }
        float ratio = (float) currentVol / (float) maxVol;
        if (ratio <= 0.65f) {
            return maxGainMb;
        }
        if (ratio >= 0.95f) {
            return 0;
        }
        float scale = (0.95f - ratio) / (0.95f - 0.65f);
        return Math.round(maxGainMb * scale);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        mainHandler = new Handler(Looper.getMainLooper());
        createNotificationChannel();
        refreshCurrentVolume();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;
        if (ACTION_STOP.equals(action)) {
            Prefs.setEnabled(this, false);
            shutdownEnhancer();
            unregisterVolumeListeners();
            isRunning = false;
            appliedGainMb = 0;
            lastStatus = "Stopped by user";
            notifyUi();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!isRunning) {
            isRunning = true;
            Prefs.setEnabled(this, true);
            startForeground(NOTIFICATION_ID, buildNotification());
            initEnhancer();
            registerVolumeListeners();
        }

        applyVolumeGain(true);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        isRunning = false;
        appliedGainMb = 0;
        unregisterVolumeListeners();
        shutdownEnhancer();
        notifyUi();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void initEnhancer() {
        shutdownEnhancer();
        try {
            DynamicsProcessing.Config config = new DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    false, 0,
                    false, 0,
                    false, 0,
                    true
            )
                    .setPreferredFrameDuration(10.0f)
                    .setInputGainAllChannelsTo(0.0f)
                    .setLimiterAllChannelsTo(new DynamicsProcessing.Limiter(
                            true,
                            true,
                            0,
                            1.0f,
                            60.0f,
                            10.0f,
                            -1.0f,
                            0.0f
                    ))
                    .build();
            dynamicsProcessing = new DynamicsProcessing(0, 0, config);
            dynamicsProcessing.setEnabled(true);
            lastStatus = "Global DSP + Limiter active on session 0";
            return;
        } catch (Throwable t) {
            if (dynamicsProcessing != null) {
                try {
                    dynamicsProcessing.release();
                } catch (Throwable ignored) {
                }
                dynamicsProcessing = null;
            }
            lastStatus = "DSP unavailable, trying LoudnessEnhancer: " + safeMsg(t);
        }

        try {
            loudnessEnhancer = new LoudnessEnhancer(0);
            loudnessEnhancer.setEnabled(true);
            lastStatus = "LoudnessEnhancer active on global session 0";
        } catch (Throwable t) {
            loudnessEnhancer = null;
            lastStatus = "Enhancer init failed: " + safeMsg(t);
        }
    }

    private void shutdownEnhancer() {
        if (dynamicsProcessing != null) {
            try {
                dynamicsProcessing.setInputGainAllChannelsTo(0.0f);
                dynamicsProcessing.setEnabled(false);
            } catch (Throwable ignored) {
            }
            try {
                dynamicsProcessing.release();
            } catch (Throwable ignored) {
            }
            dynamicsProcessing = null;
        }
        if (loudnessEnhancer != null) {
            try {
                loudnessEnhancer.setTargetGain(0);
                loudnessEnhancer.setEnabled(false);
            } catch (Throwable ignored) {
            }
            try {
                loudnessEnhancer.release();
            } catch (Throwable ignored) {
            }
            loudnessEnhancer = null;
        }
    }

    private void refreshCurrentVolume() {
        if (audioManager == null) {
            return;
        }
        try {
            currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        } catch (Throwable t) {
            lastStatus = "Volume read failed: " + safeMsg(t);
        }
    }

    private void applyVolumeGain(boolean forceReinit) {
        refreshCurrentVolume();
        int boostDb = Prefs.getBoostDb(this);
        boolean adaptive = Prefs.isAdaptiveMode(this);
        int gainMb = computeGainMb(currentVolume, maxVolume, boostDb, adaptive);
        float gainDb = gainMb / 100.0f;

        if (dynamicsProcessing == null && loudnessEnhancer == null && forceReinit && isRunning) {
            initEnhancer();
        }

        if (dynamicsProcessing != null) {
            try {
                dynamicsProcessing.setInputGainAllChannelsTo(gainDb);
                if (!dynamicsProcessing.getEnabled()) {
                    dynamicsProcessing.setEnabled(true);
                }
                appliedGainMb = gainMb;
                lastStatus = String.format(
                        Locale.US,
                        "Global DSP + Limiter (%s): %s at vol %d/%d",
                        adaptive ? "adaptive" : "all vols",
                        formatDb(gainMb),
                        currentVolume,
                        maxVolume
                );
            } catch (Throwable t) {
                appliedGainMb = 0;
                lastStatus = "DSP apply failed: " + safeMsg(t);
                if (forceReinit) {
                    shutdownEnhancer();
                }
            }
        } else if (loudnessEnhancer != null) {
            try {
                loudnessEnhancer.setTargetGain(gainMb);
                if (!loudnessEnhancer.getEnabled()) {
                    loudnessEnhancer.setEnabled(true);
                }
                appliedGainMb = gainMb;
                lastStatus = String.format(
                        Locale.US,
                        "LoudnessEnhancer (%s): %s at vol %d/%d",
                        adaptive ? "adaptive" : "all vols",
                        formatDb(gainMb),
                        currentVolume,
                        maxVolume
                );
            } catch (Throwable t) {
                appliedGainMb = 0;
                lastStatus = "Apply failed: " + safeMsg(t);
                if (forceReinit) {
                    shutdownEnhancer();
                }
            }
        } else {
            appliedGainMb = 0;
        }

        if (notificationManager != null && isRunning) {
            notificationManager.notify(NOTIFICATION_ID, buildNotification());
        }
        notifyUi();
    }

    private void registerVolumeListeners() {
        if (receiversRegistered) {
            return;
        }
        volumeReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent != null && VOLUME_CHANGED_ACTION.equals(intent.getAction())) {
                    applyVolumeGain(false);
                }
            }
        };
        IntentFilter filter = new IntentFilter(VOLUME_CHANGED_ACTION);
        registerReceiver(volumeReceiver, filter);

        settingsObserver = new ContentObserver(mainHandler) {
            @Override
            public void onChange(boolean selfChange, Uri uri) {
                applyVolumeGain(false);
            }
        };
        getContentResolver().registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                settingsObserver
        );

        sessionReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent != null && AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(intent.getAction())) {
                    applyVolumeGain(true);
                }
            }
        };
        IntentFilter sessionFilter = new IntentFilter(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
        registerReceiver(sessionReceiver, sessionFilter);

        if (audioManager != null) {
            playbackCallback = new AudioManager.AudioPlaybackCallback() {
                @Override
                public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) {
                    if (isRunning) {
                        applyVolumeGain(true);
                    }
                }
            };
            audioManager.registerAudioPlaybackCallback(playbackCallback, mainHandler);
        }
        receiversRegistered = true;
    }

    private void unregisterVolumeListeners() {
        if (!receiversRegistered) {
            return;
        }
        try {
            if (volumeReceiver != null) {
                unregisterReceiver(volumeReceiver);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (sessionReceiver != null) {
                unregisterReceiver(sessionReceiver);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (playbackCallback != null && audioManager != null) {
                audioManager.unregisterAudioPlaybackCallback(playbackCallback);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (settingsObserver != null) {
                getContentResolver().unregisterContentObserver(settingsObserver);
            }
        } catch (Throwable ignored) {
        }
        volumeReceiver = null;
        sessionReceiver = null;
        playbackCallback = null;
        settingsObserver = null;
        receiversRegistered = false;
    }

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Realme Volume Fix",
                NotificationManager.IMPORTANCE_LOW
        );
        channel.setDescription("Keeps adaptive loudness boost active for low/mid media volume");
        channel.setShowBadge(false);
        if (notificationManager != null) {
            notificationManager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent contentIntent = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent stopIntent = new Intent(this, VolumeFixService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPendingIntent = PendingIntent.getService(
                this,
                1,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String contentText = String.format(
                Locale.US,
                "Boost %s  |  Media vol %d/%d",
                formatDb(appliedGainMb),
                currentVolume,
                maxVolume
        );

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("Realme Volume Fix active")
                .setContentText(contentText)
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(
                        null,
                        "Stop",
                        stopPendingIntent
                ).build())
                .build();
    }

    private void notifyUi() {
        final StatusListener listener = statusListener;
        if (listener == null) {
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            listener.onStatusChanged();
        } else if (mainHandler != null) {
            mainHandler.post(listener::onStatusChanged);
        }
    }

    public static String formatDb(int millibels) {
        return String.format(Locale.US, "+%.1f dB", millibels / 100.0f);
    }

    private static String safeMsg(Throwable t) {
        String msg = t.getMessage();
        if (msg == null || msg.trim().isEmpty()) {
            return t.getClass().getSimpleName();
        }
        return msg;
    }
}
