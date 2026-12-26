package com.me.soundboard;
import android.app.*;
import android.content.Intent;
import android.os.IBinder;

public class KeepAlive extends Service {
    @Override public int onStartCommand(Intent i, int flags, int id) {
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("sb", "Soundboard", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "sb")
            .setContentTitle("Soundboard running")
            .setSmallIcon(android.R.drawable.ic_media_play).build());
        return START_NOT_STICKY;
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
