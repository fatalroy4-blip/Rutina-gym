package com.mirutinagym.app;
import android.content.*;
import android.os.*;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.uiautomator.UiDevice;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class AlarmDeviceTest {
    private Context context;
    private UiDevice device;
    private void shell(String command) throws Exception {
        try (ParcelFileDescriptor fd = InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(command); java.io.InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(fd)) { while(in.read() != -1) { } }
    }
    @Before public void setup() throws Exception {
        context=InstrumentationRegistry.getInstrumentation().getTargetContext();device=UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        if(Build.VERSION.SDK_INT>=33)shell("pm grant "+context.getPackageName()+" android.permission.POST_NOTIFICATIONS");
        if(Build.VERSION.SDK_INT>=31)shell("appops set "+context.getPackageName()+" SCHEDULE_EXACT_ALARM allow");
        AlarmScheduler.channels(context);AlarmScheduler.sync(context,"[]",false);assertTrue(AlarmScheduler.ready(context));
    }
    @After public void cleanup() throws Exception { AlarmScheduler.sync(context,"[]",false);device.wakeUp(); }
    @Test public void usesMediaRoutingForHeadphones() {
        assertEquals(android.media.AudioAttributes.USAGE_MEDIA, AlarmSoundService.playbackAttributes().getUsage());
        assertEquals(android.media.AudioManager.STREAM_MUSIC, AlarmSoundService.playbackAttributes().getVolumeControlStream());
    }
    @Test public void alarmStartsPlaybackWithScreenOff() throws Exception {
        long scheduled=System.currentTimeMillis()+7000;
        context.getSharedPreferences("native_rest_alarms",0).edit().remove("lastPlaybackStartedAt").commit();
        AlarmScheduler.sync(context,"[{\"key\":\"device-test\",\"ends\":"+scheduled+",\"label\":\"Prueba bloqueada\"}]",true);
        device.pressHome();device.sleep();assertFalse(context.getSystemService(PowerManager.class).isInteractive());
        long deadline=SystemClock.elapsedRealtime()+20000,played=0;
        while(SystemClock.elapsedRealtime()<deadline){played=context.getSharedPreferences("native_rest_alarms",0).getLong("lastPlaybackStartedAt",0);if(played>=scheduled)break;SystemClock.sleep(200);}
        assertTrue("La alarma no inició el sonido con pantalla apagada",played>=scheduled);
        assertTrue("La alarma llegó con más de 5 s de retraso",played-scheduled<5000);
        assertFalse("El sonido no debe encender la pantalla",context.getSystemService(PowerManager.class).isInteractive());
    }
    @Test public void pausedOrMutedAlarmDoesNotPlay() throws Exception {
        long scheduled=System.currentTimeMillis()+1800;
        context.getSharedPreferences("native_rest_alarms",0).edit().remove("lastPlaybackStartedAt").commit();
        AlarmScheduler.sync(context,"[{\"key\":\"cancel-test\",\"ends\":"+scheduled+",\"label\":\"No debe sonar\"}]",true);
        AlarmScheduler.sync(context,"[]",false);SystemClock.sleep(3000);
        assertEquals(0,context.getSharedPreferences("native_rest_alarms",0).getLong("lastPlaybackStartedAt",0));
    }
    @Test public void reachingZeroInVisibleAppDoesNotCancelSound() throws Exception {
        long scheduled=System.currentTimeMillis()+1000;
        context.getSharedPreferences("native_rest_alarms",0).edit().remove("lastPlaybackStartedAt").commit();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            AlarmScheduler.sync(context,"[{\"key\":\"visible-zero\",\"ends\":"+scheduled+",\"label\":\"Fin visible\"}]",true);
            SystemClock.sleep(1400);
            AlarmScheduler.sync(context,"[]",true);
            assertTrue(context.getSharedPreferences("native_rest_alarms",0).getString("scheduled","{}").contains("visible-zero"));
        });
        long deadline=SystemClock.elapsedRealtime()+8000,played=0;
        while(SystemClock.elapsedRealtime()<deadline){played=context.getSharedPreferences("native_rest_alarms",0).getLong("lastPlaybackStartedAt",0);if(played>=scheduled)break;SystemClock.sleep(100);}
        assertTrue("Guardar el cero visual canceló el sonido nativo",played>=scheduled);
    }
}
