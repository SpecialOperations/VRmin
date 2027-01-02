package org.questvrbridge.client;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * Multi-language localization for Obelisk VR matching Obelisk FX's 8 languages:
 * en, ja, zh-Hans, es, de, fr, it, pt-BR (plus "auto" following the Quest system locale).
 *
 * Source keys are the Spanish strings embedded in Java code. English lives in {@link I18nEn};
 * additional languages are loaded lazily from {@code assets/i18n/<code>.json} and fall back to
 * English before the raw Spanish key so missing entries never leak Spanish to other locales.
 */
final class I18n {
    private I18n() { }

    private static final String TAG = "ObeliskI18n";
    private static final String[] CODES = {
        "auto", "en", "ja", "zh-Hans", "es", "de", "fr", "it", "pt-BR"
    };

    private static Context appCtx;
    private static SharedPreferences prefs;

    private static final Map<String, String> EN = new HashMap<>();
    static { I18nEn.fill(EN); }

    private static String cachedCode = null;
    private static Map<String, String> cachedMap = null;

    static void init(Context c) {
        if (c == null) return;
        if (appCtx == null) appCtx = c.getApplicationContext();
        if (prefs == null) prefs = appCtx.getSharedPreferences("qvb", Context.MODE_PRIVATE);
    }

    static String[] supportedCodes() { return CODES; }

    /** Stored preference: "auto" (default) or one of the 8 language codes. */
    static String prefLang() {
        if (prefs == null) return "auto";
        String stored = prefs.getString("lang", "auto");
        for (String code : CODES) if (code.equals(stored)) return stored;
        return "auto";
    }

    /** Resolved active language code (never "auto"). */
    static String lang() {
        String p = prefLang();
        return "auto".equals(p) ? resolveSystemLang() : p;
    }

    static String resolveSystemLang() {
        Locale loc = Locale.getDefault();
        if (loc == null) return "en";
        String l = loc.getLanguage();
        if ("ja".equals(l)) return "ja";
        if ("zh".equals(l)) return "zh-Hans";
        if ("es".equals(l)) return "es";
        if ("de".equals(l)) return "de";
        if ("fr".equals(l)) return "fr";
        if ("it".equals(l)) return "it";
        if ("pt".equals(l)) return "pt-BR";
        return "en";
    }

    static Locale locale() {
        switch (lang()) {
            case "ja": return Locale.JAPANESE;
            case "zh-Hans": return Locale.SIMPLIFIED_CHINESE;
            case "es": return new Locale("es");
            case "de": return Locale.GERMAN;
            case "fr": return Locale.FRENCH;
            case "it": return Locale.ITALIAN;
            case "pt-BR": return new Locale("pt", "BR");
            default: return Locale.US;
        }
    }

    static String nativeLabel(String code) {
        switch (code) {
            case "auto": return t("Automático (Sistema)");
            case "en": return "English";
            case "ja": return "日本語";
            case "zh-Hans": return "简体中文";
            case "es": return "Español";
            case "de": return "Deutsch";
            case "fr": return "Français";
            case "it": return "Italiano";
            case "pt-BR": return "Português (Brasil)";
            default: return "English";
        }
    }

    static String currentDisplayLabel() {
        String pref = prefLang();
        if ("auto".equals(pref)) {
            return f("Automático · %s", nativeLabel(resolveSystemLang()));
        }
        return nativeLabel(pref);
    }

    static boolean english() { return !"es".equals(lang()); }

    static synchronized void setLang(String l) {
        if (prefs == null) return;
        String valid = "auto";
        for (String code : CODES) if (code.equals(l)) { valid = code; break; }
        prefs.edit().putString("lang", valid).apply();
        cachedCode = null;
        cachedMap = null;
    }

    private static synchronized Map<String, String> assetMapFor(String code) {
        if (code.equals(cachedCode) && cachedMap != null) return cachedMap;
        Map<String, String> m = new HashMap<>();
        if (appCtx != null) {
            try (InputStream in = appCtx.getAssets().open("i18n/" + code + ".json")) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                JSONObject obj = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
                Iterator<String> it = obj.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    String v = obj.optString(k, null);
                    if (v != null && !v.isEmpty()) m.put(k, v);
                }
            } catch (Throwable e) {
                Log.w(TAG, "Failed to load i18n/" + code + ".json: " + e.getMessage());
            }
        }
        cachedCode = code;
        cachedMap = m;
        return m;
    }

    /** Translated text for the active language. */
    static String t(String es) {
        if (es == null) return null;
        String code = lang();
        if ("es".equals(code)) return es;
        if ("en".equals(code)) {
            String en = EN.get(es);
            return en != null ? en : es;
        }
        String tr = assetMapFor(code).get(es);
        if (tr != null) return tr;
        String en = EN.get(es);
        return en != null ? en : es;
    }

    /** Formatted translated text: f("Conectado a %s", name). */
    static String f(String es, Object... args) {
        try {
            return String.format(locale(), t(es), args);
        } catch (Throwable ignored) {
            String en = EN.get(es);
            return String.format(Locale.US, en != null ? en : es, args);
        }
    }
}
