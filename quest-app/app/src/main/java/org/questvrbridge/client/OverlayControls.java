package org.questvrbridge.client;

/** Shared wire values and labels for the lobby, quick settings and watch. */
final class OverlayControls {
    static final String DEFAULT = "y2x";
    static final String[] SHORTCUTS = {DEFAULT, "x2x", "menu2x", "watchOnly"};

    // Presentation order is independent of the stable native IDs.
    static int shortcutCode(String value) {
        if ("menu2x".equals(value)) return 0;
        if ("watchOnly".equals(value)) return 2;
        if ("x2x".equals(value)) return 3;
        return 1;
    }

    static int shortcutIndex(String value) {
        for (int i = 0; i < SHORTCUTS.length; i++) if (SHORTCUTS[i].equals(value)) return i;
        return 0;
    }

    static String[] shortcutLabels() {
        return new String[]{"Y", "X", I18n.t("Menú"), I18n.t("Sin botón")};
    }

    static String shortcutHint(String value) {
        return "watchOnly".equals(value) ? I18n.t("Usá el reloj o los ajustes rápidos")
                : I18n.f("Doble toque en %s", shortcutLabels()[shortcutIndex(value)]);
    }

    static final int[] DRAG_MODES = {0, 3, 4, 1, 2};

    static int dragIndex(int mode) {
        for (int i = 0; i < DRAG_MODES.length; i++) if (DRAG_MODES[i] == mode) return i;
        return 0;
    }

    static String[] dragLabels() {
        return new String[]{I18n.t("Apagado"), "Grip + X", "Grip + A", "L3", "R3"};
    }

    static String dragHint(int mode) {
        if (mode >= 3) return I18n.f("Mantené Grip y después %s para arrastrar. Sin soltar Grip, tocá %s dos veces para volver.",
                mode == 3 ? "X" : "A", mode == 3 ? "X" : "A");
        if (mode > 0) return I18n.t("Mantené apretado el stick para moverte en el espacio · doble clic para volver");
        return I18n.t("Grip + X (izquierda) o Grip + A (derecha) evita apretar el stick.");
    }

    static int dragMode(int mode) { return mode >= 0 && mode <= 4 ? mode : 0; }

    // A legacy renderer clamps any number above 2 to R3. Keep new bindings local there.
    static String dragPreference(int mode) {
        String field = mode > 2 ? "spaceDragBinding" : "spaceDrag";
        return "{\"type\":\"pref\",\"" + field + "\":" + mode + "}";
    }

    // 1.06-obelisk used the old prefix, including the three saved window layouts.
    static void migrate(android.content.SharedPreferences prefs) {
        android.content.SharedPreferences.Editor edit = prefs.edit();
        java.util.Map<String, ?> saved = prefs.getAll();
        for (String suffix : new String[]{"Enabled", "WatchEnabled", "WatchHand", "Shortcut",
                "Opacity", "Curve", "DeskAudio", "LayoutsV1"}) {
            String key = "overlay" + suffix;
            if (saved.containsKey(key)) continue;
            Object value = saved.get("wayvr" + suffix);
            if (value instanceof String) edit.putString(key, (String) value);
            else if (value instanceof Boolean) edit.putBoolean(key, (Boolean) value);
            else if (value instanceof Integer) edit.putInt(key, (Integer) value);
        }
        edit.apply();
    }

    private OverlayControls() {}
}
