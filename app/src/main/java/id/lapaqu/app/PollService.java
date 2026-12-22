package id.lapaqu.app;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.IBinder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Layanan latar belakang: memeriksa kejadian baru ke Web App Apps Script dan menampilkan
 * notifikasi sesuai pengaturan notifikasi di aplikasi (jenis kejadian, melayang, suara, getar, jam tenang).
 */
public class PollService extends Service {
    private static volatile boolean jalan = false;
    private Thread th;

    static void start(Context c) {
        Intent i = new Intent(c, PollService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, PollService.class));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1, NotifHelper.ongoing(this));
        if (th == null || !th.isAlive()) {
            jalan = true;
            th = new Thread(new Runnable() {
                @Override
                public void run() {
                    loop();
                }
            }, "lapaqu-poll");
            th.start();
        }
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        jalan = false;
        if (th != null) th.interrupt();
        super.onDestroy();
    }

    private void loop() {
        int n = 0;
        while (jalan) {
            int tunggu = 60;
            try {
                tunggu = pollOnce(n % 5 == 0);
            } catch (Exception ignored) {
            }
            n++;
            try {
                Thread.sleep(Math.max(20, tunggu) * 1000L);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private int pollOnce(boolean penuh) throws Exception {
        SharedPreferences sp = Prefs.sp(this);
        String role = sp.getString("role", "");
        if (role.isEmpty()) {
            stopSelf();
            return 60;
        }
        if (!"pelanggan".equals(role) && !Prefs.today().equals(sp.getString("tgl", ""))) {
            berakhir(role);
            return 60;
        }
        String base = Prefs.url(this);
        if (base.isEmpty()) return 60;
        JSONObject set;
        try {
            set = new JSONObject(sp.getString("settings", "{}"));
        } catch (Exception e) {
            set = new JSONObject();
        }
        int interval = Math.max(20, set.optInt("interval", 60));

        JSONObject p = new JSONObject();
        p.put("sejak", sp.getString("since", ""));
        JSONObject req = new JSONObject();
        if ("pelanggan".equals(role)) {
            p.put("id", sp.getString("id", ""));
            p.put("kontak", sp.getString("kontak", ""));
            req.put("a", "notifPelanggan");
        } else {
            p.put("v", sp.getString("v", ""));
            if (penuh) p.put("full", true);
            req.put("a", "notifBaru");
            req.put("tok", sp.getString("token", ""));
        }
        req.put("p", p);

        JSONObject res = new JSONObject(post(base, req.toString()));
        if (!res.optBoolean("ok", false)) {
            String err = res.optString("err", "");
            if (err.startsWith("Sesi") || err.contains("login")) berakhir(role);
            return interval;
        }
        JSONObject d = res.getJSONObject("data");
        sp.edit().putString("since", d.optString("now", "")).putString("v", d.optString("v", "")).apply();

        cekVersi(d.optJSONObject("ver"), set);

        JSONArray ev = d.optJSONArray("events");
        if (ev == null) return interval;
        boolean on = set.optBoolean("on", true);
        JSONObject kat = set.optJSONObject("kat");
        for (int i = 0; i < ev.length(); i++) {
            JSONObject e = ev.getJSONObject(i);
            String id = e.optString("id", "");
            if (id.isEmpty() || sudahDilihat(sp, id)) continue;
            tandaiDilihat(sp, id);
            if (!on) continue;
            String k = e.optString("kat", "");
            if (kat != null && kat.has(k) && !kat.optBoolean(k, true)) continue;
            if (MainActivity.foreground) continue;
            tampil(this, set, 100 + (int) (System.currentTimeMillis() % 800000) + i, e.optString("judul", "LapaQu"), e.optString("isi", ""), e.optString("tab", ""));
        }
        return interval;
    }

    static void tampil(Context c, JSONObject set, int id, String judul, String isi, String tab) {
        boolean heads = set.optBoolean("melayang", true);
        boolean sound = set.optBoolean("suara", true);
        boolean vib = set.optBoolean("getar", true);
        if (set.optBoolean("tenang", false) && dalamJamTenang(set.optString("tenangDari", "22:00"), set.optString("tenangSampai", "05:00"))) {
            heads = false;
            sound = false;
            vib = false;
        }
        NotifHelper.show(c, id, judul, isi, tab, heads, sound, vib);
    }

    /** Pemberitahuan versi baru: "Segera Update Aplikasinya, versi terinstall saat ini ..., versi terbaru ...". */
    private void cekVersi(JSONObject ver, JSONObject set) {
        if (ver == null) return;
        String terbaru = ver.optString("terbaru", "");
        String pasang = BuildConfig.VERSION_NAME;
        if (terbaru.isEmpty() || banding(terbaru, pasang) <= 0) return;
        if (!set.optBoolean("on", true)) return;
        JSONObject kat = set.optJSONObject("kat");
        if (kat != null && kat.has("update_app") && !kat.optBoolean("update_app", true)) return;
        SharedPreferences sp = Prefs.sp(this);
        String kunci = Prefs.today() + ">" + terbaru;
        if (kunci.equals(sp.getString("updn", ""))) return;
        sp.edit().putString("updn", kunci).apply();
        if (MainActivity.foreground) return;
        tampil(this, set, 9001, "Segera update aplikasi",
                "Segera Update Aplikasinya, versi terinstall saat ini v" + pasang + ", versi terbaru v" + terbaru, "Update");
    }

    static int banding(String a, String b) {
        String[] x = a.replaceAll("[^0-9.]", "").split("\\.");
        String[] y = b.replaceAll("[^0-9.]", "").split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? angka(x[i]) : 0;
            int q = i < y.length ? angka(y[i]) : 0;
            if (p != q) return p > q ? 1 : -1;
        }
        return 0;
    }

    private static int angka(String s) {
        try {
            return s.isEmpty() ? 0 : Integer.parseInt(s);
        } catch (Exception e) {
            return 0;
        }
    }

    static boolean dalamJamTenang(String dari, String sampai) {
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("Asia/Makassar"));
        String now = f.format(new Date());
        if (dari.compareTo(sampai) <= 0) return now.compareTo(dari) >= 0 && now.compareTo(sampai) < 0;
        return now.compareTo(dari) >= 0 || now.compareTo(sampai) < 0;
    }

    private void berakhir(String role) {
        Prefs.clearSession(this);
        if (!"pelanggan".equals(role)) {
            NotifHelper.show(this, 9002, "Sesi berakhir", "Buka aplikasi LapaQu dan login lagi agar notifikasi tetap aktif.", "", false, false, false);
        }
        stopSelf();
    }

    private static boolean sudahDilihat(SharedPreferences sp, String id) {
        return ("|" + sp.getString("seen", "") + "|").contains("|" + id + "|");
    }

    private static void tandaiDilihat(SharedPreferences sp, String id) {
        String s = sp.getString("seen", "");
        s = s.isEmpty() ? id : s + "|" + id;
        String[] arr = s.split("\\|");
        if (arr.length > 200) {
            StringBuilder sb = new StringBuilder();
            for (int i = arr.length - 150; i < arr.length; i++) {
                if (sb.length() > 0) sb.append('|');
                sb.append(arr[i]);
            }
            s = sb.toString();
        }
        sp.edit().putString("seen", s).apply();
    }

    /** POST JSON ke Web App. Apps Script menjawab dengan pengalihan (302) yang diikuti otomatis. */
    static String post(String alamat, String body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(alamat).openConnection();
        try {
            c.setRequestMethod("POST");
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setDoOutput(true);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("Content-Type", "text/plain;charset=utf-8");
            OutputStream os = c.getOutputStream();
            os.write(body.getBytes("UTF-8"));
            os.close();
            InputStream in = c.getResponseCode() >= 400 ? c.getErrorStream() : c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while (in != null && (n = in.read(buf)) > 0) bo.write(buf, 0, n);
            if (in != null) in.close();
            return bo.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }
}
