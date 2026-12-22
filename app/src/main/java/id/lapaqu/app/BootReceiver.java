package id.lapaqu.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Menyalakan kembali pemantauan notifikasi setelah HP dihidupkan (bila masih ada sesi). */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        try {
            if (Prefs.hasSession(c)) PollService.start(c);
        } catch (Exception ignored) {
        }
    }
}
