package id.lapaqu.app;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Base64;
import android.webkit.JavascriptInterface;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.util.Set;
import java.util.UUID;

/** Jembatan JavaScript: halaman aplikasi memanggil fitur HP melalui objek window.LapaQuApp. */
public class Bridge {
    private final MainActivity act;

    Bridge(MainActivity a) {
        act = a;
    }

    @JavascriptInterface
    public String versi() {
        return BuildConfig.VERSION_NAME;
    }

    @JavascriptInterface
    public void setSession(String role, String token, String id, String kontak, String settings) {
        if (role == null || role.isEmpty()) return;
        Prefs.saveSession(act, role, token == null ? "" : token, id == null ? "" : id, kontak == null ? "" : kontak, settings);
        act.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                act.askNotifPermission();
            }
        });
        try {
            PollService.start(act);
        } catch (Exception ignored) {
        }
    }

    @JavascriptInterface
    public void clearSession() {
        Prefs.clearSession(act);
        try {
            PollService.stop(act);
        } catch (Exception ignored) {
        }
    }

    @JavascriptInterface
    public void setNotif(String json) {
        Prefs.setNotif(act, json);
    }

    @JavascriptInterface
    public String notifPermission() {
        return NotifHelper.boleh(act) ? "ya" : "tidak";
    }

    @JavascriptInterface
    public void requestNotifPermission() {
        act.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                act.askNotifPermission();
                act.openNotifSettingsIfBlocked();
            }
        });
    }

    @JavascriptInterface
    public void requestBatteryExempt() {
        act.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    PowerManager pm = (PowerManager) act.getSystemService(android.content.Context.POWER_SERVICE);
                    if (pm != null && !pm.isIgnoringBatteryOptimizations(act.getPackageName())) {
                        Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                        i.setData(Uri.parse("package:" + act.getPackageName()));
                        act.startActivity(i);
                    } else {
                        act.toast("Pengecualian baterai sudah aktif");
                    }
                } catch (Exception e) {
                    act.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                }
            }
        });
    }

    @JavascriptInterface
    public void uji() {
        try {
            JSONObject set = new JSONObject(Prefs.sp(act).getString("settings", "{}"));
            PollService.tampil(act, set, 9100, "Notifikasi uji LapaQu", "Jika ini muncul melayang di atas layar, pengaturan notifikasi sudah benar.", "");
        } catch (Exception e) {
            NotifHelper.show(act, 9100, "Notifikasi uji LapaQu", "Pengaturan notifikasi bekerja.", "", true, true, true);
        }
    }

    @JavascriptInterface
    public void scanQr() {
        act.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                act.startScan();
            }
        });
    }

    @JavascriptInterface
    public String pairedPrinters() {
        if (Build.VERSION.SDK_INT >= 31
                && act.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            act.runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    act.askBluetooth();
                }
            });
            return "IZIN";
        }
        try {
            JSONArray arr = new JSONArray();
            BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
            if (ad != null) {
                Set<BluetoothDevice> s = ad.getBondedDevices();
                if (s != null) {
                    for (BluetoothDevice d : s) {
                        JSONObject o = new JSONObject();
                        String n = d.getName();
                        o.put("name", n == null ? d.getAddress() : n);
                        o.put("mac", d.getAddress());
                        arr.put(o);
                    }
                }
            }
            return arr.toString();
        } catch (Exception e) {
            return "[]";
        }
    }

    @JavascriptInterface
    public void setPrinter(String mac, String name) {
        Prefs.sp(act).edit().putString("printer", mac == null ? "" : mac).putString("printerName", name == null ? "" : name).apply();
    }

    @JavascriptInterface
    public void printRaw(final String b64) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                String pesan = "";
                BluetoothSocket sock = null;
                try {
                    String mac = Prefs.sp(act).getString("printer", "");
                    if (mac.isEmpty()) throw new Exception("Printer belum dipilih");
                    BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
                    if (ad == null || !ad.isEnabled()) throw new Exception("Bluetooth belum aktif");
                    BluetoothDevice d = ad.getRemoteDevice(mac);
                    ad.cancelDiscovery();
                    sock = d.createRfcommSocketToServiceRecord(UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"));
                    sock.connect();
                    OutputStream os = sock.getOutputStream();
                    byte[] data = Base64.decode(b64, Base64.DEFAULT);
                    int off = 0;
                    while (off < data.length) {
                        int n = Math.min(512, data.length - off);
                        os.write(data, off, n);
                        off += n;
                        os.flush();
                        Thread.sleep(8);
                    }
                    Thread.sleep(400);
                    ok = true;
                } catch (SecurityException e) {
                    pesan = "Izin Bluetooth diperlukan";
                } catch (Exception e) {
                    pesan = e.getMessage() == null ? e.toString() : e.getMessage();
                } finally {
                    try {
                        if (sock != null) sock.close();
                    } catch (Exception ignored) {
                    }
                }
                try {
                    JSONObject r = new JSONObject();
                    r.put("lqNative", "print");
                    r.put("ok", ok);
                    r.put("msg", pesan);
                    act.postToWeb(r.toString());
                } catch (Exception ignored) {
                }
            }
        }).start();
    }

    @JavascriptInterface
    public void openUrl(final String url) {
        act.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                act.bukaLuar(url);
            }
        });
    }

    @JavascriptInterface
    public void keluar() {
        act.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                act.moveTaskToBack(true);
            }
        });
    }

    @JavascriptInterface
    public void reload() {
        act.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                act.muatUlang();
            }
        });
    }

    @JavascriptInterface
    public void ubahUrl() {
        act.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                act.tanyaUrl();
            }
        });
    }
}
