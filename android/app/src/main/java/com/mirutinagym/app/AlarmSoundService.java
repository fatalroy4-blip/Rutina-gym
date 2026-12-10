package com.mirutinagym.app;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.os.*;

public final class AlarmSoundService extends Service {
    private MediaPlayer player; private PowerManager.WakeLock wakeLock;
    private final Handler handler = new Handler(Looper.getMainLooper());
    @Override public void onCreate() { super.onCreate(); AlarmScheduler.channels(this); }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        PendingIntent open = PendingIntent.getActivity(this, 2, new Intent(this, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(this, AlarmScheduler.CHANNEL).setSmallIcon(R.drawable.ic_alarm).setContentTitle("¡Descanso terminado!").setContentText(intent == null ? "Puedes continuar tu entrenamiento" : intent.getStringExtra("label")).setCategory(Notification.CATEGORY_ALARM).setContentIntent(open).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PUBLIC).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(42, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK); else startForeground(42, notification);
        release();
        wakeLock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MiRutina:RestChime"); wakeLock.acquire(10000);
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(playbackAttributes());
            android.content.res.AssetFileDescriptor afd = getResources().openRawResourceFd(R.raw.rest_alarm);
            player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength()); afd.close();
            player.setOnCompletionListener(p -> finish()); player.setOnErrorListener((p,w,e) -> { finish(); return true; });
            player.prepare(); player.start();
            getSharedPreferences("native_rest_alarms", MODE_PRIVATE).edit().putLong("lastPlaybackStartedAt", System.currentTimeMillis()).commit();
        } catch (Exception e) { finish(); }
        handler.postDelayed(this::finish, 8000);
        return START_NOT_STICKY;
    }
    static AudioAttributes playbackAttributes() { return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(); }
    private void finish() { release(); stopForeground(STOP_FOREGROUND_DETACH); stopSelf(); }
    private void release() { handler.removeCallbacksAndMessages(null); if (player != null) { player.release(); player = null; } if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); wakeLock = null; }
    @Override public void onDestroy() { release(); super.onDestroy(); }
    @Override public IBinder onBind(Intent intent) { return null; }
}
