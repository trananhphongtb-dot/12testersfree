package vn.tester12.free;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.ClearCredentialException;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

import org.json.JSONObject;

import android.database.Cursor;
import android.graphics.BitmapFactory;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.text.SimpleDateFormat;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import java.io.IOException;
import java.util.concurrent.Executor;
import java.io.InputStream;
import java.util.Locale;

/**
 * Vỏ Android: hiển thị giao diện HTML trong assets/www qua một địa chỉ https nội bộ
 * (để Firebase lưu đăng nhập ổn định), và cung cấp vài chức năng gốc cho JavaScript.
 */
public class MainActivity extends Activity {

    static final String LOCAL_HOST = "appassets.androidplatform.net";
    static final String START_URL = "https://" + LOCAL_HOST + "/www/index.html";

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private static final int PICK_FILE = 41;
    private static final int PICK_SHOT = 42;
    private String shotCb;                                   // hàm JS chờ ảnh
    private OnBackInvokedCallback backCallback;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Vẽ tràn viền: WebView tràn cả dưới thanh trạng thái và thanh điều hướng,
        // nền đen tràn hết màn hình. CSS tự chừa safe-area (env(safe-area-inset-*))
        // nên các nút bấm vẫn nằm dưới thanh trạng thái như cũ.
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#000000"));
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#000000"));
        root.addView(web, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(true);

        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebChromeClient(new WebChromeClient() {
            // Cho phép <input type="file"> mở thư viện ảnh (để tải ảnh chụp màn hình xác nhận)
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/*");
                try {
                    startActivityForResult(Intent.createChooser(i, null), PICK_FILE);
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (LOCAL_HOST.equals(u.getHost())) {
                    return loadAsset(u.getPath());
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                // Đưa chiều cao status bar thật vào CSS (--sb) để nội dung nằm
                // dưới thanh trạng thái; env(safe-area-inset-top) trên WebView
                // của máy có thể trả 0. Nền đen của WebView vẫn tràn mép.
                int sb = statusBarDp();
                if (sb > 0) view.evaluateJavascript(
                        "document.documentElement.style.setProperty('--sb','" + sb + "px')", null);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (LOCAL_HOST.equals(u.getHost())) return false;
                openExternal(u.toString());
                return true;
            }
        });

        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl(START_URL);
        }

        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = new OnBackInvokedCallback() {
                @Override
                public void onBackInvoked() {
                    handleBack();
                }
            };
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }

        ReminderReceiver.restore(this);
    }

    private WebResourceResponse loadAsset(String path) {
        if (path == null || path.equals("/") || path.isEmpty()) path = "/www/index.html";
        String assetPath = path.startsWith("/") ? path.substring(1) : path;
        if (assetPath.contains("..")) return notFound();
        try {
            AssetManager am = getAssets();
            InputStream in = am.open(assetPath);
            WebResourceResponse res = new WebResourceResponse(mime(assetPath), "UTF-8", in);
            return res;
        } catch (IOException e) {
            return notFound();
        }
    }

    private WebResourceResponse notFound() {
        WebResourceResponse r = new WebResourceResponse("text/plain", "UTF-8", null);
        r.setStatusCodeAndReasonPhrase(404, "Not Found");
        return r;
    }

    private static String mime(String p) {
        String l = p.toLowerCase(Locale.ROOT);
        if (l.endsWith(".html")) return "text/html";
        if (l.endsWith(".js")) return "application/javascript";
        if (l.endsWith(".css")) return "text/css";
        if (l.endsWith(".svg")) return "image/svg+xml";
        if (l.endsWith(".png")) return "image/png";
        if (l.endsWith(".json")) return "application/json";
        return "application/octet-stream";
    }

    /** Chiều cao thanh trạng thái (dp — bằng px CSS trong WebView). */
    int statusBarDp() {
        int px = 0;
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (id > 0) px = getResources().getDimensionPixelSize(id);
        float density = getResources().getDisplayMetrics().density;
        return density > 0 ? Math.round(px / density) : 0;
    }

    private void handleBack() {
        web.evaluateJavascript("(window.onAndroidBack && window.onAndroidBack()) ? 'y' : 'n'", value -> {
            if (value == null || !value.contains("y")) finish();
        });
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        // Chỉ dùng trên Android 12 trở xuống; từ Android 13 dùng OnBackInvokedCallback.
        handleBack();
    }

    @SuppressWarnings("deprecation")
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_SHOT) {
            final String cb = shotCb; shotCb = null;
            if (cb == null) return;
            if (resultCode != RESULT_OK || data == null || data.getData() == null) { jsRaw(cb, "null"); return; }
            final Uri uri = data.getData();
            new Thread(() -> {
                try {
                    JSONObject o = new JSONObject();
                    o.put("img", shotDataUrl(uri, 1000, 110000));
                    o.put("at", shotTime(uri));
                    jsCall(cb, o.toString());
                } catch (Throwable e) {
                    jsRaw(cb, "null");
                }
            }).start();
            return;
        }
        if (requestCode != PICK_FILE || fileCallback == null) return;
        Uri[] result = null;
        if (resultCode == RESULT_OK && data != null && data.getData() != null) {
            result = new Uri[]{data.getData()};
        }
        fileCallback.onReceiveValue(result);
        fileCallback = null;
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.evaluateJavascript("window.onAndroidResume && window.onAndroidResume()", null);
    }

    @Override
    protected void onDestroy() {
        if (Build.VERSION.SDK_INT >= 33 && backCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
        }
        if (web != null) web.destroy();
        super.onDestroy();
    }

    private final Executor uiExecutor = r -> runOnUiThread(r);

    private void jsCall(String fn, String arg) {
        String js = "window." + fn + " && window." + fn + "(" + JSONObject.quote(arg == null ? "" : arg) + ")";
        runOnUiThread(() -> web.evaluateJavascript(js, null));
    }

    private void jsRaw(String fn, String rawArg) {
        String js = "window." + fn + " && window." + fn + "(" + rawArg + ")";
        runOnUiThread(() -> web.evaluateJavascript(js, null));
    }

    // ---------------------------------------------------------------- ảnh chụp màn hình
    /** Giờ chụp ảnh (ms): ưu tiên DATE_TAKEN, rồi giờ trong tên file Screenshot_yyyyMMdd-HHmmss, rồi lúc ảnh được lưu. */
    long shotTime(Uri uri) {
        long taken = 0, added = 0, modified = 0;
        String name = null;
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i;
                if ((i = c.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)) >= 0 && !c.isNull(i)) taken = c.getLong(i);
                if ((i = c.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)) >= 0 && !c.isNull(i)) added = c.getLong(i) * 1000L;
                if ((i = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)) >= 0 && !c.isNull(i)) modified = c.getLong(i) * 1000L;
                if ((i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)) >= 0) name = c.getString(i);
            }
        } catch (Exception ignored) { }
        if (taken > 0) return taken;
        if (name != null) {
            Matcher m = Pattern.compile("(20\\d{2})(\\d{2})(\\d{2})[-_ ]?(\\d{2})(\\d{2})(\\d{2})").matcher(name);
            if (m.find()) {
                try {
                    SimpleDateFormat f = new SimpleDateFormat("yyyyMMddHHmmss", Locale.US);
                    return f.parse(m.group(1) + m.group(2) + m.group(3) + m.group(4) + m.group(5) + m.group(6)).getTime();
                } catch (Exception ignored) { }
            }
        }
        if (added > 0) return added;
        return modified;
    }

    Bitmap loadBitmap(Uri uri, int maxSide) throws IOException {
        BitmapFactory.Options b = new BitmapFactory.Options();
        b.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, b); }
        int side = Math.max(b.outWidth, b.outHeight), sample = 1;
        while (side / (sample * 2) >= maxSide) sample *= 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        Bitmap bmp;
        try (InputStream in = getContentResolver().openInputStream(uri)) { bmp = BitmapFactory.decodeStream(in, null, o); }
        if (bmp == null) throw new IOException("decode");
        int s = Math.max(bmp.getWidth(), bmp.getHeight());
        if (s > maxSide) {
            float k = maxSide / (float) s;
            Bitmap sc = Bitmap.createScaledBitmap(bmp, Math.round(bmp.getWidth() * k), Math.round(bmp.getHeight() * k), true);
            if (sc != bmp) bmp.recycle();
            bmp = sc;
        }
        return bmp;
    }

    /** Thu nhỏ + nén JPEG cho vừa giới hạn lưu trữ (độ dài chuỗi base64). */
    String shotDataUrl(Uri uri, int maxSide, int limit) throws IOException {
        Bitmap bmp = loadBitmap(uri, maxSide);
        int q = 60;
        String out = null;
        for (int i = 0; i < 7; i++) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.JPEG, q, bo);
            out = "data:image/jpeg;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
            if (out.length() < limit) break;
            if (q > 40) q -= 8;
            else {
                Bitmap sc = Bitmap.createScaledBitmap(bmp, Math.round(bmp.getWidth() * 0.8f), Math.round(bmp.getHeight() * 0.8f), true);
                bmp.recycle(); bmp = sc;
            }
        }
        bmp.recycle();
        return out;
    }

    /** Drawable (icon app) -> Bitmap vuông tối đa maxSide px; icon adaptive vẽ lên canvas. */
    Bitmap drawableBitmap(Drawable d, int maxSide) {
        if (d == null) return null;
        Bitmap bmp;
        if (d instanceof android.graphics.drawable.BitmapDrawable) {
            Bitmap src = ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
            if (src == null) return null;
            bmp = src.copy(Bitmap.Config.ARGB_8888, false);
            if (bmp == null) return null;
        } else {
            int w = d.getIntrinsicWidth() > 0 ? d.getIntrinsicWidth() : maxSide;
            int h = d.getIntrinsicHeight() > 0 ? d.getIntrinsicHeight() : maxSide;
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            d.setBounds(0, 0, w, h);
            d.draw(c);
        }
        int s = Math.max(bmp.getWidth(), bmp.getHeight());
        if (s > maxSide) {
            float k = maxSide / (float) s;
            Bitmap sc = Bitmap.createScaledBitmap(bmp, Math.round(bmp.getWidth() * k), Math.round(bmp.getHeight() * k), true);
            if (sc != bmp) bmp.recycle();
            bmp = sc;
        }
        return bmp;
    }

    /** Bitmap -> chuỗi data URL, ưu tiên PNG (giữ nền trong suốt); quá dài thì JPEG nền trắng. */
    String bitmapDataUrl(Bitmap bmp, int limit) {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.PNG, 100, bo);
        String out = "data:image/png;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
        if (out.length() <= limit) return out;
        Bitmap bg = Bitmap.createBitmap(bmp.getWidth(), bmp.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bg);
        c.drawColor(Color.WHITE);
        c.drawBitmap(bmp, 0, 0, null);
        int q = 85;
        for (int i = 0; i < 5; i++) {
            bo = new ByteArrayOutputStream();
            bg.compress(Bitmap.CompressFormat.JPEG, q, bo);
            out = "data:image/jpeg;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
            if (out.length() <= limit || q <= 40) break;
            q -= 12;
        }
        bg.recycle();
        return out;
    }

    /** Hiện bảng chọn tài khoản Google của máy, trả ID token cho JavaScript (Firebase dùng để đăng nhập). */
    void googleSignIn(String webClientId) {
        GetSignInWithGoogleOption opt = new GetSignInWithGoogleOption.Builder(webClientId).build();
        GetCredentialRequest req = new GetCredentialRequest.Builder().addCredentialOption(opt).build();
        CredentialManager cm = CredentialManager.create(this);
        cm.getCredentialAsync(this, req, new android.os.CancellationSignal(), uiExecutor,
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse res) {
                        Credential c = res.getCredential();
                        if (c instanceof CustomCredential
                                && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(c.getType())) {
                            try {
                                GoogleIdTokenCredential g = GoogleIdTokenCredential.createFrom(c.getData());
                                jsCall("onGoogleToken", g.getIdToken());
                            } catch (Exception e) {
                                jsCall("onGoogleError", "parse: " + e.getMessage());
                            }
                        } else {
                            jsCall("onGoogleError", "type: " + c.getType());
                        }
                    }

                    @Override
                    public void onError(GetCredentialException e) {
                        jsCall("onGoogleError", e instanceof GetCredentialCancellationException
                                ? "cancel" : (e.getType() + ": " + e.getMessage()));
                    }
                });
    }

    void googleSignOut() {
        CredentialManager.create(this).clearCredentialStateAsync(new ClearCredentialStateRequest(),
                new android.os.CancellationSignal(), uiExecutor,
                new CredentialManagerCallback<Void, ClearCredentialException>() {
                    @Override public void onResult(Void v) { }
                    @Override public void onError(ClearCredentialException e) { }
                });
    }

    void openExternal(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, url, Toast.LENGTH_LONG).show();
        }
    }

    /** Các hàm JavaScript gọi được qua window.Android.xxx(). */
    class Bridge {
        @JavascriptInterface
        public void openUrl(final String url) {
            if (url == null) return;
            String u = url.trim();
            if (!(u.startsWith("https://") || u.startsWith("http://") || u.startsWith("market://")
                    || u.startsWith("mailto:"))) return;
            runOnUiThread(() -> openExternal(u));
        }

        @JavascriptInterface
        public void openApp(final String packageName) {
            runOnUiThread(() -> {
                Intent i = getPackageManager().getLaunchIntentForPackage(packageName);
                if (i != null) {
                    startActivity(i);
                } else {
                    openExternal("https://play.google.com/store/apps/details?id=" + packageName);
                }
            });
        }

        /** Gỡ cài đặt 1 app: mở hộp thoại gỡ của hệ thống (người dùng bấm xác nhận). */
        @JavascriptInterface
        public void uninstallApp(final String packageName) {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + packageName));
                try {
                    startActivity(i);
                } catch (ActivityNotFoundException e) {
                    openExternal("market://details?id=" + packageName);
                }
            });
        }

        @JavascriptInterface
        public void googleSignIn(final String webClientId) {
            runOnUiThread(() -> MainActivity.this.googleSignIn(webClientId));
        }

        @JavascriptInterface
        public void googleSignOut() {
            runOnUiThread(() -> MainActivity.this.googleSignOut());
        }

        @JavascriptInterface
        public boolean isInstalled(String packageName) {
            try {
                getPackageManager().getPackageInfo(packageName, 0);
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        /** App được cài từ đâu ("com.android.vending" = Google Play). */
        @JavascriptInterface
        public String installerOf(String packageName) {
            try {
                PackageManager pm = getPackageManager();
                String src;
                if (Build.VERSION.SDK_INT >= 30) src = pm.getInstallSourceInfo(packageName).getInstallingPackageName();
                else src = pm.getInstallerPackageName(packageName);
                return src == null ? "" : src;
            } catch (Exception e) {
                return "";
            }
        }

        /** Chọn ảnh chụp màn hình; trả về {img, at, key} cho hàm JS cb. */
        @JavascriptInterface
        public void pickShot(final String cb) {
            runOnUiThread(() -> {
                if (shotCb != null) jsRaw(shotCb, "null");
                shotCb = cb;
                Intent i = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
                try {
                    startActivityForResult(i, PICK_SHOT);
                } catch (ActivityNotFoundException e) {
                    Intent g = new Intent(Intent.ACTION_GET_CONTENT);
                    g.addCategory(Intent.CATEGORY_OPENABLE);
                    g.setType("image/*");
                    try { startActivityForResult(g, PICK_SHOT); }
                    catch (ActivityNotFoundException e2) { shotCb = null; jsRaw(cb, "null"); }
                }
            });
        }

        @JavascriptInterface
        public void share(final String text) {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TEXT, text);
                startActivity(Intent.createChooser(i, null));
            });
        }

        @JavascriptInterface
        public void toast(final String text) {
            runOnUiThread(() -> Toast.makeText(MainActivity.this, text, Toast.LENGTH_SHORT).show());
        }

        /** Tiến độ nhiệm vụ ngày (JSON {on,day,n,t,title,body}); chuỗi rỗng = tắt nhắc. */
        @JavascriptInterface
        public void setMission(String json) {
            boolean on = json != null && !json.isEmpty();
            if (on && Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                android.content.SharedPreferences sp = getSharedPreferences("ui", MODE_PRIVATE);
                if (!sp.getBoolean("askedNotif", false)) {
                    sp.edit().putBoolean("askedNotif", true).apply();
                    runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 8));
                }
            }
            ReminderReceiver.saveMission(MainActivity.this, json);
        }

        /** Số phiên bản (versionCode) của app đã cài; 0 nếu chưa cài. */
        @JavascriptInterface
        public String versionOf(String packageName) {
            try {
                android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(packageName, 0);
                long v = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
                return String.valueOf(v);
            } catch (Exception e) {
                return "0";
            }
        }

        /** Tên hiển thị + icon của 1 app đã cài (JSON {"label","icon"}); "" nếu chưa cài (3.7.0).
            JS dùng để tự điền tên + icon khi đăng app bằng link Play. Không cần quyền mới:
            getApplicationInfo dùng được ngay như isInstalled đang dùng. */
        @JavascriptInterface
        public String appInfo(String packageName) {
            try {
                PackageManager pm = getPackageManager();
                ApplicationInfo ai = pm.getApplicationInfo(packageName, 0);
                String label = String.valueOf(pm.getApplicationLabel(ai));
                Bitmap bmp = drawableBitmap(pm.getApplicationIcon(ai), 160);
                if (bmp == null) return "";
                String icon = bitmapDataUrl(bmp, 60000);
                bmp.recycle();
                JSONObject o = new JSONObject();
                o.put("label", label);
                o.put("icon", icon);
                return o.toString();
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public String appVersion() {
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (Exception e) {
                return "";
            }
        }

        /** Bật/tắt kiểm tra ngầm (app mới, người test mới, góp ý mới). Chuỗi rỗng = tắt. */
        @JavascriptInterface
        public void setNotify(String cfgJson) {
            NotifyWorker.configure(MainActivity.this, cfgJson);
            if (cfgJson != null && !cfgJson.isEmpty() && Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                android.content.SharedPreferences sp = getSharedPreferences("ui", MODE_PRIVATE);
                if (!sp.getBoolean("askedNotif", false)) {
                    sp.edit().putBoolean("askedNotif", true).apply();
                    runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 8));
                }
            }
        }

        @JavascriptInterface
        public void markSeen(String millis) {
            try { NotifyWorker.markSeen(MainActivity.this, Long.parseLong(millis)); } catch (Exception ignored) { }
        }

        @JavascriptInterface
        public String deviceLang() {
            return Locale.getDefault().getLanguage();
        }

        /** Chiều cao thanh trạng thái (dp) để JS đặt biến CSS --sb. */
        @JavascriptInterface
        public int statusBarHeight() {
            return statusBarDp();
        }
    }
}
