package com.vezir.locationalarm.platform.audio;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import com.vezir.locationalarm.domain.model.AudioPolicy;
import java.io.File;

/**
 * Kulaklik tespiti (BLUETOOTH_CONNECT izni GEREKMEZ - API 23+ AudioManager.getDevices),
 * player-bazli fade-in (sistem ses seviyesini bozmaz), iki asamali kulaklik -> hoparlor
 * guvenlik agi ve titresim yonetimi.
 */
public final class AudioRouteHelper {

    public interface StageListener {
        void onStageChanged(boolean headsetStage, boolean speakerStage, boolean vibrateOnly);
    }

    private final Context context;
    private final AudioManager audioManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaPlayer mediaPlayer;
    private Vibrator vibrator;
    private Object focusRequest;
    private Runnable fadeRunnable;
    private Runnable safetyNetRunnable;
    private boolean playing;
    private boolean headsetStage;

    public AudioRouteHelper(Context context) {
        this.context = context.getApplicationContext();
        this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
    }

    public boolean isHeadsetConnected() {
        if (audioManager == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= 23) {
            return Api23Impl.hasHeadsetOutput(audioManager);
        }
        return isWiredHeadsetLegacy(audioManager);
    }

    @SuppressWarnings("deprecation")
    private static boolean isWiredHeadsetLegacy(AudioManager am) {
        return am.isWiredHeadsetOn() || am.isBluetoothA2dpOn();
    }

    public void startAlarm(AudioPolicy policy,
                           boolean vibrateEnabled,
                           boolean headsetSafetyEnabled,
                           int headsetSafetySec,
                           boolean fadeInEnabled,
                           int fadeInSec,
                           String customRingtonePath,
                           final StageListener stageListener) {
        stop();
        playing = true;
        AudioPolicy eff = policy != null ? policy : AudioPolicy.SPEAKER_AND_VIBRATE;

        // Bildirim turu "Sadece ses" ise titresim kapali; "Sadece titresim" ise ses hic acilmaz.
        if (vibrateEnabled || eff == AudioPolicy.VIBRATE_ONLY) {
            startVibrationLoop(true);
        }

        if (eff == AudioPolicy.VIBRATE_ONLY) {
            headsetStage = false;
            if (stageListener != null) {
                stageListener.onStageChanged(false, false, true);
            }
            return;
        }

        final boolean useHeadsetFirst = (eff == AudioPolicy.HEADSET_FIRST) && isHeadsetConnected();
        headsetStage = useHeadsetFirst;
        final String ringPath = customRingtonePath;
        final boolean fade = fadeInEnabled;
        final int fadeSec = Math.max(5, fadeInSec);

        startPlayer(useHeadsetFirst, fade, fadeSec, ringPath);
        if (stageListener != null) {
            stageListener.onStageChanged(useHeadsetFirst, !useHeadsetFirst, false);
        }

        if (useHeadsetFirst && headsetSafetyEnabled) {
            safetyNetRunnable = new Runnable() {
                @Override
                public void run() {
                    if (!playing) {
                        return;
                    }
                    headsetStage = false;
                    stopPlayerOnly();
                    // Guvenlik agi: hoparlore (USAGE_ALARM) gec
                    startPlayer(false, false, 0, ringPath);
                    if (stageListener != null) {
                        stageListener.onStageChanged(false, true, false);
                    }
                }
            };
            handler.postDelayed(safetyNetRunnable, Math.max(10, headsetSafetySec) * 1000L);
        }
    }

    public void gentleVibrateOnce() {
        Vibrator v = getVibrator();
        if (v == null || !v.hasVibrator()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            Api26Impl.vibrateOneShot(v, 350L);
        } else {
            vibrateLegacy(v, 350L);
        }
    }

    public boolean isHeadsetStage() {
        return headsetStage;
    }

    public void stop() {
        playing = false;
        headsetStage = false;
        if (safetyNetRunnable != null) {
            handler.removeCallbacks(safetyNetRunnable);
            safetyNetRunnable = null;
        }
        stopPlayerOnly();
        stopVibration();
        abandonAudioFocus();
    }

    private void startPlayer(boolean headsetMediaStream, boolean fadeIn, int fadeInSec, String customPath) {
        try {
            Uri uri = resolveRingtoneUri(customPath);
            mediaPlayer = new MediaPlayer();
            if (Build.VERSION.SDK_INT >= 21) {
                int usage = headsetMediaStream
                        ? AudioAttributes.USAGE_MEDIA
                        : AudioAttributes.USAGE_ALARM;
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                mediaPlayer.setAudioAttributes(attrs);
                requestAudioFocus(attrs);
            } else {
                setLegacyStream(mediaPlayer, headsetMediaStream);
                requestAudioFocusLegacy(headsetMediaStream);
            }
            mediaPlayer.setDataSource(context, uri);
            mediaPlayer.setLooping(true);
            mediaPlayer.prepare();

            if (fadeIn && fadeInSec > 0) {
                mediaPlayer.setVolume(0.08f, 0.08f);
                startFadeIn(fadeInSec);
            } else {
                mediaPlayer.setVolume(1.0f, 1.0f);
            }
            mediaPlayer.start();
        } catch (Exception e) {
            // Ozel ses dosyasi bozuksa varsayilan sistem alarm sesine dus
            if (customPath != null && !customPath.isEmpty()) {
                stopPlayerOnly();
                startPlayer(headsetMediaStream, fadeIn, fadeInSec, null);
            }
        }
    }

    private void startFadeIn(final int fadeInSec) {
        final long startMs = System.currentTimeMillis();
        final long durationMs = fadeInSec * 1000L;
        fadeRunnable = new Runnable() {
            @Override
            public void run() {
                if (!playing || mediaPlayer == null) {
                    return;
                }
                long elapsed = System.currentTimeMillis() - startMs;
                float frac = Math.min(1.0f, Math.max(0.08f, (float) elapsed / (float) durationMs));
                try {
                    mediaPlayer.setVolume(frac, frac);
                } catch (Exception ignored) {
                    return;
                }
                if (elapsed < durationMs) {
                    handler.postDelayed(this, 250L);
                }
            }
        };
        handler.postDelayed(fadeRunnable, 250L);
    }

    private void stopPlayerOnly() {
        if (fadeRunnable != null) {
            handler.removeCallbacks(fadeRunnable);
            fadeRunnable = null;
        }
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
            } catch (Exception ignored) {
            }
            try {
                mediaPlayer.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
        }
    }

    private Uri resolveRingtoneUri(String customPath) {
        if (customPath != null && !customPath.isEmpty()) {
            File f = new File(customPath);
            if (f.exists() && f.length() > 0) {
                return Uri.fromFile(f);
            }
        }
        Uri def = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (def == null) {
            def = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        }
        if (def == null) {
            def = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
        }
        return def;
    }

    private Vibrator getVibrator() {
        if (vibrator != null) {
            return vibrator;
        }
        if (Build.VERSION.SDK_INT >= 31) {
            vibrator = Api31Impl.getVibrator(context);
        } else {
            vibrator = getLegacyVibrator(context);
        }
        return vibrator;
    }

    @SuppressWarnings("deprecation")
    private static Vibrator getLegacyVibrator(Context ctx) {
        return (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
    }

    private void startVibrationLoop(boolean alarmPattern) {
        Vibrator v = getVibrator();
        if (v == null || !v.hasVibrator()) {
            return;
        }
        long[] pattern = alarmPattern ? new long[]{0, 600, 400, 600, 600} : new long[]{0, 250, 250};
        if (Build.VERSION.SDK_INT >= 26) {
            Api26Impl.vibrateWaveform(v, pattern, 0);
        } else {
            vibrateLegacyPattern(v, pattern, 0);
        }
    }

    private void stopVibration() {
        if (vibrator != null) {
            try {
                vibrator.cancel();
            } catch (Exception ignored) {
            }
        }
    }

    private void requestAudioFocus(AudioAttributes attrs) {
        if (audioManager == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            focusRequest = Api26Impl.requestFocus(audioManager, attrs);
        } else {
            requestAudioFocusLegacy(false);
        }
    }

    @SuppressWarnings("deprecation")
    private void requestAudioFocusLegacy(boolean media) {
        if (audioManager != null) {
            int stream = media ? AudioManager.STREAM_MUSIC : AudioManager.STREAM_ALARM;
            audioManager.requestAudioFocus(null, stream, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
        }
    }

    @SuppressWarnings("deprecation")
    private void abandonAudioFocus() {
        if (audioManager == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && focusRequest != null) {
            Api26Impl.abandonFocus(audioManager, focusRequest);
            focusRequest = null;
        } else {
            audioManager.abandonAudioFocus(null);
        }
    }

    @SuppressWarnings("deprecation")
    private static void setLegacyStream(MediaPlayer mp, boolean media) {
        mp.setAudioStreamType(media ? AudioManager.STREAM_MUSIC : AudioManager.STREAM_ALARM);
    }

    @SuppressWarnings("deprecation")
    private static void vibrateLegacy(Vibrator v, long ms) {
        v.vibrate(ms);
    }

    @SuppressWarnings("deprecation")
    private static void vibrateLegacyPattern(Vibrator v, long[] pattern, int repeat) {
        v.vibrate(pattern, repeat);
    }

    private static final class Api23Impl {
        static boolean hasHeadsetOutput(AudioManager am) {
            if (Build.VERSION.SDK_INT >= 23) {
                AudioDeviceInfo[] devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
                if (devices == null) {
                    return false;
                }
                for (int i = 0; i < devices.length; i++) {
                    int type = devices[i].getType();
                    if (type == AudioDeviceInfo.TYPE_WIRED_HEADSET
                            || type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                            || type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                            || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                            || type == AudioDeviceInfo.TYPE_USB_HEADSET) {
                        return true;
                    }
                    if (Build.VERSION.SDK_INT >= 31 && type == AudioDeviceInfo.TYPE_BLE_HEADSET) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    private static final class Api26Impl {
        static void vibrateOneShot(Vibrator v, long ms) {
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        }

        static void vibrateWaveform(Vibrator v, long[] pattern, int repeat) {
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createWaveform(pattern, repeat));
            }
        }

        static Object requestFocus(AudioManager am, AudioAttributes attrs) {
            if (Build.VERSION.SDK_INT >= 26) {
                AudioFocusRequest req = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                        .setAudioAttributes(attrs)
                        .setWillPauseWhenDucked(false)
                        .build();
                am.requestAudioFocus(req);
                return req;
            }
            return null;
        }

        static void abandonFocus(AudioManager am, Object req) {
            if (Build.VERSION.SDK_INT >= 26 && req instanceof AudioFocusRequest) {
                am.abandonAudioFocusRequest((AudioFocusRequest) req);
            }
        }
    }

    private static final class Api31Impl {
        static Vibrator getVibrator(Context ctx) {
            if (Build.VERSION.SDK_INT >= 31) {
                VibratorManager vm = (VibratorManager) ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (vm != null) {
                    return vm.getDefaultVibrator();
                }
            }
            return null;
        }
    }
}
