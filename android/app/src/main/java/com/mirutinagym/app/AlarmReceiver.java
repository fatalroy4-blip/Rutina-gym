package com.mirutinagym.app;
import android.content.*;
public final class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String key = i.getStringExtra("key"); long ends = i.getLongExtra("ends", 0);
        if (key == null || !AlarmScheduler.consume(c, key, ends)) return;
        Intent service = new Intent(c, AlarmSoundService.class).putExtra("label", i.getStringExtra("label"));
        try { c.startForegroundService(service); } catch (RuntimeException e) { android.util.Log.w("MiRutina", "El sistema bloqueó el sonido", e); }
    }
}
