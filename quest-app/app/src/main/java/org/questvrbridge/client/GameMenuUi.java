package org.questvrbridge.client;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import static org.questvrbridge.client.Ui.dp;

/**
 * Menú del juego VR (mantener el botón de menú del control izquierdo): seguir jugando, cerrar el juego,
 * abrir ventanas y monitores de la Mac que flotan durante el juego, y algunos ajustes. No es el menú de la sala.
 */
final class GameMenuUi implements Link.Listener {
    interface Host {
        void closeGameMenu();
        void openGameWindow(int id, String app, String title, int w, int h);
        boolean isWindowOpen(int id);
        void setHud(boolean on);
        default void setFrameGen(int mode) { }
        void setGameHands(boolean on);
        void setHandGestures(boolean on);
        default void setHandAngles(float pitch, float roll) { }
        default void setVigia(boolean on) { }
        default boolean vigia() { return false; }
        default void vigiaCalibrate() { }
        default void applyHeight() { }
        default void setSpaceDrag(int mode) { }
        default void resetSpaceDrag() { }
        default void setDeskSharpen(boolean on) { }
        default void setOverlayDeskAudio(int mode) { }
        default void setOverlayWatchEnabled(boolean on) { }
        boolean layoutActive();
        int openWindowCount();
        boolean hasPinnedWindow();
        boolean windowsHidden();
        void toggleVisibility();
        void toggleLayout();
        void setOverlayEnabled(boolean on);
        void setOverlayShortcut(String value);
        default void applyGestures() { }
        /** «Menú principal»: el juego sigue abierto y se ve la sala (se vuelve desde Juegos). */
        default void toMainMenu() { }
        /** Mostrar u ocultar el escritorio de la Mac flotando dentro de VR (mantiene VR y seguimiento facial activos). */
        default void toggleDesktop() { }
        default boolean isDesktopOpen() { return false; }
        /** Calibrar las manos (con los controles agarrados): avisa qué manos quedaron (bit 0 izquierda, bit 1 derecha; 8 = no se pudo). */
        default void handCalibrate(java.util.function.IntConsumer done) { }
        default void resetHandCal() { }
    }

    private final Context ctx;
    private final Host host;
    private LinearLayout list;
    private final FrameLayout root;
    private boolean confirmQuit = false;
    private String drawnKey = "";

    private final LinearLayout left, right, head;
    private boolean showGestures = false;
    // Imagen del juego (se guarda en la Mac): sincronizada 1:1 con MenuUi y Obelisk FX
    private static final int[] EYES = MenuUi.EYES, EYE_HS = MenuUi.EYE_HS, FPSS = MenuUi.FPSS, MBPSS = MenuUi.MBPSS;
    private int selEye = -1, selFps = -1, selMbps = -1, selFov = 0, selFovC = 1, selCodec = 0, selAudio = 0;
    private String lastCfgSig = "";
    private boolean showDetail = false, applied = false;
    private int custEye = -1, custFps = -1, custMbps = -1;   // lo último personalizado
    private int qAll = -1;                 // la imagen se cambia para: 1 = todos los juegos · 0 = este juego (-1 = según tenga la suya)
    private boolean screensPage = false;   // página «Ventanas y pantallas»
    private boolean recPage = false;       // página «Grabación» (directo en la Mac, sincronizado con Obelisk)
    private boolean advPage = false;       // página «Avanzado» (de este juego)
    private boolean advAll = false;        // en «Avanzado»: configurando todos los juegos en vez de este
    private boolean handsPage = false;     // página «Manos y láser»
    private boolean gesturesPage = false;  // página «Gestos de las manos»
    private int gestureProfile = 1;        // (en el menú del juego empieza en «Juegos»)
    private boolean showVigia = false;     // instrucciones del Modo Centinela desplegadas
    private String calMsg = null;          // calibración de las manos: lo que se muestra mientras dura

    GameMenuUi(Context c, Host h) {
        ctx = c; host = h;
        root = new FrameLayout(c);
        root.setBackgroundColor(Color.TRANSPARENT);
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.glass(c, 28, 238));
        card.setPadding(dp(c, 30), dp(c, 24), dp(c, 30), dp(c, 20));
        // Arriba: título y las dos acciones principales
        head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // Debajo: dos columnas (pantallas de la Mac · ajustes), cada una con su desplazamiento
        LinearLayout cols = new LinearLayout(c);
        cols.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        clp.topMargin = dp(c, 18);
        card.addView(cols, clp);
        left = new LinearLayout(c); left.setOrientation(LinearLayout.VERTICAL);
        right = new LinearLayout(c); right.setOrientation(LinearLayout.VERTICAL);
        ScrollView ls = new ScrollView(c); ls.addView(left);
        ScrollView rs = new ScrollView(c); rs.addView(right);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lp2.leftMargin = dp(c, 26);
        cols.addView(ls, lp1);
        cols.addView(rs, lp2);
        TextView foot = Ui.label(c, I18n.t("Mantené el botón de menú del control izquierdo para abrir o cerrar este menú."), 13, Ui.TEXT3, false);
        foot.setPadding(dp(c, 4), dp(c, 12), 0, 0);
        card.addView(foot);
        list = left;   // (compatibilidad con el resto de la clase)
        root.addView(card, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        render();
    }

    View view() { return root; }
    void start() { Link.I.addListener(this); }
    void stop() { Link.I.removeListener(this); }

    private SharedPreferences prefs() { return ctx.getSharedPreferences("qvb", Context.MODE_PRIVATE); }

    @Override public void onState(JSONObject o) { render(); }
    @Override public void onConnection(boolean connected, String name) { render(); }

    /// Fila de una pantalla: ícono, nombre, y a la derecha «Abrir» o «Abierta»
    private void screenRow(String icon, String title, String sub, boolean open, Runnable act) { screenRow(left, icon, title, sub, open, act); }
    private void screenRow(LinearLayout into, String icon, String title, String sub, boolean open, Runnable act) {
        LinearLayout r = Ui.row(ctx, icon, title, sub);
        TextView chip = open ? Ui.pill(ctx, I18n.t("Abierta")) : Ui.primary(ctx, I18n.t("Abrir"));
        chip.setTextSize(14);
        chip.setPadding(dp(ctx, 16), dp(ctx, 6), dp(ctx, 16), dp(ctx, 6));
        if (open) chip.setAlpha(0.6f);
        r.addView(chip);
        r.setOnClickListener(v -> { act.run(); drawnKey = ""; r.postDelayed(this::render, 200); });
        chip.setOnClickListener(v -> r.performClick());
        into.addView(r);
    }

    void render() {
        JSONObject st = Link.I.state();
        boolean overlays = prefs().getBoolean("overlayEnabled", true);
        String shortcut = prefs().getString("overlayShortcut", OverlayControls.DEFAULT);
        int drag = OverlayControls.dragMode(prefs().getInt("spaceDrag", 0));
        int open = host.openWindowCount();
        String key = shortcut + overlays + host.layoutActive() + host.hasPinnedWindow() + host.windowsHidden() + drag + "|" + open + "|"
                + (st == null ? "" : String.valueOf(st.optJSONArray("windows")) + st.optJSONArray("displays") + st.optJSONObject("mainDisplay") + st.optBoolean("remoteMic", true) + st.optBoolean("micDriver", false) + st.optJSONObject("rec")) + confirmQuit + showGestures + screensPage + recPage + advPage + (st == null ? "" : String.valueOf(st.optJSONObject("adv"))) + handsPage + advAll + gesturesPage + gestureProfile + showVigia + host.vigia()
                + prefs().getBoolean("gameHands", false) + prefs().getBoolean("handGestures", false) + prefs().getBoolean("hud", false) + prefs().getInt("frameGen", 0)
                + prefs().getInt("overlayDeskAudio", 0) + prefs().getBoolean("overlayWatchEnabled", true) + prefs().getString("transport", "auto") + prefs().getBoolean("abr", true) + prefs().getBoolean("displayLock", true) + prefs().getBoolean("deskSharpen", true)
                + prefs().getInt(handKey("handPitchOffL"), 0) + prefs().getInt(handKey("handRollOffL"), 0) + prefs().getInt(handKey("handPitchOffR"), 0) + prefs().getInt(handKey("handRollOffR"), 0) + handKey("")
                + selEye + selFps + selMbps + selFov + selFovC + selCodec + selAudio + showDetail + applied + qAll + (st == null ? "" : String.valueOf(st.optJSONObject("cfg")))
                + host.isWindowOpen(WindowUi.MONITOR_ID) + host.isDesktopOpen() + calMsg;
        if (key.equals(drawnKey)) return;
        drawnKey = key;
        head.removeAllViews(); left.removeAllViews(); right.removeAllViews();

        JSONObject rec = st == null ? null : st.optJSONObject("rec");
        boolean recActive = rec != null && rec.optBoolean("active", false);
        int recElapsed = rec == null ? 0 : rec.optInt("elapsed", 0);

        // Arriba
        if (screensPage || recPage || handsPage || gesturesPage || advPage) {
            TextView back = Ui.pill(ctx, I18n.t("‹ Volver"));
            back.setOnClickListener(v -> { if (gesturesPage) { gesturesPage = false; handsPage = true; } else { screensPage = false; recPage = false; handsPage = false; advPage = false; } drawnKey = ""; render(); slide(-1); });
            head.addView(back);
            TextView title = Ui.label(ctx, "  " + I18n.t(recPage ? "Grabación" : advPage ? "Avanzado" : gesturesPage ? "Gestos de las manos" : handsPage ? "Manos y láser" : "Ventanas y pantallas"), 28, Ui.TEXT, true);
            head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        } else {
            TextView title = Ui.label(ctx, I18n.t("Ajustes rápidos"), 28, Ui.TEXT, true);
            head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView recBtn = Ui.pill(ctx, recActive ? ("■ " + formatRecTime(recElapsed)) : I18n.t("● Grabar"));
            if (recActive) {
                recBtn.setBackground(Ui.hoverable(ctx, Color.argb(230, 215, 45, 55), 999, false));
                recBtn.setTextColor(Color.WHITE);
            }
            recBtn.setOnClickListener(v -> {
                Link.I.send("{\"type\":\"rec\",\"recAction\":\"" + (recActive ? "stop" : "start") + "\"}");
                drawnKey = "";
                recBtn.postDelayed(this::render, 250);
            });
            head.addView(recBtn);
            TextView quit = Ui.pill(ctx, confirmQuit ? I18n.t("Tocá de nuevo para cerrar") : I18n.t("Cerrar el juego"));
            if (confirmQuit) quit.setTextColor(Ui.ACCENT_TEXT);
            quit.setOnClickListener(v -> {
                if (!confirmQuit) { confirmQuit = true; render(); quit.postDelayed(() -> { confirmQuit = false; drawnKey = ""; render(); }, 4000); return; }
                confirmQuit = false;
                Link.I.send("{\"type\":\"quitgame\"}");
                host.closeGameMenu();
            });
            LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            qlp.leftMargin = dp(ctx, 12);
            head.addView(quit, qlp);
            TextView main = Ui.pill(ctx, I18n.t("Menú principal"));
            main.setOnClickListener(v -> host.toMainMenu());
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mlp.leftMargin = dp(ctx, 12);
            head.addView(main, mlp);
        }
        TextView help = Ui.circle(ctx, "");   // Ayuda: todos los tutoriales
        Icons.on(help, "help", 24);
        help.setOnClickListener(v -> Tutorials.showHelp(root));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(ctx, 46), dp(ctx, 46));
        hlp.leftMargin = dp(ctx, 12);
        head.addView(help, hlp);
        TextView resume = Ui.primary(ctx, I18n.t("Seguir jugando"));
        resume.setOnClickListener(v -> host.closeGameMenu());
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.leftMargin = dp(ctx, 12);
        head.addView(resume, rlp);

        if (screensPage) { renderScreens(st); return; }
        if (recPage) { renderRecording(st); return; }
        if (advPage) { renderAdvanced(st); return; }
        if (gesturesPage) { renderGestures(); return; }
        if (handsPage) { renderHands(); return; }

        // Izquierda: ventanas, atajos y movimiento
        list = left;
        left.addView(Ui.section(ctx, I18n.t("Ventanas en VR")));
        if (!overlays) {
            toggle(I18n.t("Activar ventanas en VR"), I18n.t("Mostrá el escritorio y el reloj durante el juego."),
                    false, host::setOverlayEnabled);
        } else {
            LinearLayout layout = Ui.row(ctx, "window", I18n.t("Modo de diseño"), OverlayControls.shortcutHint(shortcut));
            TextView action = Ui.primary(ctx, I18n.t(host.layoutActive() ? "Listo" : "Editar"));
            layout.setOnClickListener(v -> host.toggleLayout());
            action.setOnClickListener(v -> host.toggleLayout());
            if (host.hasPinnedWindow() || host.windowsHidden()) {
                TextView all = Ui.pill(ctx, I18n.t(host.windowsHidden() ? "Restaurar" : "Ocultar todo"));
                all.setOnClickListener(v -> host.toggleVisibility());
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.rightMargin = dp(ctx, 8);
                layout.addView(all, lp);
            }
            layout.addView(action);
            left.addView(layout);
            leftPills(I18n.t("Atajo del modo de diseño"), I18n.t("Tocá dos veces para mostrar u ocultar las ventanas sin fijar."),
                    OverlayControls.shortcutLabels(), OverlayControls.shortcutIndex(shortcut),
                    i -> host.setOverlayShortcut(OverlayControls.SHORTCUTS[i]));
            toggle(I18n.t("Reloj en la muñeca"), I18n.t("Mantené Menú para volver a los ajustes rápidos."),
                    prefs().getBoolean("overlayWatchEnabled", true), host::setOverlayWatchEnabled);
            if (st != null && st.optJSONObject("mainDisplay") != null) {
                LinearLayout desktop = Ui.row(ctx, "display", I18n.t("Escritorio Mac"), st.optJSONObject("mainDisplay").optString("name"));
                TextView deskBtn = Ui.pill(ctx, I18n.t(host.isDesktopOpen() ? "Cerrar" : "Abrir"));
                desktop.setOnClickListener(v -> host.toggleDesktop());
                deskBtn.setOnClickListener(v -> host.toggleDesktop());
                desktop.addView(deskBtn);
                left.addView(desktop, rowSpacing());
            }
            LinearLayout nav = Ui.row(ctx, "window", I18n.t("Ventanas y pantallas"),
                    st == null ? I18n.t("Sin conexión con la Mac") : open > 0 ? I18n.t("Abiertas: ") + open : I18n.t("Abrí tu pantalla o una ventana encima del juego"));
            nav.addView(Ui.label(ctx, "›", 26, Ui.TEXT2, false));
            nav.setOnClickListener(v -> { screensPage = true; drawnKey = ""; render(); slide(1); });
            left.addView(nav, rowSpacing());
        }

        left.addView(Ui.section(ctx, I18n.t("Movimiento y controles")));
        leftPills(I18n.t("Arrastre del espacio (Space Drag)"), OverlayControls.dragHint(drag),
                OverlayControls.dragLabels(), OverlayControls.dragIndex(drag), i -> host.setSpaceDrag(OverlayControls.DRAG_MODES[i]));
        if (drag != 0) {
            TextView rst = Ui.pill(ctx, I18n.t("Restablecer posición"));
            rst.setOnClickListener(v -> host.resetSpaceDrag());
            left.addView(rst, rowSpacing());
        }
        LinearLayout hn = Ui.row(ctx, "hand", I18n.t("Manos y láser"),
                prefs().getBoolean("handGestures", false) ? I18n.t("Jugar con las manos · ángulo de las manos del juego") : I18n.t("Jugar con las manos: apagado"));
        hn.addView(Ui.label(ctx, "›", 26, Ui.TEXT2, false));
        hn.setOnClickListener(v -> { handsPage = true; drawnKey = ""; render(); slide(1); });
        left.addView(hn, rowSpacing());
        // Piso y altura de juego (sincronizado con Obelisk FX): Real = piso del visor; metros = elevar sentado
        left.addView(Ui.section(ctx, I18n.t("Piso y altura de juego")));
        {
            android.content.SharedPreferences pr = prefs();
            float cur = MenuUi.effectiveHeight(pr);
            String[] names = new String[MenuUi.HEIGHTS.length + 1];
            names[0] = I18n.t("Real");
            int sel = 0;
            for (int i = 0; i < MenuUi.HEIGHTS.length; i++) {
                names[i + 1] = String.format(java.util.Locale.US, "%.2f", MenuUi.HEIGHTS[i]);
                if (cur > 0.5f && Math.abs(MenuUi.HEIGHTS[i] - cur) < 0.01f) sel = i + 1;
            }
            pills(names, sel, i -> {
                float hm = i == 0 ? 0f : MenuUi.HEIGHTS[i - 1];
                pr.edit().putFloat("playHeightM", hm).apply();
                host.applyHeight();
                MenuUi.sendHeightPref(hm);
            });
            TextView hh = Ui.label(ctx, I18n.t("Real usa el piso real del visor (recomendado para VRChat)."), 13, Ui.TEXT2, false);
            hh.setPadding(dp(ctx, 4), dp(ctx, 4), 0, 0);
            left.addView(hh);
        }

        right.addView(Ui.section(ctx, I18n.t("Grabación y audio")));
        {
            String rRes = rec == null ? "1080p" : rec.optString("res", "1080p");
            int rFps = rec == null ? 60 : rec.optInt("fps", 60);
            int rMbps = rec == null ? 25 : rec.optInt("mbps", 25);
            String fpsTxt = rFps == 0 ? I18n.t("Nativo") : (rFps + " fps");
            String recSub = st == null
                    ? I18n.t("Sin conexión con la Mac")
                    : recActive
                        ? (I18n.t("Grabando · ") + formatRecTime(recElapsed) + " · " + rRes + " " + fpsTxt)
                        : (rRes + " · " + fpsTxt + " · " + rMbps + " Mbps · " + I18n.t("Se guarda en la Mac"));
            LinearLayout recRow = Ui.row(ctx, "record", I18n.t("Ajustes de grabación"), recSub);
            if (recActive) {
                TextView badge = Ui.label(ctx, "● " + formatRecTime(recElapsed) + "  ", 15, Color.rgb(255, 95, 100), true);
                recRow.addView(badge);
            }
            recRow.addView(Ui.label(ctx, "›", 26, Ui.TEXT2, false));
            recRow.setOnClickListener(v -> { recPage = true; drawnKey = ""; render(); slide(1); });
            right.addView(recRow);
        }
        rightToggle(I18n.t("Indicador de rendimiento"), I18n.t("Cuadros por segundo, Mbps y demora"),
                prefs().getBoolean("hud", false), on -> {
                    prefs().edit().putBoolean("hud", on).apply();
                    host.setHud(on);
                    Link.I.send("{\"type\":\"pref\",\"hud\":" + on + "}");
                });
        if (st != null) {
            boolean micDriver = st.optBoolean("micDriver", false);
            boolean micOn = st.optBoolean("remoteMic", true);
            rightToggle(I18n.t("Micrófono del visor (Obelisk VR Mic)"),
                    micDriver ? I18n.t("Usa el micrófono del Quest en VR")
                              : I18n.t("Instalá Obelisk VR Mic en Obelisk FX › VR"),
                    micOn, on -> Link.I.send("{\"type\":\"pref\",\"mic\":" + on + "}"));
        }
        {
            int curDeskAudio = Math.max(0, Math.min(2, prefs().getInt("overlayDeskAudio", 0)));
            pills(I18n.t("Audio de escritorio Mac en VR"),
                    I18n.t("Mezcla apps de tu Mac (Discord, YouTube, Spotify) en el visor junto al juego"),
                    new String[]{I18n.t("Solo Mac"), I18n.t("Mezclar en Quest"), I18n.t("Quest y Mac")},
                    curDeskAudio,
                    i -> {
                        host.setOverlayDeskAudio(i);
                        drawnKey = "";
                        render();
                    });
        }

        // Derecha: imagen del juego
        gameQuality(st);
    }

    private static String formatRecTime(int sec) {
        int s = Math.max(0, sec);
        int h = s / 3600, m = (s % 3600) / 60, r = s % 60;
        return h > 0
                ? String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, r)
                : String.format(java.util.Locale.US, "%02d:%02d", m, r);
    }

    /// Página «Grabación»: graba directo a un MP4 en la Mac y sincroniza ajustes en vivo con Obelisk FX
    private void renderRecording(JSONObject st) {
        list = left;
        JSONObject rec = st == null ? null : st.optJSONObject("rec");
        if (st == null || rec == null) {
            left.addView(Ui.label(ctx, I18n.t("Sin conexión con la Mac"), 15, Ui.TEXT2, false));
            return;
        }
        boolean active = rec.optBoolean("active", false);
        int elapsed = rec.optInt("elapsed", 0);
        String res = rec.optString("res", "1080p");
        int fps = rec.optInt("fps", 60);
        int mbps = rec.optInt("mbps", 25);
        String view = rec.optString("view", "left");
        String codec = rec.optString("codec", "h264");
        boolean audio = rec.optBoolean("audio", true);
        boolean mic = rec.optBoolean("mic", false);
        boolean hud = rec.optBoolean("hud", false);
        String dir = rec.optString("dir", "");
        String lastName = rec.optString("lastName", "");
        String err = rec.optString("error", "");

        // Columna izquierda: control de grabación, carpeta destino y audio
        left.addView(Ui.section(ctx, I18n.t("Grabación en la Mac")));
        LinearLayout statusBox = new LinearLayout(ctx);
        statusBox.setOrientation(LinearLayout.VERTICAL);
        statusBox.setPadding(dp(ctx, 18), dp(ctx, 14), dp(ctx, 18), dp(ctx, 14));
        statusBox.setBackground(Ui.hoverable(ctx, Ui.FILL, 20, false));
        TextView stTitle = Ui.label(ctx,
                active ? (I18n.t("Grabando · ") + formatRecTime(elapsed)) : I18n.t("Listo para grabar"),
                18, active ? Color.rgb(255, 95, 100) : Ui.TEXT, true);
        statusBox.addView(stTitle);
        String subLine;
        if (!err.isEmpty()) {
            subLine = err;
        } else if (!lastName.isEmpty() && !active) {
            subLine = I18n.t("Último archivo: ") + lastName;
        } else {
            subLine = I18n.t("Se guarda directo como MP4 en tu Mac sin sobrecargar el visor.");
        }
        TextView stSub = Ui.label(ctx, subLine, 13, !err.isEmpty() ? Color.rgb(255, 180, 70) : Ui.TEXT2, false);
        stSub.setPadding(0, dp(ctx, 4), 0, dp(ctx, 12));
        statusBox.addView(stSub);

        TextView actionBtn = active
                ? Ui.pill(ctx, I18n.t("Detener grabación"))
                : Ui.primary(ctx, I18n.t("Empezar a grabar"));
        if (active) {
            actionBtn.setBackground(Ui.hoverable(ctx, Color.argb(235, 215, 45, 55), 999, false));
            actionBtn.setTextColor(Color.WHITE);
        }
        actionBtn.setGravity(Gravity.CENTER);
        actionBtn.setOnClickListener(v -> {
            Link.I.send("{\"type\":\"rec\",\"recAction\":\"" + (active ? "stop" : "start") + "\"}");
            drawnKey = "";
            actionBtn.postDelayed(this::render, 250);
        });
        statusBox.addView(actionBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sblp.topMargin = dp(ctx, 8);
        left.addView(statusBox, sblp);

        if (!dir.isEmpty()) {
            TextView dirLbl = Ui.label(ctx, I18n.t("Carpeta en la Mac: ") + dir + "\n" + I18n.t("Podés cambiar la carpeta desde Obelisk FX › VR › Grabación."), 13, Ui.TEXT2, false);
            dirLbl.setPadding(dp(ctx, 4), dp(ctx, 8), 0, dp(ctx, 4));
            left.addView(dirLbl);
        }

        left.addView(Ui.section(ctx, I18n.t("Audio y superposición")));
        toggle(I18n.t("Audio del juego"), I18n.t("Graba el sonido estéreo del juego (AAC 192 kbps)"),
                audio, on -> Link.I.send("{\"type\":\"rec\",\"recAudio\":" + on + "}"));
        toggle(I18n.t("Micrófono del visor"), I18n.t("Mezcla el micrófono del Quest en la grabación"),
                mic, on -> Link.I.send("{\"type\":\"rec\",\"recMic\":" + on + "}"));
        toggle(I18n.t("Mostrar HUD de rendimiento"), I18n.t("Muestra FPS, latencia, Mbps y tiempos en el video (se puede cambiar en vivo)"),
                hud, on -> Link.I.send("{\"type\":\"rec\",\"recHud\":" + on + "}"));

        // Columna derecha: resolución, fps, bitrate, vista de cámara, códec (sincronizado con Obelisk FX)
        right.addView(Ui.section(ctx, I18n.t("Ajustes de video")));
        if (active) {
            TextView note = Ui.label(ctx, I18n.t("Los cambios de video aplican en la próxima grabación."), 13, Ui.ACCENT_TEXT, false);
            note.setPadding(dp(ctx, 4), 0, 0, dp(ctx, 4));
            right.addView(note);
        }

        final String[] resKeys = {"720p", "1080p", "1440p", "native"};
        final String[] resLabels = {"720p", "1080p", "1440p", I18n.t("Nativa")};
        int resIdx = 1;
        for (int i = 0; i < resKeys.length; i++) if (resKeys[i].equals(res)) resIdx = i;
        pills(I18n.t("Resolución"), I18n.t("Sincronizada en vivo con Obelisk FX"), resLabels, resIdx,
                i -> Link.I.send("{\"type\":\"rec\",\"recRes\":\"" + resKeys[i] + "\"}"));

        final int[] fpsVals = {30, 60, 0};
        final String[] fpsLabels = {"30 fps", "60 fps", I18n.t("Nativo")};
        int fpsIdx = 1;
        for (int i = 0; i < fpsVals.length; i++) if (fpsVals[i] == fps) fpsIdx = i;
        pills(I18n.t("Cuadros por segundo"), I18n.t("60 fps recomendado · Nativo graba cada cuadro del juego"), fpsLabels, fpsIdx,
                i -> Link.I.send("{\"type\":\"rec\",\"recFps\":" + fpsVals[i] + "}"));

        final int[] mbpsVals = {15, 25, 40, 60};
        final String[] mbpsLabels = {"15 Mbps", "25 Mbps", "40 Mbps", "60 Mbps"};
        int mbpsIdx = -1;
        for (int i = 0; i < mbpsVals.length; i++) if (mbpsVals[i] == mbps) mbpsIdx = i;
        pills(I18n.t("Bitrate"), I18n.t("Actual: ") + mbps + " Mbps · " + I18n.t("25 Mbps recomendado para 1080p60"), mbpsLabels, mbpsIdx,
                i -> Link.I.send("{\"type\":\"rec\",\"recMbps\":" + mbpsVals[i] + "}"));

        final String[] viewKeys = {"left", "right", "leftFull", "sbs"};
        final String[] viewLabels = {I18n.t("Izq 16:9"), I18n.t("Der 16:9"), I18n.t("Izq completo"), "3D SBS"};
        int viewIdx = 0;
        for (int i = 0; i < viewKeys.length; i++) if (viewKeys[i].equals(view)) viewIdx = i;
        pills(I18n.t("Vista de cámara"), I18n.t("16:9 recorta sin estirar · 3D SBS graba ambos ojos"), viewLabels, viewIdx,
                i -> Link.I.send("{\"type\":\"rec\",\"recView\":\"" + viewKeys[i] + "\"}"));

        final String[] codecKeys = {"h264", "hevc"};
        final String[] codecLabels = {"H.264", "HEVC"};
        int codecIdx = "hevc".equals(codec) ? 1 : 0;
        pills(I18n.t("Códec"), I18n.t("H.264 compatible con todo · HEVC archivos más livianos"), codecLabels, codecIdx,
                i -> Link.I.send("{\"type\":\"rec\",\"recCodec\":\"" + codecKeys[i] + "\"}"));
    }

    /// Página «Avanzado»: lo de este juego (se guarda en la Mac y se usa la próxima vez que lo abras)
    private void renderAdvanced(JSONObject st) {
        JSONObject a = st == null ? null : st.optJSONObject("adv");
        JSONObject g = a == null ? null : a.optJSONObject("game");
        list = left;
        if (g == null) { left.addView(Ui.label(ctx, I18n.t("Sin conexión con la Mac"), 15, Ui.TEXT2, false)); return; }
        // Para qué se configura: este juego (no se puede elegir otro desde acá) o todos los juegos
        JSONObject adv = st == null ? null : st.optJSONObject("adv");
        JSONObject all = adv == null ? null : adv.optJSONObject("all");
        final String scope = advAll ? "all" : "game";
        JSONObject v = advAll ? all : g;
        if (v == null) v = new JSONObject();
        left.addView(Ui.section(ctx, I18n.t("Configurando")));
        leftPills(I18n.t("Para qué juego son estos ajustes"), null,
                new String[]{g.optString("name"), I18n.t("Todos los juegos")}, advAll ? 1 : 0, i -> { advAll = i == 1; drawnKey = ""; render(); });
        TextView d = Ui.label(ctx, I18n.t("Si un juego tiene ajustes propios, siempre se usan esos. Si no, usa los de «Todos los juegos». Para que un juego vuelva a usar los generales, tocá «Usar los de todos los juegos»."), 13, Ui.TEXT2, false);
        d.setPadding(dp(ctx, 4), dp(ctx, 8), 0, dp(ctx, 6));
        left.addView(d);
        if (!advAll && g.optBoolean("own")) {
            TextView r = Ui.pill(ctx, I18n.t("Usar los de todos los juegos"));
            r.setOnClickListener(x -> Link.I.send("{\"type\":\"gamecfg\",\"scope\":\"game\",\"reset\":true}"));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(ctx, 6);
            left.addView(r, lp);
        }
        final String again = "\n" + I18n.t("Hay que volver a abrir el juego para que se aplique.");
        toggle(I18n.t("Escala automática"), I18n.t("Si el juego no llega a los cuadros por segundo, baja la escala; si sobra, la sube. Aprende de cada partida.") + again,
                v.optBoolean("auto"), on -> MenuUi.sendAdv(scope, "auto", String.valueOf(on)));
        // (con SteamVR real los controles los maneja SteamVR: sus perfiles, en su menú)
        if (g.optBoolean("steamvr")) {
            TextView sv = Ui.label(ctx, I18n.t("Con SteamVR real los controles los maneja SteamVR (sus perfiles de controles, en su menú)."), 13, Ui.TEXT2, false);
            sv.setPadding(dp(ctx, 4), dp(ctx, 8), 0, dp(ctx, 6));
            left.addView(sv);
        } else {
            toggle(I18n.t("Emular controles de Valve Index"), I18n.t("Para juegos que funcionan mejor con Index: los dedos se mueven según cómo tocás los botones") + again,
                    v.optBoolean("index"), on -> MenuUi.sendAdv(scope, "index", String.valueOf(on)));
            toggle(I18n.t("Emular controles de HTC Vive"), I18n.t("Para juegos hechos para los controles de Vive: el stick hace de trackpad (moverlo es deslizar el dedo, hundirlo es hacer clic)") + again,
                    v.optBoolean("vive"), on -> MenuUi.sendAdv(scope, "vive", String.valueOf(on)));
        }
        right.addView(Ui.section(ctx, I18n.t("Rendimiento")));
        int sc = (int) Math.round(v.optDouble("scale", 1) * 100), fk = (int) Math.round(v.optDouble("fovk", 1) * 100);
        String[] sn = new String[MenuUi.ADV_SCALES.length];
        int si = -1;
        for (int i = 0; i < sn.length; i++) { sn[i] = MenuUi.ADV_SCALES[i] + "%"; if (MenuUi.ADV_SCALES[i] == sc) si = i; }
        pills(I18n.t("Escala de render"), I18n.t("El juego dibuja menos píxeles y la Mac los agranda con MetalFX: más cuadros por segundo") + again,
                sn, si, i -> MenuUi.sendAdv(scope, "scale", String.valueOf(MenuUi.ADV_SCALES[i] / 100.0)));
        String[] fn = new String[MenuUi.ADV_FOVS.length];
        int fi = -1;
        for (int i = 0; i < fn.length; i++) { fn[i] = MenuUi.ADV_FOVS[i] + "%"; if (MenuUi.ADV_FOVS[i] == fk) fi = i; }
        pills(I18n.t("Campo de visión"), I18n.t("Las esquinas casi no se ven por las lentes: si el juego no las dibuja, rinde más") + again,
                fn, fi, i -> MenuUi.sendAdv(scope, "fovk", String.valueOf(MenuUi.ADV_FOVS[i] / 100.0)));

        // Generación de cuadros + Transporte y latencia (movidos acá desde los ajustes principales)
        pills(I18n.t("Generación de cuadros"), I18n.t("Suaviza el juego si baja de los Hz del visor"),
                new String[]{I18n.t("Apagado"), I18n.t("Automático"), "SpaceWarp"},
                Math.max(0, Math.min(2, prefs().getInt("frameGen", 0))),
                i -> {
                    prefs().edit().putInt("frameGen", i).apply();
                    host.setFrameGen(i);
                    Link.I.send("{\"type\":\"pref\",\"frameGen\":" + i + "}");
                });

        right.addView(Ui.section(ctx, I18n.t("Transporte y latencia")));
        {
            android.content.SharedPreferences pr = prefs();
            String tr = pr.getString("transport", "auto");
            int trIdx = "tcp".equals(tr) ? 2 : "udp".equals(tr) ? 1 : 0;
            pills(I18n.t("Transporte de video"), I18n.t("UDP+FEC+LTR elimina cortes en Wi-Fi sin esperar retransmisiones TCP."),
                    new String[]{I18n.t("Automático\nUDP+FEC"), "UDP+FEC", "TCP"}, trIdx, i -> {
                        String tv = i == 2 ? "tcp" : i == 1 ? "udp" : "auto";
                        pr.edit().putString("transport", tv).apply();
                        Link.I.send("{\"type\":\"pref\",\"transport\":\"" + tv + "\"}");
                    });
            list = right;
            toggle(I18n.t("Tasa de bits adaptable (ABR)"),
                    I18n.t("Baja la tasa ante congestión Wi-Fi y vuelve a subir cuando la red se calma."),
                    pr.getBoolean("abr", true),
                    on -> {
                        pr.edit().putBoolean("abr", on).apply();
                        Link.I.send("{\"type\":\"pref\",\"abr\":" + on + "}");
                    });
            toggle(I18n.t("Sincronización de pantalla (Display Lock)"),
                    I18n.t("Alinea la codificación de la Mac con el refresco del visor para bajar latencia."),
                    pr.getBoolean("displayLock", true),
                    on -> {
                        pr.edit().putBoolean("displayLock", on).apply();
                        Link.I.send("{\"type\":\"pref\",\"displayLock\":" + on + "}");
                    });
            toggle(I18n.t("Nitidez de texto en escritorio"),
                    I18n.t("Aplica nitidez de compositor (Normal Sharpening) en paneles de escritorio y ventanas."),
                    pr.getBoolean("deskSharpen", true),
                    on -> {
                        pr.edit().putBoolean("deskSharpen", on).apply();
                        host.setDeskSharpen(on);
                        Link.I.send("{\"type\":\"pref\",\"deskSharpen\":" + on + "}");
                    });
            list = left;
        }
    }

    /// Página «Manos y láser»: a la izquierda jugar con las manos y sus gestos; a la derecha el ángulo de las manos del juego
    private void renderHands() {
        list = left;
        left.addView(Ui.section(ctx, I18n.t("Jugar con las manos")));
        toggle(I18n.t("Jugar con las manos (experimental)"), I18n.t("Sin controles, tus manos hacen de control con gestos. No se recomienda en juegos rápidos."),
                prefs().getBoolean("handGestures", false), on -> { prefs().edit().putBoolean("handGestures", on).apply(); host.setHandGestures(on); });
        LinearLayout gn = Ui.row(ctx, "hand", I18n.t("Gestos de las manos"), I18n.t("Joystick virtual, qué hace cada gesto y macros (con dibujos)"));
        gn.addView(Ui.label(ctx, "›", 26, Ui.TEXT2, false));
        gn.setOnClickListener(v -> { handsPage = false; gesturesPage = true; drawnKey = ""; render(); slide(1); });
        left.addView(gn);
        if (prefs().getBoolean("handGestures", false)) {
            LinearLayout cr = Ui.row(ctx, "hand", I18n.t("Calibrar las manos"), I18n.t("Con los controles en la mano: después, sin controles, el juego ve tus manos como si los tuvieras agarrados"));
            TextView go = Ui.primary(ctx, I18n.t("Calibrar"));
            go.setOnClickListener(v -> { if (calMsg == null) calibrate(5); });
            cr.addView(go);
            left.addView(cr);
            if (calMsg != null) {
                TextView m = Ui.label(ctx, calMsg, 16, Ui.ACCENT_TEXT, true);
                m.setPadding(dp(ctx, 8), dp(ctx, 10), dp(ctx, 8), dp(ctx, 4));
                left.addView(m);
            }
        }
        left.addView(Ui.section(ctx, I18n.t("Cámara")));
        toggle(I18n.t("Manos reales en el juego (experimental)"), I18n.t("Tus manos con la cámara del visor, encima del juego"),
                prefs().getBoolean("gameHands", false), on -> { prefs().edit().putBoolean("gameHands", on).apply(); host.setGameHands(on); });

        // Derecha: el ángulo de las manos (y del láser) del juego, que se nota al instante
        right.addView(Ui.section(ctx, I18n.t("Ángulo de las manos y el láser del juego")));
        TextView hint = Ui.label(ctx, I18n.t("Para cuando jugás con las manos: si la mano o el láser del juego no coinciden con tu mano, probá estas opciones mirando el juego. Se guardan para cada juego."), 13, Ui.TEXT2, false);
        hint.setPadding(dp(ctx, 4), 0, 0, dp(ctx, 4));
        right.addView(hint);
        for (String side : new String[]{"L", "R"}) {
            TextView hs = Ui.label(ctx, I18n.t(side.equals("L") ? "Mano izquierda" : "Mano derecha"), 15, Ui.ACCENT_TEXT, true);
            hs.setPadding(dp(ctx, 4), dp(ctx, 14), 0, 0);
            right.addView(hs);
            stepper(I18n.t("Inclinación"), I18n.t("Hacia abajo si apunta muy arriba; hacia arriba si apunta muy abajo"), handKey("handPitchOff" + side), 90,
                    I18n.t("abajo"), I18n.t("arriba"));
            stepper(I18n.t("Giro"), I18n.t("Si la palma del juego mira a otro lado que la tuya"), handKey("handRollOff" + side), 180,
                    I18n.t("izquierda"), I18n.t("derecha"));
        }
        TextView reset = Ui.pill(ctx, I18n.t("Volver a lo recomendado"));
        reset.setOnClickListener(v -> { prefs().edit().remove(handKey("handPitchOffL")).remove(handKey("handRollOffL")).remove(handKey("handPitchOffR")).remove(handKey("handRollOffR")).apply(); host.resetHandCal(); applyAngles(); drawnKey = ""; render(); });
        LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp2.topMargin = dp(ctx, 12);
        right.addView(reset, rlp2);
    }

    /// Página «Gestos de las manos»: arriba el perfil (sala VR o juegos); mano izquierda a la izquierda, derecha a la derecha
    private void renderGestures() {
        Runnable redraw = () -> { drawnKey = ""; render(); };
        GestureUi gu = new GestureUi(ctx, prefs(), host::applyGestures, redraw);
        gu.profilePicker(left, gestureProfile, i -> { gestureProfile = i; drawnKey = ""; render(); });
        GestureUi.note(ctx, left);
        gu.actions(left, gestureProfile, 0);
        gu.actions(right, gestureProfile, 1);
        gu.macrosSection(left, gestureProfile);   // (al final, después de los gestos)
    }

    /// Página «Ventanas y pantallas»: a la izquierda las pantallas, a la derecha las ventanas (agrupadas por app)
    private void renderScreens(JSONObject st) {
        if (st == null) { left.addView(Ui.label(ctx, I18n.t("Sin conexión con la Mac"), 15, Ui.TEXT2, false)); return; }
        left.addView(Ui.section(ctx, I18n.t("Pantallas")));
        JSONObject md = st.optJSONObject("mainDisplay");
        if (md != null) {
            final int id = md.optInt("id"), w = md.optInt("w"), h = md.optInt("h");
            final String name = I18n.t("Pantalla principal");
            screenRow(left, "display", name, md.optString("name") + " · " + w + "×" + h, host.isWindowOpen(id), () -> host.openGameWindow(id, name, "", w, h));
        }
        JSONArray ds = st.optJSONArray("displays");
        for (int i = 0; ds != null && i < ds.length(); i++) {
            JSONObject d = ds.optJSONObject(i);
            final int id = d.optInt("id"), w = d.optInt("w"), h = d.optInt("h");
            final String name = d.optString("name");
            screenRow(left, "display", name, I18n.t("Monitor · ") + w + "×" + h, host.isWindowOpen(id), () -> host.openGameWindow(id, name, "", w, h));
        }
        left.addView(Ui.section(ctx, I18n.t("Monitor virtual")));
        screenRow(left, "addDisplay", I18n.t("Monitor virtual"), I18n.t("Una pantalla más, solo en el Quest"), host.isWindowOpen(WindowUi.MONITOR_ID),
                () -> host.openGameWindow(WindowUi.MONITOR_ID, I18n.t("Monitor virtual"), "", 1600, 1000));

        right.addView(Ui.section(ctx, I18n.t("Ventanas")));
        JSONArray ws = st.optJSONArray("windows");
        if (ws == null || ws.length() == 0) {
            right.addView(Ui.label(ctx, I18n.t("No hay ventanas abiertas en la Mac."), 15, Ui.TEXT2, false));
            return;
        }
        // Agrupadas por app, en orden alfabético
        java.util.TreeMap<String, java.util.List<JSONObject>> byApp = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (int i = 0; i < ws.length(); i++) {
            JSONObject w = ws.optJSONObject(i);
            byApp.computeIfAbsent(w.optString("app"), k -> new java.util.ArrayList<>()).add(w);
        }
        for (java.util.Map.Entry<String, java.util.List<JSONObject>> e : byApp.entrySet()) {
            TextView appName = Ui.label(ctx, e.getKey(), 14, Ui.TEXT2, true);
            appName.setPadding(dp(ctx, 4), dp(ctx, 12), 0, 0);
            right.addView(appName);
            for (JSONObject w : e.getValue()) {
                final int id = w.optInt("id"), ww = w.optInt("w"), hh = w.optInt("h");
                final String app = w.optString("app"), t = w.optString("title");
                screenRow(right, "window", t.isEmpty() ? app : t, ww + "×" + hh, host.isWindowOpen(id), () -> host.openGameWindow(id, app, t, ww, hh));
            }
        }
    }

    /// Animación al cambiar de página: las columnas entran deslizándose
    private void slide(int dir) {
        for (View v : new View[]{left, right}) {
            ((ScrollView) v.getParent()).scrollTo(0, 0);
            v.animate().cancel();
            v.setAlpha(0f); v.setTranslationX(dir * dp(ctx, 30));
            v.animate().alpha(1f).translationX(0).setDuration(200).setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
        }
    }

    /// Calibrar las manos: cuenta regresiva con el pedido, después mide (1,5 s) y muestra el resultado
    private void calibrate(int n) {
        String ask = I18n.t("Agarrá los dos controles como para jugar, delante tuyo y a la vista del visor. Quedate quieto…");
        if (n > 0) { calMsg = ask + " " + n; render(); left.postDelayed(() -> calibrate(n - 1), 1000); return; }
        calMsg = I18n.t("Midiendo… no te muevas"); render();
        host.handCalibrate(st -> {
            calMsg = st == 3 ? I18n.t("Listo: las dos manos quedaron calibradas.")
                   : st == 1 ? I18n.t("Solo se calibró la mano izquierda (la derecha no se vio bien). Probá de nuevo.")
                   : st == 2 ? I18n.t("Solo se calibró la mano derecha (la izquierda no se vio bien). Probá de nuevo.")
                   : st == 8 ? I18n.t("Tu visor no pudo seguir las manos y los controles a la vez. Actualizá el visor y probá de nuevo.")
                   : I18n.t("No vi tus manos con los controles. Probá de nuevo, con los controles a la vista.");
            render();
            left.postDelayed(() -> { calMsg = null; render(); }, 6000);
        });
    }

    /// El ángulo de las manos se guarda por juego (cada juego pone la mano a su manera): la clave lleva el nombre del juego abierto
    static String handKey(String base) {
        org.json.JSONObject st = Link.I.state();
        String g = st == null ? "" : st.optString("gameName", "");
        return g.isEmpty() ? base : base + "@" + g;
    }

    private void applyAngles() { host.setHandAngles(0, 0); }   // (la parte VR lee los valores de cada mano)

    /// Ajuste fino de a 5°: «−» valor «+» (y se aplica al instante); mantener apretado repite
    private void stepper(String title, String hint, String key, int max, String lessName, String moreName) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(ctx, 18), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12));
        box.setBackground(Ui.hoverable(ctx, Ui.FILL, 20, false));
        box.addView(Ui.label(ctx, title, 16, Ui.TEXT, true));
        if (hint != null) box.addView(Ui.label(ctx, hint, 13, Ui.TEXT2, false));
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(ctx, 10), 0, 0);
        final int cur = prefs().getInt(key, 0);
        TextView val = Ui.label(ctx, (cur > 0 ? "+" : "") + cur + "°", 22, cur == 0 ? Ui.TEXT : Ui.ACCENT_TEXT, true);
        val.setGravity(Gravity.CENTER);
        java.util.function.IntConsumer step = d -> {
            int v = Math.max(-max, Math.min(max, prefs().getInt(key, 0) + d));
            prefs().edit().putInt(key, v).apply();
            applyAngles();
            val.setText((v > 0 ? "+" : "") + v + "°");
            val.setTextColor(v == 0 ? Ui.TEXT : Ui.ACCENT_TEXT);
        };
        String[][] btns = {{"−15", "-15"}, {"−5", "-5"}, null, {"+5", "5"}, {"+15", "15"}};
        for (String[] bt : btns) {
            if (bt == null) { row.addView(val, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f)); continue; }
            final int d = Integer.parseInt(bt[1]);
            TextView b = Ui.pill(ctx, bt[0]);
            b.setTextSize(15);
            b.setOnClickListener(v -> step.accept(d));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = dp(ctx, 4); lp.rightMargin = dp(ctx, 4);
            row.addView(b, lp);
        }
        box.addView(row);
        LinearLayout ends = new LinearLayout(ctx);
        ends.setOrientation(LinearLayout.HORIZONTAL);
        TextView l = Ui.label(ctx, "← " + lessName, 12, Ui.TEXT3, false), r = Ui.label(ctx, moreName + " →", 12, Ui.TEXT3, false);
        ends.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.setGravity(Gravity.END);
        ends.addView(r, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ends.setPadding(dp(ctx, 4), dp(ctx, 4), dp(ctx, 4), 0);
        box.addView(ends);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(ctx, 8);
        right.addView(box, blp);
    }

    private LinearLayout.LayoutParams rowSpacing() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 8);
        return lp;
    }

    private void leftPills(String title, String hint, String[] names, int cur, java.util.function.IntConsumer pick) {
        pillsInto(left, title, hint, names, cur, pick);
    }

    private static int indexOf(int[] a, int v) {
        int best = 0;
        for (int i = 0; i < a.length; i++) if (Math.abs(a[i] - v) < Math.abs(a[best] - v)) best = i;
        return best;
    }

    /// Imagen del juego: perfil rápido, detalle opcional y «Aplicar» (lo guarda la Mac)
    private void gameQuality(JSONObject st) {
        right.addView(Ui.section(ctx, I18n.t("Imagen del juego")));
        JSONObject cfg = st == null ? null : st.optJSONObject("cfg");
        if (cfg == null) {
            right.addView(Ui.label(ctx, I18n.t("Sin conexión con la Mac"), 15, Ui.TEXT2, false));
            return;
        }
        // Para este juego o para todos: si el juego ya tiene su propia calidad, arranca en «este juego»
        JSONObject advSt = st.optJSONObject("adv"), g = advSt == null ? null : advSt.optJSONObject("game");
        JSONObject ownAll = advSt == null ? null : advSt.optJSONObject("own");
        JSONObject own = g == null || ownAll == null ? null : ownAll.optJSONObject(g.optString("name"));
        if (qAll < 0) qAll = own != null && own.has("eye") ? 0 : 1;
        if (g != null) pills(I18n.t("Para"), I18n.t("Un juego con calidad propia siempre usa la suya"),
                new String[]{I18n.t("Este juego"), I18n.t("Todos los juegos")}, qAll, i -> { qAll = i; selEye = -1; applied = false; });
        else qAll = 1;
        JSONObject q = cfg;   // lo que vale ahora para lo elegido: la general o la del juego encima
        if (qAll == 0 && own != null) {
            try { q = new JSONObject(cfg.toString()); for (String k : new String[]{"eye", "eyeH", "fps", "mbps", "fov"}) if (own.has(k)) q.put(k, own.get(k)); }
            catch (Exception ignored) { }
        }
        int qw = q.optInt("eye", 1832), qh = q.optInt("eyeH", qw);
        int curEye = MenuUi.indexOfEye(qw, qh), curFps = indexOf(FPSS, q.optInt("fps", 90)), curMbps = indexOf(MBPSS, q.optInt("mbps", 150));
        int curFov = MenuUi.fovLevel(q), curFovC = MenuUi.fovSize(q);
        int curCodec = cfg.optString("codec", "hevc").equals("h264") ? 1 : 0;
        String curAudioStr = cfg.optString("audio", "quest");
        int curAudio = curAudioStr.equals("mac") ? 1 : curAudioStr.equals("both") ? 2 : 0;
        String cfgSig = qAll + "|" + curEye + "|" + curFps + "|" + curMbps + "|" + curFov + "|" + curFovC + "|" + curCodec + "|" + curAudio;
        if (selEye < 0 || !cfgSig.equals(lastCfgSig)) {
            lastCfgSig = cfgSig;
            selEye = curEye; selFps = curFps; selMbps = curMbps; selFov = curFov; selFovC = curFovC;
            selCodec = curCodec; selAudio = curAudio;
        }
        int prof = MenuUi.presetOf(selEye, selFps, selMbps);
        if (prof < 0) { custEye = selEye; custFps = selFps; custMbps = selMbps; }   // (para volver a «Personalizado» con lo tuyo)
        final int nP = MenuUi.PRESETS.length;
        String[] pn = new String[nP + 1];
        for (int i = 0; i < nP; i++) pn[i] = I18n.t(MenuUi.PRESET_NAMES[i]) + (i == MenuUi.recommendedPreset() ? " ★" : "");
        pn[nP] = I18n.t("Personalizado");
        final boolean custom = showDetail || prof < 0;
        pills(I18n.t("Calidad"), custom ? I18n.t("Elegí cada ajuste a tu gusto") : I18n.t(MenuUi.presetFor(prof)),
                pn, custom ? nP : prof, i -> {
                    if (i == nP) {
                        showDetail = true;
                        if (custEye >= 0) { selEye = custEye; selFps = custFps; selMbps = custMbps; }
                    } else { showDetail = false; selEye = MenuUi.PRESETS[i][0]; selFps = MenuUi.PRESETS[i][1]; selMbps = MenuUi.PRESETS[i][2]; }
                    applied = false;
                });
        if (showDetail || prof < 0) {
            pills(I18n.t("Nitidez"), I18n.t("Píxeles por ojo · más = la Mac trabaja más") + "\n" + I18n.t("Hay que volver a abrir el juego para que se aplique."),
                    MenuUi.EYE_SHORT, selEye, i -> { selEye = i; applied = false; });
            pills(I18n.t("Fluidez"), I18n.t("Cuadros por segundo del visor"),
                    new String[]{"72 Hz", "80 Hz", "90 Hz", "120 Hz"}, selFps, i -> { selFps = i; applied = false; });
            pills(I18n.t("Calidad de imagen"), I18n.t("Mbps · >200 Mbps requiere H.264 o cable USB-C"),
                    new String[]{"40", "60", "100", "150", "200", "300", "400", "500"}, selMbps, i -> {
                        selMbps = i;
                        if (MBPSS[i] > 200) selCodec = 1;
                        applied = false;
                    });
        }
        if (qAll == 1) {
            pills(I18n.t("Códec de video"), I18n.t("HEVC hasta 200 Mbps · H.264 hasta 500 Mbps"),
                    new String[]{"HEVC", "H.264"}, selCodec, i -> {
                        selCodec = i;
                        if (i == 0 && MBPSS[selMbps] > 200) selMbps = indexOf(MBPSS, 200);
                        applied = false;
                    });
            pills(I18n.t("Sonido"), null,
                    new String[]{I18n.t("Solo visor"), I18n.t("Solo Mac"), I18n.t("En los dos")}, selAudio, i -> { selAudio = i; applied = false; });
        }
        // Foveated encoding: el borde de cada ojo va más chico (menos demora, más nitidez en el centro)
        pills(I18n.t("Foveated encoding"), I18n.t("Borde más liviano: menos demora y un centro más nítido"),
                new String[]{I18n.t("Apagado"), I18n.t("Suave"), I18n.t("Medio"), I18n.t("Fuerte")}, selFov, i -> { selFov = i; applied = false; });
        if (selFov > 0) pills(I18n.t("Tamaño del centro nítido"), null,
                new String[]{I18n.t("Chico"), I18n.t("Medio"), I18n.t("Grande")}, selFovC, i -> { selFovC = i; applied = false; });
        boolean changed = selEye != curEye || selFps != curFps || selMbps != curMbps || selFov != curFov || (selFov > 0 && selFovC != curFovC)
                || (qAll == 1 && (selCodec != curCodec || selAudio != curAudio));
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(ctx, 4), dp(ctx, 10), 0, dp(ctx, 6));
        TextView apply = changed ? Ui.primary(ctx, I18n.t("Aplicar")) : Ui.pill(ctx, I18n.t(applied ? "Aplicado" : "Así está ahora"));
        apply.setEnabled(changed);
        if (!changed) apply.setAlpha(0.6f);
        apply.setOnClickListener(v -> {
            String vals = "\"eye\":" + EYES[selEye] + ",\"eyeH\":" + EYE_HS[selEye] + ",\"fps\":" + FPSS[selFps] + ",\"mbps\":" + MBPSS[selMbps]
                    + ",\"fov\":\"" + MenuUi.fovString(ctx, selFov, selFovC) + "\"";
            if (qAll == 1) {
                vals += ",\"codec\":\"" + MenuUi.CODECS[selCodec] + "\",\"audio\":\"" + MenuUi.AUDIOS[selAudio] + "\"";
            }
            Link.I.send(qAll == 0 ? "{\"type\":\"gamecfg\",\"scope\":\"game\"," + vals + "}" : "{\"type\":\"settings\"," + vals + "}");
            applied = true; drawnKey = ""; render();
        });
        row.addView(apply);
        TextView now = Ui.label(ctx, "  " + I18n.t("Ahora: ") + cfg.optString("run", EYES[curEye] + " · " + FPSS[curFps] + " Hz · " + MBPSS[curMbps] + " Mbps"), 13, Ui.TEXT3, false);
        row.addView(now);
        right.addView(row);
        if (changed || applied) {
            TextView n = Ui.label(ctx, I18n.t("Al aplicar, la imagen se corta unos segundos. La nitidez nueva se ve del todo la próxima vez que abras el juego."), 13, Ui.TEXT2, false);
            n.setPadding(dp(ctx, 4), 0, 0, dp(ctx, 6));
            right.addView(n);
        }
        // Avanzado: escala de render, campo de visión, generación de cuadros, transporte y controles
        LinearLayout adv = Ui.row(ctx, "sliders", I18n.t("Avanzado"), I18n.t("Escala, generación de cuadros, transporte y latencia"));
        adv.addView(Ui.label(ctx, "›", 26, Ui.TEXT2, false));
        adv.setOnClickListener(v -> { advPage = true; drawnKey = ""; render(); slide(1); });
        right.addView(adv);
    }

    /// Fila de opciones (pastillas): título, ayuda y una opción elegida
    private void pills(String title, String hint, String[] names, int cur, java.util.function.IntConsumer pick) {
        pillsInto(right, title, hint, names, cur, pick);
    }

    private void pillsInto(LinearLayout into, String title, String hint, String[] names, int cur, java.util.function.IntConsumer pick) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(ctx, 18), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12));
        box.setBackground(Ui.hoverable(ctx, Ui.FILL, 20, false));
        box.addView(Ui.label(ctx, title, 16, Ui.TEXT, true));
        if (hint != null) box.addView(Ui.label(ctx, hint, 13, Ui.TEXT2, false));
        int perRow = names.length > 5 ? 4 : names.length;
        for (int start = 0; start < names.length; start += perRow) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(ctx, start == 0 ? 10 : 8), 0, 0);
            int end = Math.min(names.length, start + perRow);
            for (int i = start; i < end; i++) {
                final int m = i;
                TextView b = i == cur ? Ui.primary(ctx, names[i]) : Ui.pill(ctx, names[i]);
                b.setTextSize(14);
                b.setPadding(dp(ctx, 5), dp(ctx, 11), dp(ctx, 5), dp(ctx, 11));
                b.setGravity(Gravity.CENTER);
                b.setOnClickListener(v -> { pick.accept(m); drawnKey = ""; render(); });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (i > start) lp.leftMargin = dp(ctx, 8);
                row.addView(b, lp);
            }
            box.addView(row);
        }
        into.addView(box, rowSpacing());
    }

    /// Fila de opciones cortas (la elegida resaltada); al tocar se aplica y se vuelve a dibujar
    private void pills(String[] names, int sel, java.util.function.IntConsumer pick) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(0, dp(ctx, 4), 0, dp(ctx, 4));
        for (int i = 0; i < names.length; i++) {
            final int k = i;
            TextView b = i == sel ? Ui.primary(ctx, names[i]) : Ui.pill(ctx, names[i]);
            b.setTextSize(14);
            b.setPadding(dp(ctx, 14), dp(ctx, 6), dp(ctx, 14), dp(ctx, 6));
            b.setOnClickListener(v -> { pick.accept(k); drawnKey = ""; render(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(ctx, 6);
            r.addView(b, lp);
        }
        left.addView(r);
    }

    private void toggle(String title, String hint, boolean on, java.util.function.Consumer<Boolean> set) {
        toggleInto(list, title, hint, on, set);
    }

    private void rightToggle(String title, String hint, boolean on, java.util.function.Consumer<Boolean> set) {
        toggleInto(right, title, hint, on, set);
    }

    private void toggleInto(LinearLayout into, String title, String hint, boolean on, java.util.function.Consumer<Boolean> set) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(ctx, 18), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12));
        r.setBackground(Ui.hoverable(ctx, Ui.FILL, 20, false));
        r.setClickable(true);
        LinearLayout txt = new LinearLayout(ctx);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.addView(Ui.label(ctx, title, 16, Ui.TEXT, true));
        if (hint != null) txt.addView(Ui.label(ctx, hint, 13, Ui.TEXT2, false));
        r.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout sw = new FrameLayout(ctx);
        GradientDrawable track = new GradientDrawable();
        track.setColor(on ? Ui.ACCENT : Color.argb(70, 255, 255, 255));
        track.setCornerRadius(Ui.rad(ctx, 999));
        sw.setBackground(track);
        View thumb = new View(ctx);
        GradientDrawable th = new GradientDrawable();
        th.setCornerRadius(Ui.dp(ctx, 5));   // (casi cuadrado, como el resto)
        th.setColor(Color.WHITE);
        thumb.setBackground(th);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(dp(ctx, 26), dp(ctx, 26), Gravity.CENTER_VERTICAL | (on ? Gravity.END : Gravity.START));
        tlp.setMargins(dp(ctx, 3), 0, dp(ctx, 3), 0);
        sw.addView(thumb, tlp);
        r.addView(sw, new LinearLayout.LayoutParams(dp(ctx, 56), dp(ctx, 32)));
        r.setOnClickListener(v -> { set.accept(!on); drawnKey = ""; render(); });
        into.addView(r, rowSpacing());
    }
}
