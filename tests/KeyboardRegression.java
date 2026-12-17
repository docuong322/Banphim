package com.vietkey.keyboard;

import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import java.io.FileInputStream;
import java.lang.reflect.Proxy;

/** Kiểm thử độc lập với JDK và android.jar, không cần máy ảo hay dữ liệu người dùng. */
public final class KeyboardRegression {
    private static final String SHOPEE = "com.shopee.vn";
    private static final int SEARCH = EditorInfo.IME_ACTION_SEARCH;
    private static final int TEXT = InputType.TYPE_CLASS_TEXT;
    private static int checks;

    private static void check(boolean ok, String scenario) {
        if (!ok) throw new AssertionError(scenario);
        checks++;
    }

    private static EditorPolicy policy(String pkg, int type, int options) {
        return new EditorPolicy(pkg, type, options, false, false, false);
    }

    private static void fieldTypes() {
        check(policy(SHOPEE, TEXT, 0).direct, "Shopee direct");
        check(policy(SHOPEE, InputType.TYPE_NULL, 0).telex, "Shopee TYPE_NULL");
        check(!policy("other", InputType.TYPE_NULL, 0).telex, "legacy input");
        check(policy("other", TEXT, SEARCH).direct, "search direct");
        check(!policy("other", TEXT, 0).direct, "composing preference");
        check(policy(SHOPEE, TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, SEARCH).telex, "no suggestions");
        int email = TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
        check(policy(SHOPEE, email, SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI).telex, "search email layout");
        check(!policy(SHOPEE, email, EditorInfo.IME_ACTION_DONE).telex, "login email");
        int uri = TEXT | InputType.TYPE_TEXT_VARIATION_URI;
        check(policy(SHOPEE, uri, SEARCH).telex && !policy("other", uri, 0).telex, "URI");
        for (int restricted : new int[]{InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE,
                InputType.TYPE_CLASS_DATETIME, TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD,
                TEXT | InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD}) {
            check(!policy(SHOPEE, restricted, SEARCH).telex, "restricted " + restricted);
        }
    }

    private final StringBuilder buffer = new StringBuilder();
    private int batch, deletes, keyEvents, available = 100;
    private boolean refuse, selected;
    private final InputConnection ic = (InputConnection) Proxy.newProxyInstance(
            InputConnection.class.getClassLoader(), new Class<?>[]{InputConnection.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "beginBatchEdit": batch++; return true;
                    case "endBatchEdit": batch--; return false;
                    case "deleteSurroundingText":
                        if (refuse) return false;
                        deletes += (int)args[0];
                        buffer.setLength(buffer.length() - (int)args[0]);
                        return true;
                    case "commitText": buffer.append(args[0]); return true;
                    case "getSelectedText": return selected ? "x" : null;
                    case "getTextBeforeCursor":
                        if (available < 0) return null;
                        return buffer.substring(Math.max(0, buffer.length() - Math.min(available, (int)args[0])));
                    default: throw new AssertionError(method.getName());
                }
            });

    private boolean update(String old, String next, boolean keys) {
        boolean done = DirectEdit.replace(ic, old, next, keys, () -> {
            keyEvents++;
            buffer.setLength(buffer.length() - 1);
        });
        check(batch == 0, "batch balanced");
        return done;
    }

    private void search(String telex, String expected, boolean keys) {
        buffer.setLength(0);
        deletes = keyEvents = 0;
        LangContext lang = new LangContext();
        for (String word : telex.split(" ")) {
            if (buffer.length() > 0) ic.commitText(" ", 1);
            TelexEngine e = new TelexEngine();
            for (char c : word.toCharArray()) {
                String prev = e.text();
                check(update(prev, e.type(c), keys), "insert");
                check(DirectEdit.matches(ic, e.text(), true), "cursor after " + e.text());
            }
            update(e.text(), lang.decide(e, true, true), keys);
        }
        check(expected.contentEquals(buffer), telex + " => " + buffer + ", expected " + expected);
        check(keys ? deletes == 0 : keyEvents == 0, "delete route");
    }

    private void editing() {
        buffer.setLength(0);
        deletes = 0;
        update("", "d", false);
        update("d", "di", false);
        update("di", "die", false);
        check(deletes == 0, "no rewrite during append");
        update("die", "diê", false);
        check(deletes == 1 && "diê".contentEquals(buffer), "smallest changed suffix");
        update("diê", "di", false);
        check("di".contentEquals(buffer), "backspace");
        selected = true;
        check(!DirectEdit.matches(ic, "di", true), "selection");
        selected = false;
        check(!DirectEdit.matches(ic, "da", true), "moved cursor");
        refuse = true;
        check(!update("di", "dí", false) && "di".contentEquals(buffer), "closed connection");
        refuse = false;
        buffer.setLength(0);
        buffer.append("hoc");
        TelexEngine e = new TelexEngine();
        check(e.seed("hoc") && update("hoc", e.type('j'), false)
                && "học".contentEquals(buffer), "seed");
        update("học", e.backspace(), false);
        check("hoc".contentEquals(buffer), "undo tone");
    }

    private static void keySettings() {
        int base = 0xFF325A6F, text = 0xFFFFFFFF;
        for (int opacity : new int[]{20, 32, 90, 100}) {
            for (boolean photo : new boolean[]{false, true}) {
                check(KeySettings.stroke(text, true, photo, opacity) >>> 24 > 0, "visible outline");
                check(KeySettings.fill(base, true, false, false, opacity) == 0, "transparent letter");
                check(KeySettings.fill(base, true, false, true, opacity) == 0, "transparent function");
                check(KeySettings.fill(base, true, true, true, opacity) == 0, "transparent enter");
                check(KeySettings.fill(base, false, false, false, opacity) >>> 24 == 255 * opacity / 100,
                        "restored opacity");
                check(KeySettings.fill(base, false, false, true, opacity) >>> 24
                        == 255 * Math.min(opacity + 14, 100) / 100, "bounded function opacity");
            }
        }
        check(KeySettings.flashFill(text, true, true) == 0, "no tap fill on outline");
        check(KeySettings.flashFill(text, false, false) == 0, "flash off");
        check(KeySettings.flashFill(text, false, true) >>> 24 < 50, "soft flash");
        check(KeySettings.FLASH_MS <= 150, "short flash");
        for (int i = 1; i <= 100; i++) {
            int amplitude = KeySettings.amplitude(i);
            check(amplitude > 0 && amplitude <= 255 && amplitude >= KeySettings.amplitude(i - 1), "amplitude");
            int ms = KeySettings.durationMs(i, false);
            check(ms > 0 && ms <= 32 && ms >= KeySettings.durationMs(i - 1, false), "duration fallback");
            check(KeySettings.volume(i) > KeySettings.volume(i - 1), "volume");
        }
        check(KeySettings.volume(-1) == 0 && KeySettings.volume(101) == 1, "volume range");
    }

    public static void main(String[] args) throws Exception {
        EnglishCollisions.load(new FileInputStream("app/src/main/assets/en_words.txt"));
        keySettings();
        fieldTypes();
        KeyboardRegression t = new KeyboardRegression();
        t.editing();
        for (boolean keys : new boolean[]{false, true}) {
            t.available = 32;
            t.search("ddieenj thoaij", "điện thoại", keys);
            t.search("aos thun", "áo thun", keys);
            t.search("giafy nuwx", "giày nữ", keys);
            t.search("tieengs Vieetj", "tiếng Việt", keys);
            t.search("dduwocj", "được", keys);
            t.search("banj vaof play console", "bạn vào play console", keys);
            t.available = 1;
            t.search("dduwowngf", "đường", keys);
            t.available = 0;
            t.search("ddoof chowi", "đồ chơi", keys);
            check(!DirectEdit.matches(t.ic, "chơi", false), "empty in a normal field");
            t.available = -1;
            t.search("tuis xachs", "túi xách", keys);
        }
        System.out.println("OK - " + checks + " checks");
    }
}
