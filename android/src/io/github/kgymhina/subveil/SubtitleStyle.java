package io.github.kgymhina.subveil;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Persists and applies subtitle typography, colors, opacity, and screen placement. */
final class SubtitleStyle {
    static final float DEFAULT_TEXT_PX = 40f;
    static final String DEFAULT_FONT = "sans-serif";
    static final boolean DEFAULT_BOLD = false;
    static final String DEFAULT_TEXT_COLOR = "#FFFFFF";
    static final int DEFAULT_TEXT_OPACITY = 100;
    static final String DEFAULT_BG_COLOR = "#000000";
    static final int DEFAULT_BG_OPACITY = 40;
    static final boolean DEFAULT_SHADOW = true;
    static final float DEFAULT_VERTICAL_PCT = 6f;
    static final float DEFAULT_HORIZONTAL_PCT = 0f;
    static final int DEFAULT_MAX_WIDTH_PCT = 85;
    static final String CUSTOM_FONT_FILE = "custom_font.ttf";

    private static final Set<String> VALID_FONTS = new HashSet<>(Arrays.asList(
            "sans-serif", "sans-serif-medium", "sans-serif-condensed",
            "serif", "monospace", "casual", "custom"
    ));

    float textSizePx;
    String fontFamily;
    boolean fontBold;
    String textColor;
    int textOpacity;
    String bgColor;
    int bgOpacity;
    boolean textShadow;
    float verticalPosPct;
    float horizontalPosPct;
    int maxWidthPct;
    String customFontName;

    static SubtitleStyle load(SharedPreferences prefs) {
        SubtitleStyle s = new SubtitleStyle();
        s.textSizePx = clamp(prefs.getFloat("text_px", DEFAULT_TEXT_PX), 12f, 200f);
        s.fontFamily = sanitizeFont(prefs.getString("font_family", DEFAULT_FONT));
        s.fontBold = prefs.getBoolean("font_bold", DEFAULT_BOLD);
        s.textColor = sanitizeHex(prefs.getString("text_color", DEFAULT_TEXT_COLOR), DEFAULT_TEXT_COLOR);
        s.textOpacity = clamp(prefs.getInt("text_opacity", DEFAULT_TEXT_OPACITY), 0, 100);
        s.bgColor = sanitizeHex(prefs.getString("bg_color", DEFAULT_BG_COLOR), DEFAULT_BG_COLOR);
        s.bgOpacity = clamp(prefs.getInt("bg_opacity", DEFAULT_BG_OPACITY), 0, 100);
        s.textShadow = prefs.getBoolean("text_shadow", DEFAULT_SHADOW);
        s.verticalPosPct = clamp(prefs.getFloat("vertical_pos_pct", DEFAULT_VERTICAL_PCT), 0f, 90f);
        s.horizontalPosPct = clamp(prefs.getFloat("horizontal_pos_pct", DEFAULT_HORIZONTAL_PCT), -40f, 40f);
        s.maxWidthPct = clamp(prefs.getInt("max_width_pct", DEFAULT_MAX_WIDTH_PCT), 40, 100);
        s.customFontName = prefs.getString("custom_font_name", "");
        return s;
    }

    static SubtitleStyle defaults(SharedPreferences prefs) {
        SubtitleStyle s = new SubtitleStyle();
        s.textSizePx = DEFAULT_TEXT_PX;
        s.fontFamily = DEFAULT_FONT;
        s.fontBold = DEFAULT_BOLD;
        s.textColor = DEFAULT_TEXT_COLOR;
        s.textOpacity = DEFAULT_TEXT_OPACITY;
        s.bgColor = DEFAULT_BG_COLOR;
        s.bgOpacity = DEFAULT_BG_OPACITY;
        s.textShadow = DEFAULT_SHADOW;
        s.verticalPosPct = DEFAULT_VERTICAL_PCT;
        s.horizontalPosPct = DEFAULT_HORIZONTAL_PCT;
        s.maxWidthPct = DEFAULT_MAX_WIDTH_PCT;
        s.customFontName = prefs.getString("custom_font_name", "");
        return s;
    }

    void updateFrom(JSONObject o) {
        if (o.has("text_size_px")) {
            textSizePx = clamp((float) o.optDouble("text_size_px", textSizePx), 12f, 200f);
        }
        if (o.has("font_family")) {
            fontFamily = sanitizeFont(o.optString("font_family", fontFamily));
        }
        if (o.has("font_bold")) {
            fontBold = o.optBoolean("font_bold", fontBold);
        }
        if (o.has("text_color")) {
            textColor = sanitizeHex(o.optString("text_color", textColor), textColor);
        }
        if (o.has("text_opacity")) {
            textOpacity = clamp(o.optInt("text_opacity", textOpacity), 0, 100);
        }
        if (o.has("bg_color")) {
            bgColor = sanitizeHex(o.optString("bg_color", bgColor), bgColor);
        }
        if (o.has("bg_opacity")) {
            bgOpacity = clamp(o.optInt("bg_opacity", bgOpacity), 0, 100);
        }
        if (o.has("text_shadow")) {
            textShadow = o.optBoolean("text_shadow", textShadow);
        }
        if (o.has("vertical_pos_pct")) {
            verticalPosPct = clamp((float) o.optDouble("vertical_pos_pct", verticalPosPct), 0f, 90f);
        }
        if (o.has("horizontal_pos_pct")) {
            horizontalPosPct = clamp((float) o.optDouble("horizontal_pos_pct", horizontalPosPct), -40f, 40f);
        }
        if (o.has("max_width_pct")) {
            maxWidthPct = clamp(o.optInt("max_width_pct", maxWidthPct), 40, 100);
        }
    }

    void save(SharedPreferences prefs) {
        prefs.edit()
                .putFloat("text_px", textSizePx)
                .putString("font_family", fontFamily)
                .putBoolean("font_bold", fontBold)
                .putString("text_color", textColor)
                .putInt("text_opacity", textOpacity)
                .putString("bg_color", bgColor)
                .putInt("bg_opacity", bgOpacity)
                .putBoolean("text_shadow", textShadow)
                .putFloat("vertical_pos_pct", verticalPosPct)
                .putFloat("horizontal_pos_pct", horizontalPosPct)
                .putInt("max_width_pct", maxWidthPct)
                .apply();
    }

    JSONObject toJson() throws JSONException {
        return new JSONObject()
                .put("text_size_px", textSizePx)
                .put("font_family", fontFamily)
                .put("font_bold", fontBold)
                .put("text_color", textColor)
                .put("text_opacity", textOpacity)
                .put("bg_color", bgColor)
                .put("bg_opacity", bgOpacity)
                .put("text_shadow", textShadow)
                .put("vertical_pos_pct", verticalPosPct)
                .put("horizontal_pos_pct", horizontalPosPct)
                .put("max_width_pct", maxWidthPct)
                .put("custom_font_name", customFontName);
    }

    void apply(Context context, WindowManager wm, TextView view, WindowManager.LayoutParams lp) {
        int[] screen = screenSize(wm);
        int screenW = screen[0];
        int screenH = screen[1];

        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, textSizePx);
        int tfStyle = fontBold ? Typeface.BOLD : Typeface.NORMAL;
        File customFile = new File(context.getFilesDir(), CUSTOM_FONT_FILE);
        if ("custom".equals(fontFamily) && customFile.isFile()) {
            try {
                view.setTypeface(Typeface.createFromFile(customFile), tfStyle);
            } catch (Exception e) {
                view.setTypeface(Typeface.create("sans-serif", tfStyle));
            }
        } else {
            view.setTypeface(Typeface.create(fontFamily, tfStyle));
        }

        int fg = withAlpha(parseColor(textColor, Color.WHITE), textOpacity);
        view.setTextColor(fg);
        if (textShadow && textOpacity > 0) {
            int shadowAlpha = Math.round(255f * textOpacity / 100f);
            view.setShadowLayer(Math.max(4f, textSizePx * 0.14f), 0f, 0f, Color.argb(shadowAlpha, 0, 0, 0));
        } else {
            view.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
        }

        if (bgOpacity <= 0) {
            view.setBackground(null);
        } else {
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(withAlpha(parseColor(bgColor, Color.BLACK), bgOpacity));
            bg.setCornerRadius(Math.max(6f, textSizePx * 0.22f));
            view.setBackground(bg);
        }

        int padH = Math.max(16, Math.round(textSizePx * 0.65f));
        int padV = Math.max(6, Math.round(textSizePx * 0.2f));
        view.setPadding(padH, padV, padH, padV);
        view.setGravity(Gravity.CENTER);
        view.setMaxWidth(Math.max(200, Math.round(screenW * maxWidthPct / 100f)));

        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        int yPx = Math.round(screenH * verticalPosPct / 100f);
        int maxY = Math.max(0, screenH - Math.round(textSizePx * 2.2f));
        lp.y = clamp(yPx, 0, maxY);
        lp.x = Math.round(screenW * horizontalPosPct / 100f);
    }

    @SuppressWarnings("deprecation")
    private static int[] screenSize(WindowManager wm) {
        if (wm != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Rect b = wm.getCurrentWindowMetrics().getBounds();
                if (b.width() > 0 && b.height() > 0) return new int[]{b.width(), b.height()};
            }
            DisplayMetrics dm = new DisplayMetrics();
            if (wm.getDefaultDisplay() != null) {
                wm.getDefaultDisplay().getRealMetrics(dm);
                if (dm.widthPixels > 0 && dm.heightPixels > 0) {
                    return new int[]{dm.widthPixels, dm.heightPixels};
                }
            }
        }
        return new int[]{1920, 1080};
    }

    private static String sanitizeFont(String f) {
        if (f == null) return DEFAULT_FONT;
        String clean = f.trim().toLowerCase(Locale.ROOT);
        return VALID_FONTS.contains(clean) ? clean : DEFAULT_FONT;
    }

    private static String sanitizeHex(String hex, String fallback) {
        if (hex == null) return fallback;
        String s = hex.trim();
        if (!s.startsWith("#")) s = "#" + s;
        if (s.length() == 4) {
            s = "#" + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2) + s.charAt(3) + s.charAt(3);
        }
        if (s.length() != 7) return fallback;
        try {
            Color.parseColor(s);
            return s.toUpperCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    private static int parseColor(String hex, int fallback) {
        try {
            return Color.parseColor(hex);
        } catch (Exception e) {
            return fallback;
        }
    }

    private static int withAlpha(int rgb, int opacityPct) {
        int a = Math.round(255f * clamp(opacityPct, 0, 100) / 100f);
        return (a << 24) | (rgb & 0x00FFFFFF);
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
