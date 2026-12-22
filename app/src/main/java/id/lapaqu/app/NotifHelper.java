package id.lapaqu.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

/** Membuat saluran dan menampilkan notifikasi, termasuk notifikasi melayang (heads-up). */
final class NotifHelper {
    private NotifHelper() {}

    static final String CH_SERVICE = "lq_service";

    /** Saluran dibuat per kombinasi pengaturan karena Android mengunci perilaku saluran setelah dibuat. */
    static String channel(Context c, boolean heads, boolean sound, boolean vib) {
        String id = "lq_" + (heads ? "h" : "n") + (sound ? "s" : "q") + (vib ? "v" : "x");
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm.getNotificationChannel(id) == null) {
                NotificationChannel ch = new NotificationChannel(id,
                        "Notifikasi " + (heads ? "melayang" : "biasa") + (sound ? ", suara" : ", senyap") + (vib ? ", getar" : ""),
                        heads ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_DEFAULT);
                if (sound) {
                    Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                    AudioAttributes aa = new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
                    ch.setSound(uri, aa);
                } else {
                    ch.setSound(null, null);
                }
                ch.enableVibration(vib);
                if (vib) ch.setVibrationPattern(new long[]{0, 250, 150, 250});
                nm.createNotificationChannel(ch);
            }
        }
        return id;
    }

    static boolean boleh(Context c) {
        if (Build.VERSION.SDK_INT >= 33
                && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return NotificationManagerCompat.from(c).areNotificationsEnabled();
    }

    static PendingIntent buka(Context c, String tab, int req) {
        Intent i = new Intent(c, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        i.putExtra("lqgo", tab == null ? "" : tab);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getActivity(c, req, i, flags);
    }

    static void show(Context c, int id, String title, String text, String tab, boolean heads, boolean sound, boolean vib) {
        if (!boleh(c)) return;
        String ch = channel(c, heads, sound, vib);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, ch)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(buka(c, tab, id))
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPriority(heads ? NotificationCompat.PRIORITY_HIGH : NotificationCompat.PRIORITY_DEFAULT);
        if (Build.VERSION.SDK_INT < 26) {
            int d = 0;
            if (sound) d |= Notification.DEFAULT_SOUND;
            if (vib) d |= Notification.DEFAULT_VIBRATE;
            b.setDefaults(d);
        }
        try {
            NotificationManagerCompat.from(c).notify(id, b.build());
        } catch (SecurityException ignored) {
        }
    }

    /** Notifikasi tetap yang diwajibkan Android untuk layanan pemantau di latar belakang. */
    static Notification ongoing(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm.getNotificationChannel(CH_SERVICE) == null) {
                NotificationChannel ch = new NotificationChannel(CH_SERVICE, "Pemantauan pesanan", NotificationManager.IMPORTANCE_LOW);
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
        }
        return new NotificationCompat.Builder(c, CH_SERVICE)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(c.getString(R.string.app_name))
                .setContentText("Memantau pesanan dan orderan")
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(buka(c, "", 1))
                .build();
    }
}
