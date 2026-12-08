package com.termux.view;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyEvent;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class T2eConfig {
    public static final String PREFS_NAME = "termux_t2e_prefs";

    public static final int SCAN_ALT = 56;
    public static final int SCAN_SYM = 253;
    public static final int SCAN_FN = 251;
    public static final int SCAN_RIGHT_SHIFT = 54;
    public static final int SCAN_LEFT_SHIFT = 42;
    public static final int SCAN_ENTER = 28;
    public static final int SCAN_I = 23;
    public static final int SCAN_J = 36;
    public static final int SCAN_K = 37;
    public static final int SCAN_L = 38;

    public static final int MOD_SHIFT = 1;
    public static final int MOD_ALT = 2;
    public static final int MOD_CTRL = 4;
    public static final int MOD_FN = 8;

    public static final String PROFILE_DEFAULT = "Titan 2 Elite (Default)";
    public static final String PROFILE_CLASSIC = "Titan Classic (RShift = Tab)";
    public static final String PROFILE_ARROWS = "Titan + fn Arrows (IJKL)";
    public static final String PROFILE_STOCK = "Stock (No Remapping)";

    public enum KeyAction {
        CTRL_MOD("ctrl_mod", "Ctrl Modifier (hold)", true),
        ALT_MOD("alt_mod", "Alt / Symbol Layer (hold)", true),
        ESCAPE("escape", "Escape (Esc)", false),
        TAB("tab", "Tab", false),
        NEWLINE("newline", "Insert Newline (TUI)", false),
        UP("up", "Arrow Up", false),
        DOWN("down", "Arrow Down", false),
        LEFT("left", "Arrow Left", false),
        RIGHT("right", "Arrow Right", false),
        HOME("home", "Home", false),
        END("end", "End", false),
        PAGE_UP("page_up", "Page Up", false),
        PAGE_DOWN("page_down", "Page Down", false);

        public final String id;
        public final String label;
        public final boolean isModifier;

        KeyAction(String id, String label, boolean isModifier) {
            this.id = id;
            this.label = label;
            this.isModifier = isModifier;
        }

        public static KeyAction fromId(String id) {
            for (KeyAction a : values()) {
                if (a.id.equals(id)) return a;
            }
            return null;
        }
    }

    public static final class KeyTrigger {
        public final int scanCode;
        public final int modMask;

        public KeyTrigger(int scanCode, int modMask) {
            this.scanCode = scanCode;
            this.modMask = modMask;
        }

        public boolean isBound() {
            return scanCode > 0;
        }

        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("scan", scanCode);
            o.put("mod", modMask);
            return o;
        }

        public static KeyTrigger fromJson(JSONObject o) {
            if (o == null) return new KeyTrigger(0, 0);
            return new KeyTrigger(o.optInt("scan", 0), o.optInt("mod", 0));
        }

        public String format() {
            if (!isBound()) return "Unbound";
            StringBuilder sb = new StringBuilder();
            if ((modMask & MOD_CTRL) != 0) sb.append("Ctrl + ");
            if ((modMask & MOD_ALT) != 0) sb.append("Alt + ");
            if ((modMask & MOD_SHIFT) != 0) sb.append("Shift + ");
            if ((modMask & MOD_FN) != 0) sb.append("fn + ");
            sb.append(scanCodeName(scanCode));
            return sb.toString();
        }
    }

    public static final class KeyProfile {
        public String name;
        public boolean builtIn;
        public boolean altSymbolLayer;
        public final EnumMap<KeyAction, KeyTrigger> bindings = new EnumMap<>(KeyAction.class);

        public KeyProfile(String name, boolean builtIn, boolean altSymbolLayer) {
            this.name = name;
            this.builtIn = builtIn;
            this.altSymbolLayer = altSymbolLayer;
            for (KeyAction a : KeyAction.values()) {
                bindings.put(a, new KeyTrigger(0, 0));
            }
        }

        public KeyProfile copy(String newName, boolean isBuiltIn) {
            KeyProfile p = new KeyProfile(newName, isBuiltIn, this.altSymbolLayer);
            for (KeyAction a : KeyAction.values()) {
                KeyTrigger t = bindings.get(a);
                p.bindings.put(a, t != null ? new KeyTrigger(t.scanCode, t.modMask) : new KeyTrigger(0, 0));
            }
            return p;
        }

        public KeyTrigger get(KeyAction action) {
            KeyTrigger t = bindings.get(action);
            return t != null ? t : new KeyTrigger(0, 0);
        }

        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("name", name);
            o.put("builtIn", builtIn);
            o.put("altSymbolLayer", altSymbolLayer);
            JSONObject b = new JSONObject();
            for (KeyAction a : KeyAction.values()) {
                KeyTrigger t = get(a);
                if (t.isBound()) {
                    b.put(a.id, t.toJson());
                }
            }
            o.put("bindings", b);
            return o;
        }

        public static KeyProfile fromJson(JSONObject o) {
            String name = o.optString("name", "Custom");
            boolean builtIn = o.optBoolean("builtIn", false);
            boolean altLayer = o.optBoolean("altSymbolLayer", true);
            KeyProfile p = new KeyProfile(name, builtIn, altLayer);
            JSONObject b = o.optJSONObject("bindings");
            if (b != null) {
                Iterator<String> keys = b.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    KeyAction a = KeyAction.fromId(k);
                    if (a != null) {
                        p.bindings.put(a, KeyTrigger.fromJson(b.optJSONObject(k)));
                    }
                }
            }
            return p;
        }
    }

    public boolean scrollFilterEnabled = true;
    public int scrollThresholdPx = 150;
    public int typingCooldownMs = 250;
    public int scrollGainPct = 160;
    public boolean allowHorizontalScroll = false;

    public boolean autoWakeLock = true;

    public String activeProfileName = PROFILE_DEFAULT;
    public final LinkedHashMap<String, KeyProfile> profiles = new LinkedHashMap<>();

    private static volatile long sVersion = 1L;
    private static volatile boolean sNeedsUiReload = false;

    public static long getVersion() {
        return sVersion;
    }

    public static void bumpVersion() {
        sVersion++;
    }

    public static void markNeedsUiReload() {
        sNeedsUiReload = true;
    }

    public static boolean consumeNeedsUiReload() {
        boolean needed = sNeedsUiReload;
        sNeedsUiReload = false;
        return needed;
    }

    public static T2eConfig load(Context context) {
        T2eConfig cfg = new T2eConfig();
        cfg.populateBuiltInProfiles();

        if (context == null) return cfg;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        cfg.scrollFilterEnabled = prefs.getBoolean("scroll_filter_enabled", true);
        cfg.scrollThresholdPx = clamp(prefs.getInt("scroll_threshold_px", 150), 30, 300);
        cfg.typingCooldownMs = clamp(prefs.getInt("typing_cooldown_ms", 250), 0, 1000);
        cfg.scrollGainPct = clamp(prefs.getInt("scroll_gain_pct", 160), 50, 350);
        cfg.allowHorizontalScroll = prefs.getBoolean("allow_horizontal_scroll", false);
        cfg.autoWakeLock = prefs.getBoolean("auto_wake_lock", true);
        cfg.activeProfileName = prefs.getString("active_profile", PROFILE_DEFAULT);

        String profilesJson = prefs.getString("profiles_json", null);
        if (profilesJson != null && !profilesJson.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(profilesJson);
                for (int i = 0; i < arr.length(); i++) {
                    KeyProfile p = KeyProfile.fromJson(arr.getJSONObject(i));
                    cfg.profiles.put(p.name, p);
                }
            } catch (JSONException ignored) {
            }
        }

        if (!cfg.profiles.containsKey(cfg.activeProfileName)) {
            cfg.activeProfileName = PROFILE_DEFAULT;
        }
        return cfg;
    }

    public void save(Context context) {
        if (context == null) return;
        JSONArray arr = new JSONArray();
        for (KeyProfile p : profiles.values()) {
            try {
                arr.put(p.toJson());
            } catch (JSONException ignored) {
            }
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
            .putBoolean("scroll_filter_enabled", scrollFilterEnabled)
            .putInt("scroll_threshold_px", scrollThresholdPx)
            .putInt("typing_cooldown_ms", typingCooldownMs)
            .putInt("scroll_gain_pct", scrollGainPct)
            .putBoolean("allow_horizontal_scroll", allowHorizontalScroll)
            .putBoolean("auto_wake_lock", autoWakeLock)
            .putString("active_profile", activeProfileName)
            .putString("profiles_json", arr.toString())
            .apply();
        bumpVersion();
    }

    public KeyProfile getActiveProfile() {
        KeyProfile p = profiles.get(activeProfileName);
        if (p == null) {
            p = createBuiltInProfile(PROFILE_DEFAULT);
            profiles.put(p.name, p);
            activeProfileName = p.name;
        }
        return p;
    }

    public List<String> getProfileNames() {
        return new ArrayList<>(profiles.keySet());
    }

    public void resetProfile(String name) {
        KeyProfile builtIn = createBuiltInProfile(name);
        if (builtIn != null) {
            profiles.put(name, builtIn);
        }
    }

    private void populateBuiltInProfiles() {
        profiles.put(PROFILE_DEFAULT, createBuiltInProfile(PROFILE_DEFAULT));
        profiles.put(PROFILE_CLASSIC, createBuiltInProfile(PROFILE_CLASSIC));
        profiles.put(PROFILE_ARROWS, createBuiltInProfile(PROFILE_ARROWS));
        profiles.put(PROFILE_STOCK, createBuiltInProfile(PROFILE_STOCK));
    }

    public static KeyProfile createBuiltInProfile(String name) {
        if (PROFILE_DEFAULT.equals(name)) {
            KeyProfile p = new KeyProfile(PROFILE_DEFAULT, true, true);
            p.bindings.put(KeyAction.CTRL_MOD, new KeyTrigger(SCAN_SYM, 0));
            p.bindings.put(KeyAction.ALT_MOD, new KeyTrigger(SCAN_ALT, 0));
            p.bindings.put(KeyAction.ESCAPE, new KeyTrigger(SCAN_FN, 0));
            p.bindings.put(KeyAction.NEWLINE, new KeyTrigger(SCAN_ENTER, MOD_SHIFT));
            return p;
        }
        if (PROFILE_CLASSIC.equals(name)) {
            KeyProfile p = createBuiltInProfile(PROFILE_DEFAULT).copy(PROFILE_CLASSIC, true);
            p.bindings.put(KeyAction.TAB, new KeyTrigger(SCAN_RIGHT_SHIFT, 0));
            return p;
        }
        if (PROFILE_ARROWS.equals(name)) {
            KeyProfile p = createBuiltInProfile(PROFILE_DEFAULT).copy(PROFILE_ARROWS, true);
            p.bindings.put(KeyAction.ESCAPE, new KeyTrigger(0, 0));
            p.bindings.put(KeyAction.UP, new KeyTrigger(SCAN_I, MOD_FN));
            p.bindings.put(KeyAction.DOWN, new KeyTrigger(SCAN_K, MOD_FN));
            p.bindings.put(KeyAction.LEFT, new KeyTrigger(SCAN_J, MOD_FN));
            p.bindings.put(KeyAction.RIGHT, new KeyTrigger(SCAN_L, MOD_FN));
            return p;
        }
        if (PROFILE_STOCK.equals(name)) {
            return new KeyProfile(PROFILE_STOCK, true, false);
        }
        return null;
    }

    public static String scanCodeName(int scanCode) {
        switch (scanCode) {
            case SCAN_SYM: return "Sym";
            case SCAN_ALT: return "Alt";
            case SCAN_FN: return "fn";
            case SCAN_LEFT_SHIFT: return "Left Shift";
            case SCAN_RIGHT_SHIFT: return "Right Shift";
            case SCAN_ENTER: return "Enter";
            case 14: return "Backspace";
            case 57: return "Space";
            case 158: return "Back";
            case 16: return "Q";
            case 17: return "W";
            case 18: return "E";
            case 19: return "R";
            case 20: return "T";
            case 21: return "Y";
            case 22: return "U";
            case 23: return "I";
            case 24: return "O";
            case 25: return "P";
            case 30: return "A";
            case 31: return "S";
            case 32: return "D";
            case 33: return "F";
            case 34: return "G";
            case 35: return "H";
            case 36: return "J";
            case 37: return "K";
            case 38: return "L";
            case 44: return "Z";
            case 45: return "X";
            case 46: return "C";
            case 47: return "V";
            case 48: return "B";
            case 49: return "N";
            case 50: return "M";
            default: return "Scan#" + scanCode;
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
