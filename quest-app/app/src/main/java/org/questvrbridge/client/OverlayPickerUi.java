package org.questvrbridge.client;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

import static org.questvrbridge.client.Ui.dp;

/**
 * XSOverlay-inspired floating Layout Mode & Window Manager toolbar that spawns above the wrist.
 * Supports persistent Layout Presets (1..3), Mac displays & app windows, recenter, clear, wrist
 * swap, toast preview, and per-window Pin, Lock, Anchor (World / Head / Left Hand / Right Hand),
 * Opacity, and Capture FPS (15 / 30 / 60) controls.
 */
final class OverlayPickerUi implements Link.Listener {
    static final class OpenOverlay {
        final int id;
        final String name;
        final boolean pinned;
        final boolean locked;
        final int opacityPct;   // 30..100 (or global default)
        final int fps;          // 15, 30, or 60
        final int anchorMode;   // 0=World, 1=Head, 2=L-Hand, 3=R-Hand
        OpenOverlay(int id, String name, boolean pinned, boolean locked, int opacityPct, int fps, int anchorMode) {
            this.id = id;
            this.name = name;
            this.pinned = pinned;
            this.locked = locked;
            this.opacityPct = opacityPct;
            this.fps = fps;
            this.anchorMode = anchorMode;
        }
    }

    interface Host {
        void closePicker();
        boolean isEditMode();
        String shortcut();
        void setEditMode(boolean on);
        int activeSet();
        void selectSet(int idx);
        boolean isDesktopOpen();
        void toggleDesktop();
        void recenterWorkspace();
        boolean isKeyboardOpen();
        void toggleKeyboard();
        void clearActiveLayout();
        boolean isWindowOpen(int id);
        void toggleGameWindow(int id, String app, String title, int w, int h);
        List<OpenOverlay> openOverlays();
        void togglePinned(int id);
        void toggleLocked(int id);
        void adjustOpacity(int id, int deltaPct);
        void cycleFps(int id);
        void cycleAnchor(int id);
        void closeOverlay(int id);
        void setWatchHand(int hand);
        int watchHand();
        default void toggleGameMenu() { }
    }

    // XSOverlay matte obsidian + cyan / amber palette
    private static final int COL_BG        = Color.argb(242, 17, 19, 25);   // #F2111319
    private static final int COL_SUBCARD   = Color.argb(255, 27, 30, 40);   // #1B1E28
    private static final int COL_TILE      = Color.argb(255, 36, 41, 54);   // #242936
    private static final int COL_BORDER    = Color.argb(56, 255, 255, 255);
    private static final int COL_BORDER_LM = Color.argb(230, 255, 184, 41); // #E6FFB829
    private static final int COL_CYAN      = Color.rgb(0, 209, 255);        // #00D1FF
    private static final int COL_CYAN_BG   = Color.argb(50, 0, 209, 255);
    private static final int COL_AMBER     = Color.rgb(255, 184, 41);       // #FFB829
    private static final int COL_GREEN     = Color.rgb(34, 197, 94);
    private static final int COL_RED       = Color.rgb(239, 68, 68);
    private static final int COL_DARK      = Color.rgb(10, 14, 20);
    private static final int COL_MUTED     = Color.argb(175, 184, 194, 210);

    private final Context ctx;
    private final Host host;
    private final FrameLayout root;
    private final LinearLayout card;
    private final TextView titleTv, doneBtn;
    private final LinearLayout actionsRow, layoutsRow, list;
    private String lastSig = "";
    private int confirmClearSet = -1;
    private final Runnable cancelClear = () -> { confirmClearSet = -1; render(true); };

    private void confirmClear() {
        root.removeCallbacks(cancelClear);
        if (confirmClearSet == host.activeSet()) {
            confirmClearSet = -1;
            host.clearActiveLayout();
        } else {
            confirmClearSet = host.activeSet();
            root.postDelayed(cancelClear, 3000);
        }
    }

    OverlayPickerUi(Context c, Host h) {
        ctx = c;
        host = h;
        root = new FrameLayout(c);
        root.setBackgroundColor(Color.TRANSPARENT);

        card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(c, 15), dp(c, 13), dp(c, 15), dp(c, 13));
        root.addView(card, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Header
        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        titleTv = Ui.label(c, I18n.t("Modo de diseño"), 17, Color.WHITE, true);
        head.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        head.addView(iconBtn("⚙", host::toggleGameMenu));
        head.addView(iconBtn("🔔", () -> Link.I.send("{\"type\":\"xstest\"}")));
        head.addView(iconBtn("↻", () -> Link.I.send("{\"type\":\"scanwins\"}")));
        head.addView(iconBtn("⇄", () -> host.setWatchHand(host.watchHand() == 0 ? 1 : 0)));
        doneBtn = Ui.label(c, I18n.t("Listo"), 14, COL_DARK, true);
        doneBtn.setGravity(Gravity.CENTER);
        doneBtn.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        doneBtn.setClickable(true);
        doneBtn.setOnClickListener(v -> {
            if (host.isEditMode()) host.setEditMode(false);
            else host.closePicker();
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(c, 34));
        dlp.leftMargin = dp(c, 6);
        doneBtn.setLayoutParams(dlp);
        head.addView(doneBtn);
        card.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Quick Layout Actions Row (+ Screen, Recenter, Keyboard, Clear)
        actionsRow = new LinearLayout(c);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 38));
        alp.topMargin = dp(c, 10);
        card.addView(actionsRow, alp);

        // Persistent Layout Presets Bar (Layout 1 | Layout 2 | Layout 3)
        layoutsRow = new LinearLayout(c);
        layoutsRow.setOrientation(LinearLayout.HORIZONTAL);
        layoutsRow.setGravity(Gravity.CENTER_VERTICAL);
        layoutsRow.setPadding(dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 4));
        GradientDrawable lbg = new GradientDrawable();
        lbg.setColor(COL_SUBCARD);
        lbg.setCornerRadius(dp(c, 10));
        layoutsRow.setBackground(lbg);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 38));
        llp.topMargin = dp(c, 8);
        card.addView(layoutsRow, llp);

        // Scrollable Active Overlays (Pin / Lock / Anchor / Opacity / FPS) + Displays + Mac Windows
        ScrollView scroll = new ScrollView(c);
        list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        slp.topMargin = dp(c, 8);
        card.addView(scroll, slp);

        render(true);
    }

    View view() { return root; }

    void start() {
        Link.I.addListener(this);
        Link.I.send("{\"type\":\"scanwins\"}");
        render(true);
    }

    void stop() { root.removeCallbacks(cancelClear); Link.I.removeListener(this); }

    @Override public void onState(JSONObject o) { root.post(() -> render(false)); }
    @Override public void onConnection(boolean connected, String name) { root.post(() -> render(true)); }

    private TextView iconBtn(String label, Runnable act) {
        TextView b = Ui.label(ctx, label, 15, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.hoverable(ctx, COL_TILE, 8, false));
        b.setClickable(true);
        b.setOnClickListener(v -> act.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(ctx, 35), dp(ctx, 34));
        lp.leftMargin = dp(ctx, 5);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView actionChip(String label, float weight, int bgCol, int tc, Runnable act) {
        TextView b = Ui.label(ctx, label, 13, tc, true);
        b.setGravity(Gravity.CENTER);
        b.setMaxLines(1);
        b.setBackground(Ui.hoverable(ctx, bgCol, 9, false));
        b.setClickable(true);
        b.setOnClickListener(v -> { act.run(); render(true); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins(dp(ctx, 2), 0, dp(ctx, 2), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView modChip(String label, int bgCol, int tc, Runnable act) {
        TextView b = Ui.label(ctx, label, 14, tc, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.hoverable(ctx, bgCol, 8, false));
        b.setClickable(true);
        b.setOnClickListener(v -> { act.run(); render(true); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(ctx, 35), dp(ctx, 32));
        lp.leftMargin = dp(ctx, 5);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView miniPill(String label, float weight, int bgCol, int tc, Runnable act) {
        TextView b = Ui.label(ctx, label, 11, tc, true);
        b.setGravity(Gravity.CENTER);
        b.setMaxLines(1);
        b.setBackground(Ui.hoverable(ctx, bgCol, 7, false));
        b.setClickable(true);
        b.setOnClickListener(v -> { act.run(); render(true); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(ctx, 28), weight);
        lp.setMargins(dp(ctx, 2), 0, dp(ctx, 2), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void addHeader(String txt) {
        TextView h = Ui.label(ctx, txt, 11, COL_MUTED, true);
        h.setPadding(dp(ctx, 4), dp(ctx, 8), dp(ctx, 4), dp(ctx, 4));
        list.addView(h);
    }

    private static String anchorLabel(int mode) {
        switch (mode) {
            case 1: return "👤 " + I18n.t("Cabeza");
            case 2: return "✋ " + I18n.t("Mano izq.");
            case 3: return "🤚 " + I18n.t("Mano der.");
            default: return "🌐 " + I18n.t("Mundo");
        }
    }

    private void addActiveOverlayRow(OpenOverlay ov) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 9), dp(ctx, 8));
        GradientDrawable rbg = new GradientDrawable();
        rbg.setColor(COL_SUBCARD);
        rbg.setCornerRadius(dp(ctx, 10));
        rbg.setStroke(dp(ctx, 1), ov.locked ? Color.argb(140, 255, 184, 41) : (ov.pinned ? Color.argb(120, 0, 209, 255) : Color.argb(30, 255, 255, 255)));
        box.setBackground(rbg);

        // Top row: Name + status + Pin / Lock / Close
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = Ui.label(ctx, ov.name, 14, Color.WHITE, true);
        t1.setSingleLine(true);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t1);

        String stateTxt = (ov.pinned ? I18n.t("Fijada") : I18n.t("Solo diseño")) + (ov.locked ? " · " + I18n.t("Bloqueada") : "");
        TextView t2 = Ui.label(ctx, stateTxt, 11, ov.locked ? COL_AMBER : (ov.pinned ? COL_CYAN : COL_MUTED), false);
        t2.setSingleLine(true);
        col.addView(t2);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.addView(modChip("📌", ov.pinned ? COL_CYAN : COL_TILE, ov.pinned ? COL_DARK : COL_MUTED, () -> host.togglePinned(ov.id)));
        row.addView(modChip("🔒", ov.locked ? COL_AMBER : COL_TILE, ov.locked ? COL_DARK : COL_MUTED, () -> host.toggleLocked(ov.id)));
        row.addView(modChip("✕", Color.argb(46, 239, 68, 68), COL_RED, () -> host.closeOverlay(ov.id)));
        box.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Bottom row: Anchor (World / Head / L-Hand / R-Hand) + Opacity (- / % / +) + Capture FPS
        LinearLayout sub = new LinearLayout(ctx);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        sub.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(ctx, 7);

        boolean anchored = ov.anchorMode != 0;
        sub.addView(miniPill(anchorLabel(ov.anchorMode), 1.45f, anchored ? COL_CYAN_BG : COL_TILE, anchored ? COL_CYAN : Color.WHITE, () -> host.cycleAnchor(ov.id)));
        sub.addView(miniPill("−", 0.50f, COL_TILE, Color.WHITE, () -> host.adjustOpacity(ov.id, -10)));
        TextView opTv = Ui.label(ctx, ov.opacityPct + "%", 11, COL_MUTED, true);
        opTv.setGravity(Gravity.CENTER);
        opTv.setMaxLines(1);
        sub.addView(opTv, new LinearLayout.LayoutParams(0, dp(ctx, 28), 0.72f));
        sub.addView(miniPill("+", 0.50f, COL_TILE, Color.WHITE, () -> host.adjustOpacity(ov.id, 10)));
        int fpsColor = ov.fps >= 60 ? COL_GREEN : (ov.fps <= 15 ? COL_AMBER : Color.WHITE);
        sub.addView(miniPill(ov.fps + " fps", 1.05f, COL_TILE, fpsColor, () -> host.cycleFps(ov.id)));
        box.addView(sub, slp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 6);
        list.addView(box, lp);
    }

    private void addPickerItem(int id, String primary, String secondary, int w, int h) {
        boolean open = host.isWindowOpen(id);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9));
        row.setBackground(Ui.hoverable(ctx, open ? COL_CYAN_BG : COL_SUBCARD, 10, false));
        row.setClickable(true);
        row.setOnClickListener(v -> {
            host.toggleGameWindow(id, primary, secondary, w, h);
            render(true);
        });

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = Ui.label(ctx, primary, 14, open ? COL_CYAN : Color.WHITE, true);
        t1.setSingleLine(true);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t1);
        if (secondary != null && !secondary.isEmpty()) {
            TextView t2 = Ui.label(ctx, secondary, 11, COL_MUTED, false);
            t2.setSingleLine(true);
            t2.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(t2);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = Ui.label(ctx, open ? ("✓ " + I18n.t("Activa")) : ("+ " + I18n.t("Agregar")), 12, open ? COL_CYAN : Color.WHITE, true);
        badge.setPadding(dp(ctx, 8), 0, 0, 0);
        row.addView(badge);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 5);
        list.addView(row, lp);
    }

    void render(boolean force) {
        boolean layoutOn = host.isEditMode();
        int curSet = host.activeSet();
        if (curSet != confirmClearSet) confirmClearSet = -1;
        boolean deskOn = host.isDesktopOpen();
        boolean kbOn = host.isKeyboardOpen();
        List<OpenOverlay> openList = host.openOverlays();
        JSONObject st = Link.I.state();
        StringBuilder sig = new StringBuilder();
        sig.append(I18n.lang()).append("|").append(host.shortcut()).append(kbOn).append(deskOn);
        sig.append(layoutOn).append("|").append(curSet).append("|");
        for (OpenOverlay ov : openList) {
            sig.append(ov.name).append(":").append(ov.id).append(":").append(ov.pinned).append(":").append(ov.locked)
               .append(":").append(ov.opacityPct).append(":").append(ov.fps).append(":").append(ov.anchorMode).append(";");
        }
        if (st != null) {
            JSONObject md = st.optJSONObject("mainDisplay");
            if (md != null) sig.append(md.optInt("id")).append(":").append(host.isWindowOpen(md.optInt("id"))).append("|");
            sig.append("vm:").append(host.isWindowOpen(WindowUi.MONITOR_ID)).append("|");
            JSONArray ds = st.optJSONArray("displays");
            if (ds != null) for (int i = 0; i < ds.length(); i++) {
                JSONObject d = ds.optJSONObject(i);
                if (d != null) sig.append(d.optInt("id")).append(":").append(host.isWindowOpen(d.optInt("id"))).append(",");
            }
            JSONArray ws = st.optJSONArray("windows");
            if (ws != null) for (int i = 0; i < ws.length(); i++) {
                JSONObject w = ws.optJSONObject(i);
                if (w != null) sig.append(w.optInt("id")).append(":").append(w.optString("title")).append(":").append(host.isWindowOpen(w.optInt("id"))).append(",");
            }
        }
        String s = sig.toString();
        if (!force && s.equals(lastSig)) return;
        lastSig = s;

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COL_BG);
        bg.setCornerRadius(dp(ctx, 14));
        bg.setStroke(dp(ctx, layoutOn ? 2 : 1), layoutOn ? COL_BORDER_LM : COL_BORDER);
        card.setBackground(bg);

        titleTv.setText(layoutOn ? ("watchOnly".equals(host.shortcut()) ? I18n.t("Modo de diseño")
                : I18n.t("Diseño") + " · " + OverlayControls.shortcutHint(host.shortcut())) : I18n.t("Superposiciones y ventanas"));
        titleTv.setTextColor(layoutOn ? COL_AMBER : Color.WHITE);
        doneBtn.setText(layoutOn ? I18n.t("Listo") : "✕");
        doneBtn.setBackground(Ui.hoverable(ctx, layoutOn ? COL_AMBER : COL_TILE, 8, false));
        doneBtn.setTextColor(layoutOn ? COL_DARK : Color.WHITE);

        // Quick Actions Row
        actionsRow.removeAllViews();
        actionsRow.addView(actionChip((deskOn ? "✓ " : "+ ") + I18n.t("Pantalla"), 1.25f, deskOn ? COL_CYAN : COL_TILE, deskOn ? COL_DARK : Color.WHITE, host::toggleDesktop));
        actionsRow.addView(actionChip("◎ " + I18n.t("Centrar"), 1.1f, COL_TILE, Color.WHITE, host::recenterWorkspace));
        actionsRow.addView(actionChip("⌨ " + I18n.t("Teclado"), 1.0f, kbOn ? COL_CYAN : COL_TILE, kbOn ? COL_DARK : Color.WHITE, host::toggleKeyboard));
        actionsRow.addView(actionChip(confirmClearSet == curSet ? I18n.t("¿Borrar todo?") : I18n.t("Borrar"), 0.9f, Color.argb(46, 239, 68, 68), COL_RED, this::confirmClear));

        // Layout Presets Row
        layoutsRow.removeAllViews();
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            boolean active = (curSet == i);
            layoutsRow.addView(actionChip(I18n.f("Diseño %d", i + 1), 1f, active ? COL_CYAN : Color.TRANSPARENT, active ? COL_DARK : COL_MUTED, () -> host.selectSet(idx)));
        }

        list.removeAllViews();
        list.addView(Ui.label(ctx, I18n.t("Fijá una ventana para que siga visible al salir."), 13, COL_MUTED, false));

        if (!openList.isEmpty()) {
            addHeader(I18n.t("SUPERPOSICIONES ACTIVAS  (FIJAR · BLOQUEAR · ANCLA · OPACIDAD · FPS)"));
            for (OpenOverlay ov : openList) addActiveOverlayRow(ov);
        }

        addHeader(I18n.t("PANTALLAS DE LA MAC"));
        if (st != null) {
            JSONObject md = st.optJSONObject("mainDisplay");
            if (md != null) {
                int id = md.optInt("id", 0);
                if (id != 0) addPickerItem(id, md.optString("name", I18n.t("Pantalla Mac")), I18n.t("Pantalla principal"), md.optInt("w", 1920), md.optInt("h", 1080));
            }
            JSONArray ds = st.optJSONArray("displays");
            if (ds != null) {
                for (int i = 0; i < ds.length(); i++) {
                    JSONObject d = ds.optJSONObject(i);
                    if (d == null) continue;
                    int id = d.optInt("id", 0);
                    if (id != 0) addPickerItem(id, d.optString("name", I18n.f("Pantalla %d", i + 2)), I18n.t("Pantalla secundaria"), d.optInt("w", 1920), d.optInt("h", 1080));
                }
            }
        }
        addPickerItem(WindowUi.MONITOR_ID, I18n.t("Pantalla virtual"), I18n.t("Monitor retina extra en la Mac"), 1920, 1200);

        addHeader(I18n.t("VENTANAS DE LA MAC"));
        JSONArray ws = st != null ? st.optJSONArray("windows") : null;
        if (ws == null || ws.length() == 0) {
            TextView empty = Ui.label(ctx, I18n.t("No se detectaron ventanas de la Mac — tocá ↻ para actualizar."), 12, COL_MUTED, false);
            empty.setPadding(dp(ctx, 6), dp(ctx, 6), dp(ctx, 6), dp(ctx, 6));
            list.addView(empty);
        } else {
            for (int i = 0; i < ws.length(); i++) {
                JSONObject w = ws.optJSONObject(i);
                if (w == null) continue;
                int id = w.optInt("id", 0);
                if (id == 0) continue;
                addPickerItem(id, w.optString("app", "App"), w.optString("title", ""), w.optInt("w", 1280), w.optInt("h", 800));
            }
        }
    }
}
