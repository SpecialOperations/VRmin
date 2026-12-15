package org.questvrbridge.client;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import static org.questvrbridge.client.Ui.dp;

/**
 * XSOverlay-styled floating virtual keyboard for typing on Mac (EN/ES layouts, accents, macOS
 * shortcuts, and media keys). Styled in matte obsidian dark with XSOverlay Cyan active states.
 */
final class KeyboardUi {
    interface Host { void closeKeyboard(); }

    private static final int COL_BG       = Color.argb(242, 17, 19, 25);   // #F2111319
    private static final int COL_BORDER   = Color.argb(56, 255, 255, 255);
    private static final int COL_KEY      = Color.argb(255, 30, 34, 46);   // #1E222E
    private static final int COL_KEY_MOD  = Color.argb(255, 42, 48, 64);   // #2A3040
    private static final int COL_CYAN     = Color.rgb(0, 209, 255);        // #00D1FF
    private static final int COL_DARK_TXT = Color.rgb(10, 14, 20);
    private static final int COL_RED      = Color.rgb(239, 68, 68);

    private final Context ctx;
    private final Host host;
    private final FrameLayout root;
    private final LinearLayout rows;
    private boolean shift = false, caps = false, symbols = false;
    private String accent = null;
    private long lastShift = 0;

    KeyboardUi(Context c, Host h) {
        ctx = c; host = h;
        root = new FrameLayout(c);
        root.setBackgroundColor(Color.TRANSPARENT);
        rows = new LinearLayout(c);
        rows.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COL_BG);
        bg.setCornerRadius(dp(c, 14));
        bg.setStroke(dp(c, 1), COL_BORDER);
        rows.setBackground(bg);
        rows.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 14));
        root.addView(rows, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        render();
    }

    View view() { return root; }

    private static final String[][] LETTERS_EN = {
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
            {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
            {"a", "s", "d", "f", "g", "h", "j", "k", "l", "'"},
            {"z", "x", "c", "v", "b", "n", "m", ",", ".", "/"}};
    private static final String[][] LETTERS_ES = {
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
            {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
            {"a", "s", "d", "f", "g", "h", "j", "k", "l", "ñ"},
            {"z", "x", "c", "v", "b", "n", "m", ",", ".", "-"}};
    private static final String[][] SYMBOLS = {
            {"!", "@", "#", "$", "%", "&", "/", "(", ")", "="},
            {"?", "¿", "¡", "'", "\"", ":", ";", "_", "+", "*"},
            {"<", ">", "[", "]", "{", "}", "\\", "|", "^", "~"},
            {"€", "°", "`", "´", "¨", "·", "ç", "…", "«", "»"}};

    private void send(String json) { Link.I.send(json); }
    private void text(String t) {
        try { send(new JSONObject().put("type", "kb").put("text", t).toString()); } catch (Exception ignored) { }
    }
    private void key(String k, String... mods) {
        try {
            JSONObject o = new JSONObject().put("type", "kb").put("k", k);
            if (mods.length > 0) { JSONArray a = new JSONArray(); for (String m : mods) a.put(m); o.put("mods", a); }
            send(o.toString());
        } catch (Exception ignored) { }
    }

    private String withAccent(String ch) {
        if (accent == null) return ch;
        String a = accent; accent = null;
        String base = "aeiouAEIOU", acute = "áéíóúÁÉÍÓÚ", diae = "äëïöüÄËÏÖÜ";
        int i = base.indexOf(ch);
        if (i < 0) return a + ch;
        return String.valueOf((a.equals("¨") ? diae : acute).charAt(i));
    }

    private void tap(String ch) {
        if (ch.equals("´") || ch.equals("¨")) { accent = ch; render(); return; }
        boolean had = accent != null;
        String out = (shift || caps) && !symbols ? ch.toUpperCase() : ch;
        text(withAccent(out));
        if (shift && !caps) { shift = false; render(); }
        else if (had) render();
    }

    private TextView keyView(String label, float weight, boolean mod, Runnable act) {
        TextView k = Ui.label(ctx, label, label.length() > 2 ? 15 : 21, Color.WHITE, true);
        k.setGravity(Gravity.CENTER);
        k.setBackground(Ui.hoverable(ctx, mod ? COL_KEY_MOD : COL_KEY, 8, false));
        k.setClickable(true);
        k.setOnClickListener(v -> act.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(ctx, 54), weight);
        lp.setMargins(dp(ctx, 3), dp(ctx, 3), dp(ctx, 3), dp(ctx, 3));
        k.setLayoutParams(lp);
        return k;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        rows.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    private void render() {
        rows.removeAllViews();
        boolean en = I18n.english();
        // Top utility row: Esc, Tab, Mac shortcuts, media/volume, and close
        LinearLayout top = row();
        top.addView(keyView("Esc", 1f, true, () -> key("escape")));
        top.addView(keyView("Tab", 1f, true, () -> key("tab")));
        top.addView(keyView("⌘Tab", 1.15f, true, () -> key("tab", "cmd")));
        top.addView(keyView("⌘Spc", 1.15f, true, () -> key("space", "cmd")));
        top.addView(keyView("⌘C", 0.95f, true, () -> key("c", "cmd")));
        top.addView(keyView("⌘V", 0.95f, true, () -> key("v", "cmd")));
        top.addView(keyView("⌘Z", 0.95f, true, () -> key("z", "cmd")));
        top.addView(keyView("⏯", 0.9f, true, () -> key("playpause")));
        top.addView(keyView("🔉", 0.9f, true, () -> key("voldown")));
        top.addView(keyView("🔊", 0.9f, true, () -> key("volup")));
        TextView close = keyView("✕", 1f, true, host::closeKeyboard);
        close.setBackground(Ui.hoverable(ctx, Color.argb(56, 239, 68, 68), 8, false));
        close.setTextColor(COL_RED);
        close.setTextSize(22);
        top.addView(close);

        String[][] set = symbols ? SYMBOLS : (en ? LETTERS_EN : LETTERS_ES);
        for (int r = 0; r < set.length; r++) {
            LinearLayout row = row();
            if (r == 3 && !symbols) {
                String sl = caps ? "⇪" : "⇧";
                TextView sh = keyView(sl, 1.4f, true, () -> {
                    long now = System.currentTimeMillis();
                    if (caps) { caps = false; shift = false; }
                    else if (shift && now - lastShift < 400) caps = true;
                    else shift = !shift;
                    lastShift = now;
                    render();
                });
                if (shift || caps) {
                    sh.setBackground(Ui.hoverable(ctx, COL_CYAN, 8, false));
                    sh.setTextColor(COL_DARK_TXT);
                }
                row.addView(sh);
            }
            for (String ch : set[r]) {
                String shown = (shift || caps) && !symbols ? ch.toUpperCase() : ch;
                row.addView(keyView(shown, 1, false, () -> tap(ch)));
            }
            if (r == 0) row.addView(keyView("⌫", 1.4f, true, () -> { accent = null; key("delete"); }));
            if (r == 2) {
                if (en) row.addView(keyView(";", 1, false, () -> tap(";")));
                else {
                    TextView ac = keyView("´", 1, accent != null, () -> { accent = accent == null ? "´" : null; render(); });
                    if (accent != null) { ac.setBackground(Ui.hoverable(ctx, COL_CYAN, 8, false)); ac.setTextColor(COL_DARK_TXT); }
                    row.addView(ac);
                }
            }
            if (r == 1) {
                TextView ret = keyView("⏎", 1.4f, true, () -> key("return"));
                ret.setTextColor(COL_CYAN);
                row.addView(ret);
            }
        }
        LinearLayout bottom = row();
        bottom.addView(keyView(symbols ? "abc" : "#+=", 1.4f, true, () -> { symbols = !symbols; render(); }));
        bottom.addView(keyView("⌘A", 1, true, () -> key("a", "cmd")));
        bottom.addView(keyView("@", 1, false, () -> text("@")));
        bottom.addView(keyView(I18n.t("espacio"), 4.2f, false, () -> { accent = null; text(" "); }));
        bottom.addView(keyView("←", 1, true, () -> key("left")));
        bottom.addView(keyView("↑", 1, true, () -> key("up")));
        bottom.addView(keyView("↓", 1, true, () -> key("down")));
        bottom.addView(keyView("→", 1, true, () -> key("right")));
    }
}
