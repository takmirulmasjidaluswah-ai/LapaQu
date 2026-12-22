package id.lapaqu.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Penyimpanan kecil: alamat aplikasi, sesi akun, dan pengaturan notifikasi. */
final class Prefs {
    private Prefs() {}

    static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("lapaqu", Context.MODE_PRIVATE);
    }

    /** Tanggal hari ini menurut WITA (sesi lapak dan kurir berlaku sampai 23.59 WITA). */
    static String today() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("Asia/Makassar"));
        return f.format(new Date());
    }

    static String url(Context c) {
        String u = sp(c).getString("url", "");
        if (u == null || u.trim().isEmpty()) u = BuildConfig.APP_URL;
        return u == null ? "" : u.trim();
    }

    static void setUrl(Context c, String u) {
        sp(c).edit().putString("url", u == null ? "" : u.trim()).apply();
    }

    static void saveSession(Context c, String role, String token, String id, String kontak, String settings) {
        SharedPreferences s = sp(c);
        boolean baru = !role.equals(s.getString("role", "")) || !id.equals(s.getString("id", ""));
        SharedPreferences.Editor e = s.edit();
        e.putString("role", role).putString("token", token).putString("id", id)
                .putString("kontak", kontak).putString("tgl", today());
        if (settings != null && !settings.isEmpty()) e.putString("settings", settings);
        if (baru) e.remove("since").remove("v").remove("seen");
        e.apply();
    }

    static void clearSession(Context c) {
        sp(c).edit().remove("role").remove("token").remove("id").remove("kontak").remove("tgl")
                .remove("since").remove("v").remove("seen").apply();
    }

    static boolean hasSession(Context c) {
        SharedPreferences s = sp(c);
        String role = s.getString("role", "");
        if (role.isEmpty()) return false;
        return "pelanggan".equals(role) || today().equals(s.getString("tgl", ""));
    }

    static void setNotif(Context c, String json) {
        if (json != null && !json.isEmpty()) sp(c).edit().putString("settings", json).apply();
    }
}
