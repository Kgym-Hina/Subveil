package io.github.kgymhina.subveil;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.net.ssl.SSLServerSocketFactory;

public class OverlayService extends Service {
    static final String TAG = "Subveil";
    static final int PORT = 8765;
    static final int HTTPS_PORT = 8766;
    static final String ACTION_DETACH = "io.github.kgymhina.subveil.DETACH";
    static final String ACTION_ATTACH = "io.github.kgymhina.subveil.ATTACH";
    static final String COMMAND_PREFIX = "io.github.kgymhina.subveil.action.";
    private static final String CHANNEL = "overlay";
    private static final long ATTACH_DELAY_MS = 3000;
    private static final long HA_ACTIVE_WINDOW_MS = 30000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final SubtitleEngine engine = new SubtitleEngine();
    private final Runnable attach = this::attachOverlay;
    private WindowManager wm;
    private WindowManager.LayoutParams layoutParams;
    private TextView view;
    private HttpServer server;
    private volatile HttpServer httpsServer;
    private volatile boolean httpsReady;
    private volatile String httpsError = "";
    private AppleTvSync appleTv;
    private SharedPreferences prefs;
    private SubtitleStyle style;
    private String lastText = null;
    private volatile String notice = "";
    private volatile long noticeUntil = 0;
    private volatile long lastHaSyncMs = 0;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            String t = SystemClock.elapsedRealtime() < noticeUntil ? notice : engine.currentText();
            if (view != null && !t.equals(lastText)) {
                lastText = t;
                view.setText(t);
                view.setVisibility(t.isEmpty() ? View.INVISIBLE : View.VISIBLE);
            }
            main.postDelayed(this, 50);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        style = SubtitleStyle.load(prefs);
        engine.setEnabled(prefs.getBoolean("enabled", true));
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, CHANNEL)
                .setContentTitle(getString(R.string.service_running))
                .setSmallIcon(R.drawable.ic_notification)
                .build();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }

        addOverlay();
        server = new HttpServer(PORT, this::handle);
        server.start();
        startHttpsAsync();
        main.post(tick);

        appleTv = new AppleTvSync(this, prefs, engine, new AppleTvSync.Subtitles() {
            @Override
            public String apiKey() throws Exception {
                return OverlayService.this.apiKey();
            }

            @Override
            public List<String> languages() {
                return OverlayService.this.languages();
            }

            @Override
            public void loaded(String name, List<Cue> cues) {
                loadSubtitle(name, cues);
            }

            @Override
            public void notice(boolean started) {
                if (!engine.isEnabled()) return;
                showNotice(getString(started ? R.string.playback_started : R.string.playback_ended), 4000);
            }
        });
        appleTv.start();
    }

    private void startHttpsAsync() {
        new Thread(() -> {
            try {
                SSLServerSocketFactory ssf = TlsHelper.createServerSocketFactory(this);
                HttpServer s = new HttpServer(HTTPS_PORT, this::handle, ssf);
                s.start();
                httpsServer = s;
                httpsReady = true;
                httpsError = "";
            } catch (Exception e) {
                httpsError = String.valueOf(e.getMessage());
                Log.w(TAG, "HTTPS server could not start", e);
            }
        }, "https-init").start();
    }

    private void addOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            Log.e(TAG, "SYSTEM_ALERT_WINDOW not granted; overlay disabled");
            return;
        }
        wm = getSystemService(WindowManager.class);
        view = new TextView(this);
        view.setVisibility(View.INVISIBLE);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        layoutParams = lp;

        style.apply(this, wm, view, layoutParams);
        attachOverlay();
    }

    private void applyStyleOnMain() {
        SubtitleStyle snapshot;
        synchronized (this) {
            snapshot = SubtitleStyle.load(prefs);
            style = snapshot;
        }
        main.post(() -> {
            if (view == null || layoutParams == null || wm == null) return;
            snapshot.apply(this, wm, view, layoutParams);
            if (view.isAttachedToWindow()) {
                try {
                    wm.updateViewLayout(view, layoutParams);
                } catch (Exception e) {
                    Log.w(TAG, "updateViewLayout failed", e);
                }
            }
        });
    }

    private void attachOverlay() {
        if (view == null || view.isAttachedToWindow()) return;
        try {
            wm.addView(view, layoutParams);
            Log.i(TAG, "overlay added");
        } catch (Exception e) {
            Log.e(TAG, "addView failed", e);
        }
    }

    // MitvWindowManager force-stops an app that still owns an overlay window when its
    // activity leaves the foreground, so the overlay is detached while MainActivity is shown.
    private void detachOverlay() {
        main.removeCallbacks(attach);
        if (view != null && view.isAttachedToWindow()) {
            wm.removeViewImmediate(view);
            Log.i(TAG, "overlay detached");
        }
    }

    private HttpServer.Response handle(HttpServer.Request r) throws Exception {
        String route = r.method + " " + r.path;
        switch (route) {
            case "GET /":
            case "GET /index.html":
                return new HttpServer.Response(200, "text/html; charset=utf-8", readAsset("index.html"));
            case "GET /status": {
                JSONObject o = engine.status();
                SubtitleStyle s;
                synchronized (this) {
                    s = style;
                }
                o.put("ok", true);
                o.put("version", 2);
                o.put("app_version", BuildInfo.VERSION);
                o.put("standalone", true);
                o.put("overlay", view != null);
                o.put("text_size_px", s.textSizePx);
                o.put("style", s.toJson());
                o.put("https_port", HTTPS_PORT);
                o.put("https_ready", httpsReady);
                if (!httpsError.isEmpty()) o.put("https_error", httpsError);
                long haAge = lastHaSyncMs > 0 ? SystemClock.elapsedRealtime() - lastHaSyncMs : -1;
                o.put("ha_active", haAge >= 0 && haAge < HA_ACTIVE_WINDOW_MS);
                return HttpServer.Response.json(200, o);
            }
            case "GET /cues":
                return HttpServer.Response.json(200, engine.cuesJson());
            case "GET /style": {
                SubtitleStyle s;
                synchronized (this) {
                    s = style;
                }
                return HttpServer.Response.json(200, ok().put("style", s.toJson()));
            }
            case "POST /style": {
                JSONObject o = r.json();
                SubtitleStyle updated;
                synchronized (this) {
                    if (o.optBoolean("reset", false)) {
                        style = SubtitleStyle.defaults(prefs);
                    }
                    style.updateFrom(o);
                    style.save(prefs);
                    updated = style;
                }
                applyStyleOnMain();
                if (o.optBoolean("preview", false) && engine.currentText().isEmpty()) {
                    showNotice(getString(R.string.overlay_test), 4000);
                }
                return HttpServer.Response.json(200, ok().put("style", updated.toJson()));
            }
            case "POST /font": {
                if (r.body.length == 0) return HttpServer.Response.error(400, "empty font file");
                String rawName = r.query.containsKey("name") ? r.query.get("name") : "custom.ttf";
                String safeName = rawName.replaceAll("[/\\\\]", "").trim();
                if (safeName.isEmpty()) safeName = "custom.ttf";
                File tmp = new File(getFilesDir(), "custom_font_tmp.ttf");
                try (FileOutputStream out = new FileOutputStream(tmp)) {
                    out.write(r.body);
                }
                try {
                    Typeface tf = Typeface.createFromFile(tmp);
                    if (tf == null) throw new IllegalArgumentException("invalid font");
                } catch (Exception e) {
                    tmp.delete();
                    return HttpServer.Response.error(400, "invalid font file");
                }
                File dest = new File(getFilesDir(), SubtitleStyle.CUSTOM_FONT_FILE);
                if (dest.exists()) dest.delete();
                if (!tmp.renameTo(dest)) {
                    tmp.delete();
                    return HttpServer.Response.error(500, "could not save font");
                }
                SubtitleStyle updated;
                synchronized (this) {
                    style.customFontName = safeName;
                    style.fontFamily = "custom";
                    prefs.edit().putString("custom_font_name", safeName).apply();
                    style.save(prefs);
                    updated = style;
                }
                applyStyleOnMain();
                showNotice(getString(R.string.overlay_test), 4000);
                return HttpServer.Response.json(200, ok().put("style", updated.toJson()));
            }
            case "POST /font/clear": {
                new File(getFilesDir(), SubtitleStyle.CUSTOM_FONT_FILE).delete();
                SubtitleStyle updated;
                synchronized (this) {
                    style.customFontName = "";
                    if ("custom".equals(style.fontFamily)) style.fontFamily = SubtitleStyle.DEFAULT_FONT;
                    prefs.edit().remove("custom_font_name").apply();
                    style.save(prefs);
                    updated = style;
                }
                applyStyleOnMain();
                return HttpServer.Response.json(200, ok().put("style", updated.toJson()));
            }
            case "POST /subtitle": {
                String name = r.query.containsKey("name") ? r.query.get("name") : "subtitle";
                List<Cue> cues = SubtitleParser.parse(SubtitleParser.decode(r.body));
                if (cues.isEmpty()) return HttpServer.Response.error(400, "no cues found");
                loadSubtitle(name, cues);
                Log.i(TAG, "loaded " + name + " (" + cues.size() + " cues)");
                return HttpServer.Response.json(200, ok().put("cues", cues.size()));
            }
            case "GET /settings":
                return HttpServer.Response.json(200, settingsJson());
            case "POST /settings": {
                JSONObject o = r.json();
                SharedPreferences.Editor e = prefs.edit();
                if (o.has("api_key")) e.putString("os_api_key", o.getString("api_key").trim());
                boolean langsChanged = o.has("languages")
                        && !o.getString("languages").trim().equals(prefs.getString("languages", "en"));
                if (o.has("languages")) e.putString("languages", o.getString("languages").trim());
                e.apply();
                if (langsChanged && appleTv != null) appleTv.reload();
                return HttpServer.Response.json(200, settingsJson());
            }
            case "POST /search": {
                JSONObject o = r.json();
                String query = o.optString("query", "").trim();
                if (query.isEmpty()) return HttpServer.Response.error(400, "query is required");
                Integer season = o.has("season") ? o.getInt("season") : null;
                Integer episode = o.has("episode") ? o.getInt("episode") : null;
                JSONArray results = OpenSubtitles.search(apiKey(), query, languages(), season, episode);
                return HttpServer.Response.json(200, ok().put("results", results));
            }
            case "POST /download": {
                OpenSubtitles.Download d = OpenSubtitles.download(apiKey(), r.json().getLong("file_id"));
                List<Cue> cues = SubtitleParser.parse(SubtitleParser.decode(d.data));
                if (cues.isEmpty()) return HttpServer.Response.error(400, "no cues found in " + d.name);
                loadSubtitle(d.name, cues);
                if (appleTv != null) appleTv.rememberChoice(r.json().getLong("file_id"));
                return HttpServer.Response.json(200, ok().put("name", d.name).put("cues", cues.size()));
            }
            case "POST /clock": {
                JSONObject o = r.json();
                switch (o.getString("action")) {
                    case "play":
                        engine.setIdle(false);
                        engine.setVisible(true);
                        engine.setPlaying(true);
                        break;
                    case "pause":
                        engine.setPlaying(false);
                        break;
                    case "toggle":
                        if (!engine.isPlaying()) {
                            engine.setIdle(false);
                            engine.setVisible(true);
                        }
                        engine.setPlaying(!engine.isPlaying());
                        break;
                    case "seek":
                        engine.setIdle(false);
                        engine.seekBy(o.getLong("delta_ms"));
                        break;
                    case "set":
                        engine.setIdle(false);
                        engine.setVisible(true);
                        engine.seekTo(o.getLong("position_ms"));
                        if (o.has("playing")) engine.setPlaying(o.getBoolean("playing"));
                        break;
                    default:
                        return HttpServer.Response.error(400, "unknown action");
                }
                return HttpServer.Response.json(200, ok());
            }
            case "GET /atv":
                return HttpServer.Response.json(200, appleTv.status());
            case "POST /atv/scan":
                return HttpServer.Response.json(200, ok().put("devices", appleTv.scan()));
            case "POST /atv/pair/begin": {
                JSONObject o = r.json();
                JSONObject res = appleTv.pairBegin(o.getString("id"), o.optString("address", ""), o.optString("name", ""));
                return HttpServer.Response.json(200, ok().put("device_provides_pin", res.optBoolean("device_provides_pin", true)));
            }
            case "POST /atv/pair/finish":
                appleTv.pairFinish(r.json().getString("pin"));
                return HttpServer.Response.json(200, appleTv.status());
            case "POST /atv/reload":
                appleTv.reload();
                return HttpServer.Response.json(200, appleTv.status());
            case "POST /atv/forget":
                appleTv.forget();
                return HttpServer.Response.json(200, appleTv.status());
            case "POST /atv/options":
                appleTv.setOptions(r.json());
                return HttpServer.Response.json(200, appleTv.status());
            case "POST /test":
                showNotice(getString(R.string.overlay_test), 5000);
                return HttpServer.Response.json(200, ok().put("overlay", view != null && view.isAttachedToWindow()));
            case "POST /clear":
                engine.clear();
                return HttpServer.Response.json(200, ok());
            case "POST /sync": {
                JSONObject o = r.json();
                lastHaSyncMs = SystemClock.elapsedRealtime();
                engine.setIdle(false);
                engine.sync(o.getLong("position_ms"), o.optBoolean("playing", true));
                if (o.has("visible")) engine.setVisible(o.getBoolean("visible"));
                if (o.has("offset_ms")) engine.setOffset(o.getLong("offset_ms"));
                return HttpServer.Response.json(200, ok());
            }
            case "POST /offset": {
                long ms = r.json().getLong("offset_ms");
                engine.setOffset(ms);
                saveOffset(ms);
                if (r.query.containsKey("notify")) {
                    showNotice(getString(R.string.offset_notice, ms / 1000.0), 2000);
                }
                return HttpServer.Response.json(200, ok());
            }
            case "POST /enabled": {
                boolean on = r.json().getBoolean("enabled");
                setEnabled(on);
                return HttpServer.Response.json(200, ok().put("enabled", on));
            }
            case "POST /visible":
                engine.setVisible(r.json().getBoolean("visible"));
                return HttpServer.Response.json(200, ok());
            default:
                return HttpServer.Response.error(404, "not found: " + route);
        }
    }

    /**
     * Loads cues and restores the offset saved for this file. A file seen for the first time
     * starts from the offset last used for the same Apple TV title, since releases of one
     * title are often close. When Home Assistant drives playback, it sends POST /offset right
     * after uploading a subtitle, overriding this default cleanly.
     */
    private void loadSubtitle(String name, List<Cue> cues) {
        engine.load(name, cues);
        String title = appleTv == null ? "" : appleTv.titleKey();
        long offset = 0;
        if (prefs.contains("offset_file:" + name)) {
            offset = prefs.getLong("offset_file:" + name, 0);
        } else if (!title.isEmpty()) {
            offset = prefs.getLong("offset_title:" + title, 0);
        }
        engine.setOffset(offset);
    }

    private void setEnabled(boolean on) {
        engine.setEnabled(on);
        prefs.edit().putBoolean("enabled", on).apply();
        showNotice(getString(on ? R.string.subtitles_on : R.string.subtitles_off), 2000);
    }

    private void setOffset(long ms) {
        engine.setOffset(ms);
        saveOffset(ms);
        showNotice(getString(R.string.offset_notice, ms / 1000.0), 2000);
    }

    /** Handles commands sent by CommandReceiver or `am start-foreground-service -a`. */
    private void handleCommand(Intent intent) {
        String command = intent.getAction().substring(COMMAND_PREFIX.length());
        switch (command) {
            case "SUBTITLES_ON": setEnabled(true); break;
            case "SUBTITLES_OFF": setEnabled(false); break;
            case "SUBTITLES_TOGGLE": setEnabled(!engine.isEnabled()); break;
            case "OFFSET_RESET": setOffset(0); break;
            // Positive seconds show subtitles later.
            case "OFFSET_SHIFT": setOffset(engine.offsetMs() + Math.round(secondsExtra(intent) * 1000)); break;
            case "OFFSET_SET": setOffset(Math.round(secondsExtra(intent) * 1000)); break;
            case "SUBTITLES_MATCH":
                if (appleTv != null) appleTv.reload();
                break;
            default:
                Log.w(TAG, "Unknown command " + command);
        }
    }

    /** Reads the "seconds" extra, which senders may give as a number or a string. */
    private static double secondsExtra(Intent intent) {
        Object v = intent.getExtras() == null ? null : intent.getExtras().get("seconds");
        if (v instanceof Number) return ((Number) v).doubleValue();
        if (v instanceof String) return Double.parseDouble((String) v);
        throw new IllegalArgumentException("missing seconds extra");
    }

    private void saveOffset(long ms) {
        SharedPreferences.Editor e = prefs.edit();
        String name = engine.name();
        if (!name.isEmpty()) e.putLong("offset_file:" + name, ms);
        String title = appleTv == null ? "" : appleTv.titleKey();
        if (!title.isEmpty()) e.putLong("offset_title:" + title, ms);
        e.apply();
    }

    /** Temporarily shows a message in place of the current subtitle, even if none is loaded. */
    private void showNotice(String text, long durationMs) {
        notice = text;
        noticeUntil = SystemClock.elapsedRealtime() + durationMs;
    }

    private String apiKey() throws Exception {
        String key = prefs.getString("os_api_key", "");
        if (key.isEmpty()) throw new IllegalStateException("OpenSubtitles API key is not set");
        return key;
    }

    private List<String> languages() {
        List<String> out = new ArrayList<>();
        for (String l : prefs.getString("languages", "en").split(",")) {
            String code = l.trim().toLowerCase(Locale.ROOT);
            // OpenSubtitles has no plain "zh"; Simplified Chinese is "zh-cn".
            if (code.equals("zh") || code.equals("cn") || code.equals("zh-hans")) code = "zh-cn";
            if (code.equals("zh-hant")) code = "zh-tw";
            if (!code.isEmpty() && !out.contains(code)) out.add(code);
        }
        return out;
    }

    private JSONObject settingsJson() throws Exception {
        String key = prefs.getString("os_api_key", "");
        return ok()
                .put("api_key_set", !key.isEmpty())
                .put("api_key_hint", key.length() > 4 ? "…" + key.substring(key.length() - 4) : "")
                .put("languages", prefs.getString("languages", "en"));
    }

    private static JSONObject ok() throws Exception {
        return new JSONObject().put("ok", true);
    }

    private byte[] readAsset(String name) throws Exception {
        try (InputStream in = getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_DETACH.equals(action)) {
            detachOverlay();
        } else if (ACTION_ATTACH.equals(action)) {
            main.removeCallbacks(attach);
            main.postDelayed(attach, ATTACH_DELAY_MS);
        } else if (action != null && action.startsWith(COMMAND_PREFIX)) {
            try {
                handleCommand(intent);
            } catch (RuntimeException e) {
                Log.w(TAG, "Bad command " + action, e);
            }
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        main.removeCallbacks(tick);
        if (appleTv != null) appleTv.stop();
        if (httpsServer != null) httpsServer.shutdown();
        if (server != null) server.shutdown();
        if (view != null && view.isAttachedToWindow()) wm.removeView(view);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
