package id.lapaqu.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.InputType;
import android.util.Base64;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/** Cangkang aplikasi: menampilkan Web App LapaQu layar penuh dan menghubungkannya dengan fitur HP. */
public class MainActivity extends Activity {
    static volatile boolean foreground = false;

    private static final int RC_FILE = 11, RC_PERM = 12, RC_GEO = 13, RC_NOTIF = 14, RC_BT = 15, RC_CAM = 16;

    private WebView web;
    private ValueCallback<Uri[]> fileCb;
    private Uri camUri;
    private PermissionRequest pendingPerm;
    private GeolocationPermissions.Callback geoCb;
    private String geoOrigin;
    private String pendingGo = "";
    private boolean offline = false;
    private long lastBack = 0;
    private final Handler h = new Handler(Looper.getMainLooper());

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            getWindow().setStatusBarColor(Color.parseColor(BuildConfig.THEME_COLOR));
        } catch (Exception ignored) {
        }
        web = new WebView(this);
        setContentView(web);
        siapkanWeb();
        String go = getIntent().getStringExtra("lqgo");
        pendingGo = go == null ? "" : go;
        mintaIzinAwal();
        String u = Prefs.url(this);
        if (u.isEmpty()) tanyaUrl();
        else web.loadUrl(u);
        if (Prefs.hasSession(this)) {
            try {
                PollService.start(this);
            } catch (Exception ignored) {
            }
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void siapkanWeb() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setGeolocationEnabled(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setUserAgentString(s.getUserAgentString() + " LapaQuApp/" + BuildConfig.VERSION_NAME);
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);
        web.addJavascriptInterface(new Bridge(this), "LapaQuApp");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return tanganiUrl(r.getUrl().toString());
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame() && !offline) {
                    offline = true;
                    v.loadUrl("file:///android_asset/offline.html");
                }
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                if (url != null && url.startsWith("file:///android_asset")) return;
                offline = false;
                kirimGoTertunda(2500);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onJsAlert(WebView v, String url, String message, final JsResult r) {
                if (isFinishing()) {
                    r.cancel();
                    return true;
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setCancelable(false)
                        .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                r.confirm();
                            }
                        })
                        .show();
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView v, String url, String message, final JsResult r) {
                if (isFinishing()) {
                    r.cancel();
                    return true;
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setCancelable(false)
                        .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                r.confirm();
                            }
                        })
                        .setNegativeButton("Batal", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                r.cancel();
                            }
                        })
                        .show();
                return true;
            }

            @Override
            public boolean onJsPrompt(WebView v, String url, String message, String def, final JsPromptResult r) {
                if (isFinishing()) {
                    r.cancel();
                    return true;
                }
                final EditText et = new EditText(MainActivity.this);
                et.setText(def == null ? "" : def);
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setView(et)
                        .setCancelable(false)
                        .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                r.confirm(et.getText().toString());
                            }
                        })
                        .setNegativeButton("Batal", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                r.cancel();
                            }
                        })
                        .show();
                return true;
            }

            @Override
            public boolean onCreateWindow(WebView v, boolean dialog, boolean userGesture, android.os.Message msg) {
                return false;
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                Intent pilih;
                try {
                    pilih = p.createIntent();
                } catch (Exception e) {
                    pilih = new Intent(Intent.ACTION_GET_CONTENT);
                    pilih.addCategory(Intent.CATEGORY_OPENABLE);
                    pilih.setType("*/*");
                }
                Intent kamera = null;
                if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED && terimaGambar(p)) {
                    try {
                        File dir = new File(getCacheDir(), "foto");
                        dir.mkdirs();
                        File f = File.createTempFile("foto_", ".jpg", dir);
                        camUri = FileProvider.getUriForFile(MainActivity.this, getPackageName() + ".fileprovider", f);
                        kamera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                        kamera.putExtra(MediaStore.EXTRA_OUTPUT, camUri);
                        kamera.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (Exception e) {
                        kamera = null;
                        camUri = null;
                    }
                }
                Intent chooser = Intent.createChooser(pilih, "Pilih berkas");
                if (kamera != null) chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{kamera});
                try {
                    startActivityForResult(chooser, RC_FILE);
                } catch (Exception e) {
                    fileCb = null;
                    return false;
                }
                return true;
            }

            @Override
            public void onPermissionRequest(final PermissionRequest r) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        boolean perluKamera = false;
                        for (String x : r.getResources()) {
                            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(x)) perluKamera = true;
                        }
                        if (perluKamera && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                            pendingPerm = r;
                            requestPermissions(new String[]{Manifest.permission.CAMERA}, RC_PERM);
                        } else {
                            r.grant(r.getResources());
                        }
                    }
                });
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    cb.invoke(origin, true, false);
                } else {
                    geoCb = cb;
                    geoOrigin = origin;
                    requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, RC_GEO);
                }
            }
        });

        web.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String ua, String disp, String mime, long len) {
                if (url != null && url.startsWith("data:")) simpanData(url);
                else bukaLuar(url);
            }
        });
    }

    private boolean terimaGambar(WebChromeClient.FileChooserParams p) {
        String[] t = p.getAcceptTypes();
        if (t == null || t.length == 0) return true;
        for (String x : t) {
            if (x == null || x.isEmpty() || x.startsWith("image") || x.equals("*/*")) return true;
        }
        return false;
    }

    private boolean tanganiUrl(String u) {
        Uri uri = Uri.parse(u);
        String sc = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
        if (sc.equals("http") || sc.equals("https")) {
            if (host.equals("script.google.com") || host.endsWith(".google.com") || host.endsWith(".googleusercontent.com")
                    || host.endsWith(".gstatic.com") || host.endsWith(".googleapis.com")) return false;
            bukaLuar(u);
            return true;
        }
        if (sc.equals("file") || sc.equals("about") || sc.equals("data") || sc.equals("blob") || sc.equals("javascript")) return false;
        bukaLuar(u);
        return true;
    }

    void bukaLuar(String u) {
        if (u == null || u.isEmpty()) return;
        try {
            Intent i;
            if (u.startsWith("intent:")) i = Intent.parseUri(u, Intent.URI_INTENT_SCHEME);
            else i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            toast("Tidak ada aplikasi untuk membuka tautan ini");
        } catch (Exception e) {
            toast("Tautan tidak dapat dibuka");
        }
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    void muatUlang() {
        String u = Prefs.url(this);
        if (u.isEmpty()) {
            tanyaUrl();
            return;
        }
        offline = false;
        web.loadUrl(u);
    }

    void tanyaUrl() {
        final EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        et.setHint("https://script.google.com/macros/s/.../exec");
        et.setText(Prefs.url(this));
        new AlertDialog.Builder(this)
                .setTitle("Alamat Aplikasi LapaQu")
                .setMessage("Tempel alamat Web App Apps Script Anda (berakhiran /exec).")
                .setView(et)
                .setCancelable(false)
                .setPositiveButton("Simpan", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String u = et.getText().toString().trim();
                        if (!u.startsWith("https://")) {
                            toast("Alamat harus diawali https://");
                            tanyaUrl();
                            return;
                        }
                        Prefs.setUrl(MainActivity.this, u);
                        muatUlang();
                    }
                })
                .setNegativeButton("Tutup", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        if (Prefs.url(MainActivity.this).isEmpty()) finish();
                    }
                })
                .show();
    }

    // ---------- izin ----------
    private void mintaIzinAwal() {
        if (Prefs.sp(this).getBoolean("izinAwal", false)) return;
        Prefs.sp(this).edit().putBoolean("izinAwal", true).apply();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, RC_CAM);
        }
    }

    void askNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, RC_NOTIF);
        }
    }

    void openNotifSettingsIfBlocked() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        if (NotifHelper.boleh(this)) return;
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        } catch (Exception ignored) {
        }
    }

    void askBluetooth() {
        if (Build.VERSION.SDK_INT >= 31) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, RC_BT);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        boolean ok = res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED;
        if (code == RC_PERM && pendingPerm != null) {
            if (ok) pendingPerm.grant(pendingPerm.getResources());
            else pendingPerm.deny();
            pendingPerm = null;
        } else if (code == RC_GEO && geoCb != null) {
            geoCb.invoke(geoOrigin, ok, false);
            geoCb = null;
        }
    }

    // ---------- pemindai QR ----------
    void startScan() {
        IntentIntegrator ii = new IntentIntegrator(this);
        ii.setCaptureActivity(PortraitCapture.class);
        ii.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE);
        ii.setPrompt("Arahkan kamera ke QR");
        ii.setBeepEnabled(false);
        ii.setOrientationLocked(true);
        ii.initiateScan();
    }

    // ---------- hasil activity ----------
    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == RC_FILE) {
            if (fileCb != null) {
                Uri[] hasil = null;
                if (res == RESULT_OK) {
                    if (data != null && data.getClipData() != null) {
                        ClipData cd = data.getClipData();
                        hasil = new Uri[cd.getItemCount()];
                        for (int i = 0; i < hasil.length; i++) hasil[i] = cd.getItemAt(i).getUri();
                    } else if (data != null && data.getData() != null) {
                        hasil = new Uri[]{data.getData()};
                    } else if (camUri != null) {
                        hasil = new Uri[]{camUri};
                    }
                }
                fileCb.onReceiveValue(hasil);
                fileCb = null;
            }
            camUri = null;
            return;
        }
        IntentResult r = IntentIntegrator.parseActivityResult(req, res, data);
        if (r != null) {
            if (r.getContents() != null) {
                try {
                    org.json.JSONObject o = new org.json.JSONObject();
                    o.put("lqNative", "qr");
                    o.put("v", r.getContents());
                    postToWeb(o.toString());
                } catch (Exception ignored) {
                }
            } else {
                toast("Pemindaian dibatalkan");
            }
            return;
        }
        super.onActivityResult(req, res, data);
    }

    // ---------- komunikasi ke halaman ----------
    /** Mengirim pesan ke halaman utama dan semua iframe di dalamnya (Apps Script memakai iframe bersarang). */
    void postToWeb(final String json) {
        final String js = "(function(){var m=" + json + ";function p(w){try{w.postMessage(m,'*')}catch(e){}try{for(var i=0;i<w.frames.length;i++)p(w.frames[i])}catch(e){}}p(window)})()";
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                web.evaluateJavascript(js, null);
            }
        });
    }

    private void kirimGoTertunda(long tunda) {
        if (pendingGo == null || pendingGo.isEmpty()) return;
        final String tab = pendingGo;
        pendingGo = "";
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    org.json.JSONObject o = new org.json.JSONObject();
                    o.put("lqNative", "go");
                    o.put("tab", tab);
                    postToWeb(o.toString());
                } catch (Exception ignored) {
                }
            }
        }, tunda);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        String go = i.getStringExtra("lqgo");
        pendingGo = go == null ? "" : go;
        kirimGoTertunda(600);
    }

    @Override
    protected void onResume() {
        super.onResume();
        foreground = true;
        kirimGoTertunda(900);
    }

    @Override
    protected void onPause() {
        foreground = false;
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        long now = System.currentTimeMillis();
        if (offline || now - lastBack < 1200) {
            moveTaskToBack(true);
            return;
        }
        lastBack = now;
        postToWeb("{\"lqNative\":\"back\"}");
    }

    // ---------- simpan gambar dari data URL ----------
    private void simpanData(String url) {
        try {
            int c = url.indexOf(',');
            String head = url.substring(5, c);
            byte[] data = Base64.decode(url.substring(c + 1), Base64.DEFAULT);
            String mime = head.split(";")[0];
            String ext = mime.contains("png") ? "png" : mime.contains("jpeg") ? "jpg" : mime.contains("pdf") ? "pdf" : "bin";
            String nama = "LapaQu_" + System.currentTimeMillis() + "." + ext;
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, nama);
                v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                OutputStream os = getContentResolver().openOutputStream(u);
                os.write(data);
                os.close();
            } else {
                File d = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                d.mkdirs();
                FileOutputStream os = new FileOutputStream(new File(d, nama));
                os.write(data);
                os.close();
            }
            toast("Tersimpan di folder Download: " + nama);
        } catch (Exception e) {
            toast("Gagal menyimpan berkas");
        }
    }
}
