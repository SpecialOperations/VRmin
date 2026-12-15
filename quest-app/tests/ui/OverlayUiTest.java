package org.questvrbridge.client;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

// From quest-app: gradle -Pandroid.useAndroidX=true -I tests/overlay-ui.gradle testDebugUnitTest
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class OverlayUiTest {
    private final List<String> calls = new ArrayList<>();
    private Context context;
    private SharedPreferences prefs;
    private boolean pinned;

    @Before public void setup() {
        context = RuntimeEnvironment.getApplication();
        I18n.init(context);
        I18n.setLang("en");
        prefs = context.getSharedPreferences("qvb", 0);
        prefs.edit().clear().apply();
    }

    // Simulate only the host callbacks used by these views, without starting OpenXR.
    private <T> T host(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class[]{type}, (obj, method, args) -> {
            String name = method.getName();
            switch (name) {
                case "hasPinnedWindow": return pinned;
                case "shortcut": return OverlayControls.DEFAULT;
                case "setOverlayShortcut": prefs.edit().putString("overlayShortcut", (String) args[0]).apply(); break;
                case "setSpaceDrag": prefs.edit().putInt("spaceDrag", (int) args[0]).apply(); break;
                case "openOverlays": return Collections.emptyList();
                case "isEditMode": return true;
            }
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == int.class) return 0;
            if (method.getReturnType() == long.class) return 0L;
            calls.add(name);
            return null;
        }));
    }

    private static View label(View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = label(group.getChildAt(i), text);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static void click(View view, String text) {
        View button = label(view, text);
        assertNotNull(text, button);
        assertTrue(text, button.performClick());
    }

    @Test public void shortcutsAndDragKeepStableIds() {
        GameMenuUi menu = new GameMenuUi(context, host(GameMenuUi.Host.class));
        assertNotNull(label(menu.view(), "Double-tap Y"));
        String[] buttons = {"Menu", "Y", "No button", "X"};
        for (int i = 0; i < buttons.length; i++) {
            click(menu.view(), buttons[i]);
            assertEquals(i, OverlayControls.shortcutCode(prefs.getString("overlayShortcut", "")));
        }
        String[] modes = {"Off", "L3", "R3", "Grip + X", "Grip + A"};
        for (int i = 0; i < modes.length; i++) {
            click(menu.view(), modes[i]);
            assertEquals(i, prefs.getInt("spaceDrag", -1));
            assertEquals(i != 0, label(menu.view(), "Reset position") != null);
            assertTrue(OverlayControls.dragPreference(i).contains(i > 2 ? "\"spaceDragBinding\"" : "\"spaceDrag\""));
        }
        click(menu.view(), "Edit");
        assertTrue(calls.contains("toggleLayout"));
    }

    @Test public void wristGearAndPinnedVisibility() {
        OverlayWatchUi watch = new OverlayWatchUi(context, host(OverlayWatchUi.Host.class));
        assertNull(label(watch.view(), "Hide all"));
        pinned = true;
        watch.render();
        click(watch.view(), "⚙");
        click(watch.view(), "Hide all");
        assertTrue(calls.contains("toggleGameMenu"));
        assertTrue(calls.contains("toggleVisibility"));
    }

    @Test public void confirmClearAndExitLayout() {
        OverlayPickerUi picker = new OverlayPickerUi(context, host(OverlayPickerUi.Host.class));
        picker.render(true);
        click(picker.view(), "Clear");
        assertFalse(calls.contains("clearActiveLayout"));
        click(picker.view(), "Clear all?");
        assertTrue(calls.contains("clearActiveLayout"));
        click(picker.view(), "Done");
        assertTrue(calls.contains("setEditMode"));
        picker.stop();
    }
}
