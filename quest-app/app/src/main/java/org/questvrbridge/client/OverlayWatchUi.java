package org.questvrbridge.client;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import static org.questvrbridge.client.Ui.dp;

/**
 * XSOverlay-inspired wristwatch attached to the user's inner wrist in VR games.
 * Features a matte obsidian dark card with XSOverlay Cyan & Amber accents, live clock/date,
 * VR session timer, Quest & Mac battery telemetry, VR FPS/latency, a built-in Mac Media & Volume
 * player bar, and a master action dock led by Layout Mode.
 */
final class OverlayWatchUi implements Link.Listener {
    interface Host {
        boolean isEditMode();
        void toggleEditMode();
        String shortcut();
        boolean hidden();
        boolean hasPinnedWindow();
        void toggleVisibility();
        boolean isPickerOpen();
        void togglePicker();
        boolean isKeyboardOpen();
        void toggleKeyboard();
        void toggleRecord();
        void toggleMic();
        void toggleGameMenu();
        long sessionStartMs();
    }

    // XSOverlay matte obsidian + signature cyan / amber palette
    private static final int COL_BG        = Color.argb(238, 17, 19, 25);   // #EE111319
    private static final int COL_BG_LAYOUT = Color.argb(242, 22, 20, 26);
    private static final int COL_SUBCARD   = Color.argb(255, 27, 30, 40);   // #1B1E28
    private static final int COL_TILE      = Color.argb(255, 34, 38, 50);   // #222632
    private static final int COL_BORDER    = Color.argb(52, 255, 255, 255); // hairline
    private static final int COL_BORDER_LM = Color.argb(230, 255, 184, 41); // #E6FFB829
    private static final int COL_CYAN      = Color.rgb(0, 209, 255);        // #00D1FF
    private static final int COL_CYAN_DIM  = Color.argb(46, 0, 209, 255);
    private static final int COL_AMBER     = Color.rgb(255, 184, 41);       // #FFB829
    private static final int COL_DARK_TXT  = Color.rgb(10, 14, 20);
    private static final int COL_MUTED     = Color.argb(180, 188, 198, 214);
    private static final int COL_GREEN     = Color.rgb(34, 197, 94);        // #22C55E
    private static final int COL_RED       = Color.rgb(239, 68, 68);        // #EF4444

    private final Context ctx;
    private final Host host;
    private final FrameLayout root;
    private final LinearLayout card;
    private final TextView clockTv, dateSessTv, batTv, perfTv;
    private final TextView muteBtn, volTv;
    private final LinearLayout dockRow;
    private String fmtLang = "";
    private SimpleDateFormat fmtTime24, fmtTime12, fmtDate;

    private void ensureDateFormats() {
        String cur = I18n.lang();
        if (!cur.equals(fmtLang) || fmtDate == null) {
            fmtLang = cur;
            Locale loc = I18n.locale();
            fmtTime24 = new SimpleDateFormat("HH:mm", loc);
            fmtTime12 = new SimpleDateFormat("h:mm a", loc);
            fmtDate = new SimpleDateFormat("EEE, MMM d", loc);
        }
    }
    private boolean running = false;
    private String lastDock = "";
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!running) return;
            updateTelemetry();
            root.postDelayed(this, 1000);
        }
    };

    OverlayWatchUi(Context c, Host h) {
        ctx = c;
        host = h;
        root = new FrameLayout(c);
        root.setBackgroundColor(Color.TRANSPARENT);

        card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        root.addView(card, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Row 1: Clock + Date/Session Timer | HMD & Mac Battery + Live VR Perf
        LinearLayout top = new LinearLayout(c);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout clockCol = new LinearLayout(c);
        clockCol.setOrientation(LinearLayout.VERTICAL);
        clockTv = Ui.label(c, "12:00", 28, Color.WHITE, true);
        clockTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        dateSessTv = Ui.label(c, "Mon, Jan 1 · 00:00:00", 12, COL_CYAN, true);
        dateSessTv.setSingleLine(true);
        clockCol.addView(clockTv);
        clockCol.addView(dateSessTv);
        top.addView(clockCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout statCol = new LinearLayout(c);
        statCol.setOrientation(LinearLayout.VERTICAL);
        statCol.setGravity(Gravity.END);
        batTv = statusBadge(c, "HMD --%");
        perfTv = statusBadge(c, "-- fps");
        LinearLayout.LayoutParams plp = (LinearLayout.LayoutParams) perfTv.getLayoutParams();
        plp.topMargin = dp(c, 5);
        statCol.addView(batTv);
        statCol.addView(perfTv);
        top.addView(statCol, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Row 2: XSOverlay Wrist Media Player & Mac Volume Strip
        LinearLayout mediaBar = new LinearLayout(c);
        mediaBar.setOrientation(LinearLayout.HORIZONTAL);
        mediaBar.setGravity(Gravity.CENTER_VERTICAL);
        mediaBar.setPadding(dp(c, 8), dp(c, 6), dp(c, 8), dp(c, 6));
        GradientDrawable mbg = new GradientDrawable();
        mbg.setColor(COL_SUBCARD);
        mbg.setCornerRadius(dp(c, 10));
        mbg.setStroke(dp(c, 1), Color.argb(26, 255, 255, 255));
        mediaBar.setBackground(mbg);

        mediaBar.addView(mediaBtn("⏮", 0.9f, () -> sendMediaKey("prev")));
        mediaBar.addView(mediaBtn("⏯", 1.0f, () -> sendMediaKey("playpause")));
        mediaBar.addView(mediaBtn("⏭", 0.9f, () -> sendMediaKey("next")));

        View div = new View(c);
        div.setBackgroundColor(Color.argb(38, 255, 255, 255));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(c, 1), dp(c, 26));
        dlp.setMargins(dp(c, 6), 0, dp(c, 6), 0);
        mediaBar.addView(div, dlp);

        muteBtn = mediaBtn("🔊", 0.85f, this::toggleMute);
        mediaBar.addView(muteBtn);
        mediaBar.addView(mediaBtn("−", 0.78f, () -> nudgeVol(-0.08f)));
        volTv = Ui.label(c, "50%", 13, Color.WHITE, true);
        volTv.setGravity(Gravity.CENTER);
        volTv.setMaxLines(1);
        mediaBar.addView(volTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.05f));
        mediaBar.addView(mediaBtn("+", 0.78f, () -> nudgeVol(0.08f)));

        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f);
        mlp.topMargin = dp(c, 10);
        card.addView(mediaBar, mlp);

        // Row 3: XSOverlay Master Action Dock (Layout Mode hero button + Keyboard + Windows + Rec + Mic + Menu)
        dockRow = new LinearLayout(c);
        dockRow.setOrientation(LinearLayout.HORIZONTAL);
        dockRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.08f);
        blp.topMargin = dp(c, 9);
        card.addView(dockRow, blp);

        render();
    }

    View view() { return root; }

    void start() {
        running = true;
        Link.I.addListener(this);
        updateTelemetry();
        render();
        root.removeCallbacks(ticker);
        root.postDelayed(ticker, 1000);
    }

    void stop() {
        running = false;
        root.removeCallbacks(ticker);
        Link.I.removeListener(this);
    }

    @Override public void onState(JSONObject o) { root.post(() -> { updateTelemetry(); render(); }); }
    @Override public void onConnection(boolean connected, String name) { root.post(() -> { updateTelemetry(); render(); }); }

    private void sendMediaKey(String keyName) {
        try {
            Link.I.send(new JSONObject().put("type", "kb").put("k", keyName).toString());
        } catch (Exception ignored) { }
    }

    private void toggleMute() {
        JSONObject st = Link.I.state();
        boolean muted = st != null && st.optBoolean("macMuted", false);
        Link.I.send("{\"type\":\"macvol\",\"macMuted\":" + (!muted) + "}");
    }

    private void nudgeVol(float delta) {
        JSONObject st = Link.I.state();
        int cur = st != null ? st.optInt("macVol", 50) : 50;
        float nv = Math.max(0f, Math.min(1f, cur / 100f + delta));
        Link.I.send(String.format(Locale.US, "{\"type\":\"macvol\",\"macVol\":%.2f,\"macMuted\":false}", nv));
    }

    private TextView statusBadge(Context c, String txt) {
        TextView tv = Ui.label(c, txt, 12, Color.argb(235, 236, 242, 250), true);
        tv.setSingleLine(true);
        tv.setPadding(dp(c, 9), dp(c, 3), dp(c, 9), dp(c, 3));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COL_SUBCARD);
        bg.setCornerRadius(dp(c, 8));
        bg.setStroke(dp(c, 1), Color.argb(28, 255, 255, 255));
        tv.setBackground(bg);
        tv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return tv;
    }

    private TextView mediaBtn(String label, float weight, Runnable act) {
        TextView b = Ui.label(ctx, label, 15, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setMaxLines(1);
        b.setBackground(Ui.hoverable(ctx, COL_TILE, 8, false));
        b.setClickable(true);
        b.setOnClickListener(v -> act.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins(dp(ctx, 2), 0, dp(ctx, 2), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView dockTile(String label, float weight, int bgCol, int textCol, Runnable onClick) {
        TextView b = Ui.label(ctx, label, label.length() > 7 ? 12 : 14, textCol, true);
        b.setGravity(Gravity.CENTER);
        b.setMaxLines(1);
        b.setBackground(Ui.hoverable(ctx, bgCol, 10, false));
        b.setClickable(true);
        b.setOnClickListener(v -> { onClick.run(); render(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins(dp(ctx, 3), 0, dp(ctx, 3), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void updateTelemetry() {
        ensureDateFormats();
        Date now = new Date();
        boolean is24 = DateFormat.is24HourFormat(ctx);
        clockTv.setText((is24 ? fmtTime24 : fmtTime12).format(now));

        long startMs = host.sessionStartMs();
        String sessStr = "00:00:00";
        if (startMs > 0) {
            long sec = Math.max(0, (System.currentTimeMillis() - startMs) / 1000L);
            long hh = sec / 3600L;
            long mm = (sec % 3600L) / 60L;
            long ss = sec % 60L;
            sessStr = String.format(Locale.US, "%02d:%02d:%02d", hh, mm, ss);
        }
        dateSessTv.setText(fmtDate.format(now) + "  ·  " + sessStr);

        // Quest + Mac Battery combined compact readout
        String qStr = "Q --%";
        int batColor = Color.WHITE;
        try {
            Intent bat = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bat != null) {
                int lv = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int sc = bat.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int st = bat.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                boolean chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
                int pct = sc > 0 ? Math.max(0, Math.min(100, (lv * 100) / sc)) : -1;
                if (pct >= 0) {
                    qStr = (chg ? "⚡" : "Q ") + pct + "%";
                    if (pct <= 15 && !chg) batColor = COL_RED;
                    else if (chg) batColor = COL_GREEN;
                }
            }
        } catch (Throwable ignored) { }

        JSONObject st = Link.I.state();
        if (st != null) {
            int mb = st.optInt("macBat", -1);
            boolean mc = st.optBoolean("macChg", false);
            if (mb >= 0) {
                qStr += " · " + (mc ? "⚡M " : "M ") + mb + "%";
                if (mb <= 15 && !mc) batColor = COL_RED;
            }
            int vol = st.optInt("macVol", 50);
            boolean muted = st.optBoolean("macMuted", false);
            muteBtn.setText(muted ? "🔇" : "🔊");
            volTv.setText(muted ? I18n.t("Silencio") : (vol + "%"));
            volTv.setTextColor(muted ? COL_RED : Color.WHITE);
        }
        batTv.setText(qStr);
        batTv.setTextColor(batColor);

        try {
            JSONObject ns = new JSONObject(VrActivity.nativeStats());
            int fps = ns.optInt("juego", 0);
            int lat = ns.optInt("lat", 0);
            if (fps > 0) {
                perfTv.setText(lat > 0 ? (fps + " fps · " + lat + "ms") : (fps + " fps"));
                perfTv.setTextColor(fps < 36 ? COL_AMBER : COL_GREEN);
            } else {
                perfTv.setText(I18n.t("VR activo"));
                perfTv.setTextColor(COL_MUTED);
            }
        } catch (Throwable ignored) { }
    }

    void render() {
        boolean layoutOn = host.isEditMode();
        JSONObject st = Link.I.state();
        JSONObject rec = st != null ? st.optJSONObject("rec") : null;
        boolean recOn = rec != null && rec.optBoolean("active", false);
        int elapsed = rec != null ? rec.optInt("elapsed", 0) : 0;
        String recLbl = recOn ? String.format(Locale.US, "■ %d:%02d", elapsed / 60, elapsed % 60) : ("● " + I18n.t("Grabar"));
        boolean micOn = st != null && st.optBoolean("remoteMic", false);
        boolean kbOn = host.isKeyboardOpen();
        boolean pickOn = host.isPickerOpen();
        String shortcut = host.shortcut();
        boolean hidden = host.hidden();
        boolean pinned = host.hasPinnedWindow();
        String dock = I18n.lang() + "|" + shortcut + layoutOn + hidden + pinned + kbOn + pickOn + micOn + recLbl;
        if (dock.equals(lastDock)) return;
        lastDock = dock;

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(layoutOn ? COL_BG_LAYOUT : COL_BG);
        bg.setCornerRadius(dp(ctx, 14));
        bg.setStroke(dp(ctx, layoutOn ? 2 : 1), layoutOn ? COL_BORDER_LM : COL_BORDER);
        card.setBackground(bg);

        dockRow.removeAllViews();

        // Hero XSOverlay button: Layout Mode
        int lmBg = layoutOn ? COL_AMBER : COL_CYAN_DIM;
        int lmTc = layoutOn ? COL_DARK_TXT : COL_CYAN;
        TextView layout = dockTile(I18n.t(layoutOn ? "Listo" : "Modo de diseño") + "\n" +
                OverlayControls.shortcutHint(shortcut), 1.95f, lmBg, lmTc, host::toggleEditMode);
        layout.setMaxLines(3);
        dockRow.addView(layout);
        if (hidden || pinned) {
            dockRow.addView(dockTile(I18n.t(hidden ? "Restaurar" : "Ocultar todo"), 1.17f,
                    hidden ? COL_CYAN : COL_TILE, hidden ? COL_DARK_TXT : Color.WHITE, host::toggleVisibility));
        }

        dockRow.addView(dockTile("⌨", 0.85f, kbOn ? COL_CYAN : COL_TILE, kbOn ? COL_DARK_TXT : Color.WHITE, host::toggleKeyboard));

        dockRow.addView(dockTile("+ " + I18n.t("Vent."), 1.05f, pickOn ? COL_CYAN : COL_TILE, pickOn ? COL_DARK_TXT : Color.WHITE, host::togglePicker));

        dockRow.addView(dockTile(recLbl, 1.15f, recOn ? COL_RED : COL_TILE, Color.WHITE, host::toggleRecord));

        dockRow.addView(dockTile("🎙", 0.80f, micOn ? COL_GREEN : COL_TILE, micOn ? COL_DARK_TXT : COL_MUTED, host::toggleMic));

        dockRow.addView(dockTile("⚙", 0.80f, COL_TILE, Color.WHITE, host::toggleGameMenu));
    }
}
