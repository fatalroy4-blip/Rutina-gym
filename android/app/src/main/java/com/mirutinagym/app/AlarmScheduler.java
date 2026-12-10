package com.mirutinagym.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import org.json.*;
import java.util.*;

/** System alarm clocks survive WebView suspension and process death. No polling service. */
public final class AlarmScheduler {
    static final String CHANNEL = "rest_alarm_v1";
    private static final String PREFS = "native_rest_alarms";
    private static final Object LOCK = new Object();
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Fin del descanso", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("Aviso del cronómetro de descanso; el sonido usa el volumen multimedia.");
        // Playback is handled by a short media-playback service to use Android's media volume.
        channel.setSound(null, null);
        channel.enableVibration(true);
        channel.setVibrationPattern(new long[]{0, 180, 100, 180});
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(channel);
    }
    static boolean exactAllowed(Context c) { return Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms(); }
    static boolean notificationAllowed(Context c) { return c.getSystemService(NotificationManager.class).areNotificationsEnabled() && (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED); }
    static boolean channelAllowed(Context c) { NotificationChannel channel = c.getSystemService(NotificationManager.class).getNotificationChannel(CHANNEL); return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE; }
    static boolean ready(Context c) { return exactAllowed(c) && notificationAllowed(c) && channelAllowed(c); }
    static String status(Context c) {
        channels(c);
        try { return new JSONObject().put("ready", ready(c)).put("exact", exactAllowed(c)).put("notifications", notificationAllowed(c)).put("channel", channelAllowed(c)).toString(); }
        catch (JSONException e) { return "{}"; }
    }
    private static JSONObject read(Context c) { try { return new JSONObject(prefs(c).getString("scheduled", "{}")); } catch (JSONException e) { return new JSONObject(); } }
    private static int code(Context c, String key) {
        SharedPreferences p = prefs(c);
        int existing = p.getInt("code:" + key, 0);
        if (existing > 0) return existing;
        int next = p.getInt("next_code", 100);
        p.edit().putInt("code:" + key, next).putInt("next_code", next + 1).commit();
        return next;
    }
    private static PendingIntent operation(Context c, String key, long ends, String label) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction("com.mirutinagym.REST").putExtra("key", key).putExtra("ends", ends).putExtra("label", label);
        return PendingIntent.getBroadcast(c, code(c, key), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private static void cancel(Context c, String key) { c.getSystemService(AlarmManager.class).cancel(operation(c, key, 0, "")); }
    @android.annotation.SuppressLint({"ScheduleExactAlarm", "MissingPermission"})
    private static void schedule(Context c, String key, long ends, String label) {
        PendingIntent show = PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        c.getSystemService(AlarmManager.class).setAlarmClock(new AlarmManager.AlarmClockInfo(ends, show), operation(c, key, ends, label));
    }
    static void sync(Context c, String input, boolean sound) {
        synchronized (LOCK) {
            try {
                JSONArray incoming = new JSONArray(input);
                JSONObject previous = read(c), desired = new JSONObject();
                if (sound && ready(c) && previous.has("test") && previous.getJSONObject("test").optLong("ends") > System.currentTimeMillis()) desired.put("test", previous.getJSONObject("test"));
                if (sound && ready(c)) for (int n = 0; n < Math.min(64, incoming.length()); n++) {
                    JSONObject item = incoming.getJSONObject(n);
                    String key = item.getString("key"); long ends = item.getLong("ends");
                    if (key.length() > 100 || ends <= System.currentTimeMillis() || ends > System.currentTimeMillis() + 86400000L) continue;
                    desired.put(key, new JSONObject().put("ends", ends).put("label", item.optString("label", "Descanso").substring(0, Math.min(120, item.optString("label", "Descanso").length()))));
                }
                Iterator<String> keys = previous.keys();
                while (keys.hasNext()) {
                    String key = keys.next(); if (desired.has(key)) continue;
                    long ends = previous.getJSONObject(key).optLong("ends"); long now = System.currentTimeMillis();
                    // The visible WebView can reach zero just before the OS receiver runs.
                    // Keep an already-due alarm briefly so UI persistence cannot cancel its sound.
                    if (sound && ready(c) && ends <= now && now - ends < 30000) desired.put(key, previous.getJSONObject(key));
                    else cancel(c, key);
                }
                keys = desired.keys();
                while (keys.hasNext()) {
                    String key = keys.next(); JSONObject item = desired.getJSONObject(key);
                    if (!previous.has(key) || previous.getJSONObject(key).getLong("ends") != item.getLong("ends")) schedule(c, key, item.getLong("ends"), item.getString("label"));
                }
                prefs(c).edit().putString("scheduled", desired.toString()).commit();
            } catch (Exception e) { android.util.Log.w("MiRutina", "No se pudo programar el descanso", e); }
        }
    }
    static boolean consume(Context c, String key, long ends) {
        synchronized (LOCK) {
            JSONObject items = read(c); JSONObject item = items.optJSONObject(key);
            if (item == null || item.optLong("ends") != ends || System.currentTimeMillis() - ends > 30000) return false;
            items.remove(key); prefs(c).edit().putString("scheduled", items.toString()).commit();
            return ready(c);
        }
    }
    static void test(Context c) {
        synchronized (LOCK) {
            if (!ready(c)) return;
            try { long ends = System.currentTimeMillis() + 10000; JSONObject items = read(c); items.put("test", new JSONObject().put("ends", ends).put("label", "Prueba de alarma")); schedule(c, "test", ends, "Prueba de alarma"); prefs(c).edit().putString("scheduled", items.toString()).commit(); }
            catch (Exception ignored) { }
        }
    }
    static void restore(Context c) {
        synchronized (LOCK) {
            channels(c); JSONObject items = read(c); JSONArray input = new JSONArray();
            Iterator<String> keys = items.keys(); while (keys.hasNext()) { String key = keys.next(); try { JSONObject item = items.getJSONObject(key); item.put("key", key); input.put(item); } catch (JSONException ignored) { } }
            prefs(c).edit().putString("scheduled", "{}").commit(); sync(c, input.toString(), true);
        }
    }
}
