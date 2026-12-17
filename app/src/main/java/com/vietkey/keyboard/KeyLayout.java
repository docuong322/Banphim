package com.vietkey.keyboard;

import android.content.SharedPreferences;
import java.util.ArrayList;

final class KeyLayout {
    private KeyLayout() {}

    static final String[] NUM_ROW = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"};
    static final String[][] LETTER_ROWS = {
            {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
            {"a", "s", "d", "f", "g", "h", "j", "k", "l"},
            {"SHIFT", "z", "x", "c", "v", "b", "n", "m", "DEL"}
    };
    static final String[] BOTTOM = {"SYM", ",", "LANG", "SPACE", ".", "ENTER"};
    static final String[] SYM1 = {"@", "#", "$", "%", "&", "-", "+", "(", ")", "/"};
    static final String[] SYM2_OLD = {"=", "~", "*", "\"", "'", ":", ";", "!", "?", "DEL"};
    static final String[] SYM2_NEW = {"*", "\"", "'", ":", ";", "!", "?", "_", "=", "~"};
    static final String[] SYM3_NEW = {"[", "]", "{", "}", "<", ">", "\\", "|", "^", "DEL"};

    static ArrayList<String[]> layoutRows(SharedPreferences prefs, boolean symbols) {
        boolean numRow = prefs.getBoolean(Cfg.K_NUMROW, true);
        ArrayList<String[]> rows = new ArrayList<>();
        if (!symbols) {
            if (numRow) rows.add(NUM_ROW);
            rows.add(LETTER_ROWS[0]);
            rows.add(LETTER_ROWS[1]);
            rows.add(LETTER_ROWS[2]);
        } else {
            rows.add(NUM_ROW);
            rows.add(SYM1);
            if (numRow) {
                rows.add(SYM2_NEW);
                rows.add(SYM3_NEW);
            } else {
                rows.add(SYM2_OLD);
            }
        }
        rows.add(BOTTOM);
        return rows;
    }

    static float weightFor(String id) {
        switch (id) {
            case "SHIFT":
            case "DEL":
            case "SYM":
            case "ENTER":
                return 1.5f;
            case "LANG":
                return 1.2f;
            default:
                return 1f;
        }
    }

    static boolean isSpecial(String id) {
        return id.length() > 1 && !id.equals("SPACE");
    }

}
