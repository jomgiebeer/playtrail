package app.playtrail.local;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;

/** Material 3 colour roles from the phone's own palette (Material You), with the M3 baseline as fallback. */
final class M3 {
    // role, light baseline, dark baseline
    private static final String[][] ROLES = {
            {"primary", "#6750A4", "#D0BCFF"}, {"on_primary", "#FFFFFF", "#381E72"},
            {"primary_container", "#EADDFF", "#4F378B"}, {"on_primary_container", "#21005D", "#EADDFF"},
            {"secondary_container", "#E8DEF8", "#4A4458"}, {"on_secondary_container", "#1D192B", "#E8DEF8"},
            {"surface", "#FEF7FF", "#141218"}, {"surface_container_low", "#F7F2FA", "#1D1B20"},
            {"surface_container", "#F3EDF7", "#211F26"}, {"surface_container_high", "#ECE6F0", "#2B2930"},
            {"surface_container_highest", "#E6E0E9", "#36343B"}, {"on_surface", "#1D1B20", "#E6E0E9"},
            {"on_surface_variant", "#49454F", "#CAC4D0"}, {"outline", "#79747E", "#938F99"},
            {"outline_variant", "#CAC4D0", "#49454F"}, {"error", "#B3261E", "#F2B8B5"},
    };

    final boolean dark;
    private final Context ctx;
    final float dp;

    M3(Context ctx) {
        this.ctx = ctx;
        dark = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        dp = ctx.getResources().getDisplayMetrics().density;
    }

    /** A colour role for the phone's current light/dark mode, e.g. c("primary"). */
    int c(String role) {
        return color(role, dark);
    }

    private int color(String role, boolean dark) {
        if (Build.VERSION.SDK_INT >= 34) {
            int id = ctx.getResources().getIdentifier("system_" + role + (dark ? "_dark" : "_light"), "color", "android");
            if (id != 0) return ctx.getColor(id);
        }
        for (String[] r : ROLES) if (r[0].equals(role)) return Color.parseColor(dark ? r[2] : r[1]);
        throw new IllegalArgumentException(role);
    }

    /** CSS custom properties --m3-<role> for both modes; m3.css maps Playtrail's own variables onto them. */
    String cssVars() {
        StringBuilder light = new StringBuilder(), night = new StringBuilder();
        for (String[] r : ROLES) {
            String name = "--m3-" + r[0].replace('_', '-');
            light.append(name).append(':').append(hex(color(r[0], false))).append(';');
            night.append(name).append(':').append(hex(color(r[0], true))).append(';');
        }
        return ":root{" + light + "}:root[data-theme=dark]{" + night + "}"
                + "@media (prefers-color-scheme:dark){:root:not([data-theme=light]){" + night + "}}";
    }

    private static String hex(int c) {
        return String.format("#%06X", c & 0xFFFFFF);
    }

    /** A rounded shape: fill, corner radius in dp, optional stroke. */
    GradientDrawable shape(int fill, float radiusDp, int stroke, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radiusDp * dp);
        if (strokeDp > 0) g.setStroke(Math.round(strokeDp * dp), stroke);
        return g;
    }

    int px(float dpValue) {
        return Math.round(dpValue * dp);
    }
}
