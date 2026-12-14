package app.playtrail.local;

import java.util.Locale;

/** The app's own text: Dutch on a Dutch phone, English everywhere else. */
final class T {
    static boolean nl() {
        return "nl".equals(Locale.getDefault().getLanguage());
    }

    static String t(String nl, String en) {
        return nl() ? nl : en;
    }
}
