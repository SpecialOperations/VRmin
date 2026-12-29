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

import static org.questvrbridge.client.Ui.dp;

/**
 * Tutoriales cortos, con un ícono por paso. Aparecen solos la primera vez que llegás a cada lugar (debajo: «No mostrar
 * este otra vez» y «No mostrar más tutoriales») y están todos en la Ayuda (botón «?»), ordenados por tema.
 * Los textos van en los dos idiomas acá mismo (es, en).
 */
final class Tutorials {
    private Tutorials() { }

    /** Un tutorial: ícono, tema, título y pasos ({ícono, español, inglés}). */
    static final class Tut {
        final String id, icon, group, es, en;
        final String[][] steps;
        Tut(String id, String icon, String group, String es, String en, String[][] steps) {
            this.id = id; this.icon = icon; this.group = group; this.es = es; this.en = en; this.steps = steps;
        }
        String title() { return I18n.english() ? en : es; }
    }

    private static String[] s(String icon, String es, String en) { return new String[]{icon, es, en}; }

    /** Temas, en el orden de la Ayuda: {id, español, inglés} */
    static final String[][] GROUPS = {
            {"start", "Primeros pasos", "Getting started"},
            {"screens", "Pantallas y ventanas", "Screens and windows"},
            {"games", "Juegos VR", "VR Games"},
    };

    static final Tut[] ALL = {
            // ---------------------------------------------------------------- primeros pasos
            new Tut("conectar", "laptop", "start", "Conectar tu Mac", "Connecting your Mac", new String[][]{
                    s("laptop", "Abrí Obelisk FX en la Mac y activá el servidor VR.", "Open Obelisk FX on your Mac and start the VR server."),
                    s("cable", "Uní el Quest y la Mac con un cable USB-C (prioridad automática, menor demora) o usá la misma red Wi-Fi.", "Connect your Quest to the Mac with a USB-C cable (prioritized automatically, lowest latency) or use the same Wi-Fi network."),
                    s("check", "Elegí tu Mac en «Conexión». La primera vez, escribí el código de 6 números que aparece en Obelisk FX.", "Pick your Mac in “Connection”. The first time, enter the 6-digit pairing code shown in Obelisk FX."),
            }),
            // ---------------------------------------------------------------- pantallas
            new Tut("escritorio", "display", "screens", "Ver tu Mac", "Seeing your Mac", new String[][]{
                    s("display", "En «Escritorio» activás la pantalla principal de tu Mac, o abrila encima de un juego con «Escritorio Mac».", "In “Desktop” you can view your Mac's main screen, or open it over any VR game with “Mac Desktop”."),
                    s("window", "También podés abrir ventanas sueltas de apps o agregar un monitor virtual desde «Más ventanas».", "You can also open individual app windows or add a virtual monitor from “More windows”."),
                    s("pinch", "En VR, agarrá la barrita debajo de una ventana flotante con el menú abierto para moverla.", "In VR, grab the bar beneath a floating window while the in-game menu is open to move it."),
            }),
            // ---------------------------------------------------------------- juegos
            new Tut("juego_abrir", "gamepad", "games", "Abrir un juego VR", "Playing VR games", new String[][]{
                    s("gamepad", "Tocá un juego en «Juegos» (o abrilo desde Obelisk FX en la Mac). Obelisk VR entra solo en modo VR.", "Tap a game in “Games” (or launch it from Obelisk FX on your Mac). Obelisk VR switches into VR automatically."),
                    s("sliders", "Los ajustes de calidad, HUD, micrófono y generación de cuadros se sincronizan en vivo con Obelisk FX.", "Quality, Performance HUD, headset mic, and Frame Generation settings stay synced live with Obelisk FX."),
            }),
            new Tut("juego_menu", "menu", "games", "El menú dentro del juego", "The in-game menu", new String[][]{
                    s("menu", "Mantené el botón de menú del control izquierdo para abrir o cerrar este menú.", "Hold the left controller's menu button to open or close this menu."),
                    s("gamepad", "Mientras está abierto, el juego no recibe tus botones.", "While it is open, the game does not receive controller input."),
                    s("window", "Desde ahí abrís «Escritorio Mac» o ventanas flotantes, y ajustás calidad, sonido, micrófono y altura.", "From here you can open “Mac Desktop” or floating windows, and adjust quality, audio, mic, and height."),
                    s("close", "«Cerrar el juego» cierra el juego en la Mac (tocá dos veces).", "“Close game” closes the game on your Mac (tap twice)."),
            }),
            new Tut("altura", "visor", "games", "Tu altura", "Your height", new String[][]{
                    s("visor", "Sentado: el juego te pone a la altura que elijas, como si estuvieras de pie.", "Seated: the game places you at your chosen height as if you were standing."),
                    s("move", "De pie: «Real» usa tu altura medida por el visor, o elegí una fija.", "Standing: “Real” uses your measured headset height, or pick a fixed height."),
            }),
    };

    static Tut find(String id) { for (Tut t : ALL) if (t.id.equals(id)) return t; return null; }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("qvb", Context.MODE_PRIVATE); }

    /** Los tutoriales no se abren solos: siempre disponibles desde el botón «Ayuda» (?). */
    static boolean wanted(Context c, String id) { return false; }
    static boolean enabled(Context c, String id) { return false; }

    static boolean auto(FrameLayout root, String id) { return false; }
    static boolean auto(FrameLayout root, String id, Runnable after) { return false; }

    static void orStart(FrameLayout root, String id, String startLabel, Runnable start) { start.run(); }

    private static final String TAG = "vrmin-tutorial", TAG_HELP = "vrmin-help";

    private static void close(FrameLayout root, String tag, Runnable after) {
        View v = root.findViewWithTag(tag);
        if (v == null) { if (after != null) after.run(); return; }
        v.setTag(null);
        v.animate().alpha(0f).setDuration(140).withEndAction(() -> { root.removeView(v); if (after != null) after.run(); }).start();
    }

    /** Fondo oscuro a pantalla completa con una tarjeta en el medio; devuelve la columna de la tarjeta. */
    private static LinearLayout sheet(FrameLayout root, String tag) {
        Context c = root.getContext();
        View old = root.findViewWithTag(tag);
        if (old != null) root.removeView(old);
        FrameLayout dim = new FrameLayout(c);
        dim.setTag(tag);
        dim.setBackgroundColor(Color.argb(tag.equals(TAG_HELP) || root.findViewWithTag(TAG_HELP) == null ? 150 : 60, 0, 0, 0));
        dim.setClickable(true);   // (no deja tocar lo de abajo)
        dim.setElevation(dp(c, tag.equals(TAG_HELP) ? 60 : 70));
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = Ui.glass(c, 32, 246);
        bg.setStroke(dp(c, 1), Color.argb(60, 255, 255, 255));
        card.setBackground(bg);
        card.setPadding(dp(c, 30), dp(c, 26), dp(c, 30), dp(c, 22));
        card.setClickable(true);
        int rootW = root.getWidth() > 0 ? root.getWidth() : dp(c, 1000);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.min(dp(c, 700), rootW - dp(c, 40)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        dim.addView(card, lp);
        root.addView(dim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        dim.setAlpha(0f);
        card.setScaleX(0.96f); card.setScaleY(0.96f);
        dim.animate().alpha(1f).setDuration(180).start();
        card.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
        return card;
    }
    private static int maxH(FrameLayout root) {
        Context c = root.getContext();
        int rootH = root.getHeight() > 0 ? root.getHeight() : dp(c, 700);
        return Math.max(dp(c, 240), rootH - dp(c, 260));
    }

    /** Lista con desplazamiento que no pasa de cierta altura (así la tarjeta entra en la pantalla). */
    private static final class MaxScroll extends ScrollView {
        final int maxH;
        MaxScroll(Context c, int maxH) { super(c); this.maxH = maxH; setVerticalScrollBarEnabled(false); }
        @Override protected void onMeasure(int w, int h) {
            int size = MeasureSpec.getSize(h);
            int lim = MeasureSpec.getMode(h) == MeasureSpec.UNSPECIFIED ? maxH : Math.min(size, maxH);
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(lim, MeasureSpec.AT_MOST));
        }
    }

    private static void titleRow(LinearLayout card, String icon, String title, String sub) {
        Context c = card.getContext();
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        View tile = new View(c);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Ui.ACCENT);
        g.setCornerRadius(Ui.rad(c, 14));
        tile.setBackground(g);
        tile.setForeground(Icons.of(c, icon, 28, Ui.ACCENT_DARK));
        tile.setForegroundGravity(Gravity.CENTER);
        r.addView(tile, new LinearLayout.LayoutParams(dp(c, 52), dp(c, 52)));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(c, 16), 0, 0, 0);
        col.addView(Ui.label(c, title, 26, Ui.TEXT, true));
        if (sub != null) col.addView(Ui.label(c, sub, 14, Ui.TEXT2, false));
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(r);
    }

    private static TextView smallButton(Context c, String text, Runnable act) {
        TextView b = Ui.label(c, text, 14, Ui.TEXT2, true);
        b.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8));
        b.setBackground(Ui.hoverable(c, 0, 999, false));
        b.setClickable(true);
        b.setOnClickListener(v -> act.run());
        return b;
    }

    /**
     * Muestra un tutorial. auto: apareció solo (abajo, «No mostrar este otra vez» y «No mostrar más tutoriales");
     * si no, se abrió desde la Ayuda (que queda abierta detrás). start: {texto, acción} para un botón «Empezar».
     */
    static void show(FrameLayout root, Tut t, boolean auto, Runnable after, Object[] start) {
        Context c = root.getContext();
        boolean en = I18n.english();
        LinearLayout card = sheet(root, TAG);
        String groupName = "";
        for (String[] g : GROUPS) if (g[0].equals(t.group)) groupName = en ? g[2] : g[1];
        titleRow(card, t.icon, t.title(), groupName);
        LinearLayout list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        for (String[] st : t.steps) {
            LinearLayout r = new LinearLayout(c);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, dp(c, 7), 0, dp(c, 7));
            r.addView(Ui.iconTile(c, st[0]), new LinearLayout.LayoutParams(dp(c, 42), dp(c, 42)));
            TextView tx = Ui.label(c, en ? st[2] : st[1], 16, Ui.TEXT, false);
            tx.setPadding(dp(c, 14), 0, 0, 0);
            tx.setLineSpacing(0, 1.1f);
            r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            list.addView(r);
        }
        MaxScroll sc = new MaxScroll(c, maxH(root));
        sc.addView(list);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(c, 14);
        card.addView(sc, slp);

        // Abajo: lo principal a la derecha; las opciones de no verlo más, chiquitas a la izquierda
        LinearLayout bar = new LinearLayout(c);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(c, 16);
        card.addView(bar, blp);
        if (auto) {
            LinearLayout opts = new LinearLayout(c);
            opts.setOrientation(LinearLayout.VERTICAL);
            opts.addView(smallButton(c, en ? "Don't show this one again" : "No mostrar este otra vez",
                    () -> { prefs(c).edit().putBoolean("tutNo_" + t.id, true).apply(); close(root, TAG, start == null ? after : null); }));
            opts.addView(smallButton(c, en ? "Don't show any more tutorials" : "No mostrar más tutoriales",
                    () -> { prefs(c).edit().putBoolean("tutOff", true).apply(); close(root, TAG, null); }));
            bar.addView(opts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        } else {
            bar.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        }
        if (start != null) {
            TextView later = Ui.pill(c, en ? "Not now" : "Ahora no");
            later.setOnClickListener(v -> close(root, TAG, null));
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            llp.rightMargin = dp(c, 10);
            bar.addView(later, llp);
            TextView go = Ui.primary(c, (String) start[0]);
            go.setOnClickListener(v -> close(root, TAG, (Runnable) start[1]));
            bar.addView(go);
        } else {
            TextView ok = Ui.primary(c, auto ? (en ? "Got it" : "Entendido") : (en ? "Back to Help" : "Volver a la Ayuda"));
            if (!auto) Ui.leadingIcon(ok, "back", 18, Ui.ACCENT_DARK);
            ok.setOnClickListener(v -> close(root, TAG, after));
            bar.addView(ok);
        }
    }

    /** Una explicación (desde un botón «?»): el texto y «Entendido». */
    static void info(FrameLayout root, String title, String text) {
        Context c = root.getContext();
        LinearLayout card = sheet(root, TAG);
        titleRow(card, "help", title, null);
        TextView t = Ui.label(c, text, 16, Ui.TEXT2, false);
        t.setPadding(0, dp(c, 12), 0, 0);
        card.addView(t);
        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.END);
        TextView ok = Ui.primary(c, I18n.english() ? "Got it" : "Entendido");
        ok.setOnClickListener(v -> close(root, TAG, null));
        bar.addView(ok);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(c, 18);
        card.addView(bar, blp);
    }

    /** Una pregunta antes de algo que borra lo tuyo (como el aviso del portal): «Cancelar» o la acción. */
    static void confirm(FrameLayout root, String title, String text, String yes, Runnable act) {
        Context c = root.getContext();
        LinearLayout card = sheet(root, TAG);
        titleRow(card, "help", title, null);
        TextView t = Ui.label(c, text, 16, Ui.TEXT2, false);
        t.setPadding(0, dp(c, 12), 0, 0);
        card.addView(t);
        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.END);
        TextView no = Ui.pill(c, I18n.english() ? "Cancel" : "Cancelar");
        no.setOnClickListener(v -> close(root, TAG, null));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.rightMargin = dp(c, 10);
        bar.addView(no, nlp);
        TextView ok = Ui.primary(c, yes);
        ok.setOnClickListener(v -> close(root, TAG, act));
        bar.addView(ok);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(c, 18);
        card.addView(bar, blp);
    }

    /** Ayuda: todos los tutoriales por tema, y si aparecen solos o no. */
    static void showHelp(FrameLayout root) {
        Context c = root.getContext();
        boolean en = I18n.english();
        LinearLayout card = sheet(root, TAG_HELP);
        titleRow(card, "help", en ? "Help" : "Ayuda", en ? "Short guides for everything in Obelisk VR" : "Guías cortas de todo Obelisk VR");
        LinearLayout list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        for (String[] g : GROUPS) {
            list.addView(Ui.section(c, en ? g[2] : g[1]));
            for (Tut t : ALL) {
                if (!t.group.equals(g[0])) continue;
                LinearLayout r = Ui.row(c, t.icon, t.title(), null);
                r.addView(Ui.label(c, "›", 26, Ui.TEXT2, false));
                r.setOnClickListener(v -> show(root, t, false, null, null));   // (la Ayuda queda abierta detrás)
                list.addView(r);
            }
        }
        MaxScroll sc = new MaxScroll(c, maxH(root));
        sc.addView(list);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(c, 8);
        card.addView(sc, slp);
        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.END);
        TextView ok = Ui.primary(c, en ? "Close" : "Cerrar");
        ok.setOnClickListener(v -> close(root, TAG_HELP, null));
        bar.addView(ok);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(c, 14);
        card.addView(bar, blp);
    }
}
