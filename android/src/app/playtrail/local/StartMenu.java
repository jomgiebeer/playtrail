package app.playtrail.local;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.StateListDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Arrays;
import java.util.Locale;

/** First-run menu in Material 3: run the server on this phone, use your own server (NAS), or look at the demo. */
final class StartMenu {
    static final String LOCAL = "local", REMOTE = "remote", DEMO = "demo";

    private final Activity a;
    private final M3 m;
    private final SharedPreferences prefs;
    private final Runnable done;
    private final LinearLayout[] cards = new LinearLayout[3];
    private final View[] extras = new View[3];
    private int sel;
    private EditText pw, url, nasUser, nasPw, cfId, cfSecret;
    private Switch lan;

    StartMenu(Activity a, M3 m, Runnable done) {
        this.a = a;
        this.m = m;
        this.done = done;
        prefs = MediaListener.prefs(a);
    }

    View build() {
        String mode = prefs.getString("mode", LOCAL);
        sel = REMOTE.equals(mode) ? 1 : DEMO.equals(mode) ? 2 : 0;

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(m.px(24), m.px(40), m.px(24), m.px(24));

        ImageView logo = new ImageView(a);
        logo.setImageResource(a.getApplicationInfo().icon); // no generated R class in this Gradle-free build
        col.addView(logo, new LinearLayout.LayoutParams(m.px(56), m.px(56)));
        col.addView(text("Welkom bij Playtrail", 32, m.c("on_surface"), false), margins(0, 24, 0, 8));
        col.addView(text("Kies hoe je Playtrail wilt gebruiken. Je kunt dit later wijzigen: houd het app-icoon ingedrukt en kies Startmenu.",
                16, m.c("on_surface_variant"), false), margins(0, 0, 0, 24));

        // 1: server on this phone
        LinearLayout localExtra = column();
        pw = field(prefs.getString("password", null) == null ? "Wachtwoord (minimaal 8 tekens)" : "Nieuw wachtwoord (leeg = houden)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        localExtra.addView(pw, margins(0, 16, 0, 0));
        lan = new Switch(a);
        lan.setText("Bereikbaar in thuisnetwerk");
        lan.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        lan.setTextColor(m.c("on_surface"));
        lan.setChecked(prefs.getBoolean("lan", false));
        lan.setThumbTintList(stateColors(m.c("on_primary"), m.c("outline")));
        lan.setTrackTintList(stateColors(m.c("primary"), m.c("outline_variant")));
        localExtra.addView(lan, margins(0, 16, 0, 0));
        localExtra.addView(text("Andere apparaten openen dan http://<ip-van-telefoon>:" + ServerService.PORT
                + ". Zet dit alleen aan op je eigen wifi.", 13, m.c("on_surface_variant"), false), margins(0, 4, 0, 0));
        if (android.os.Build.VERSION.SDK_INT >= 33) localExtra.addView(textButton("Tegel toevoegen aan Snelle instellingen", v -> addTile()), margins(0, 8, 0, 0));
        col.addView(card(0, "Op deze telefoon", "De server draait op je telefoon, geen NAS nodig. Spotify en andere muziek-apps luisteren vanzelf mee.", localExtra));

        // 2: own server
        LinearLayout remoteExtra = column();
        url = field("Adres, bijv. http://192.168.1.10:4110", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setText(prefs.getString("url", ""));
        remoteExtra.addView(url, margins(0, 16, 0, 0));
        boolean linked = MediaListener.target(a) != null && REMOTE.equals(MediaListener.mode(a));
        nasUser = field("Gebruikersnaam op je NAS (leeg = hoofdgebruiker)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        nasUser.setText(prefs.getString("nas_user", ""));
        remoteExtra.addView(nasUser, margins(0, 12, 0, 0));
        nasPw = field(linked ? "Telefoon is gekoppeld (wachtwoord = opnieuw koppelen)" : "Wachtwoord van je NAS (optioneel)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        remoteExtra.addView(nasPw, margins(0, 12, 0, 0));
        // only for a server behind Cloudflare Access: a login page there would stop the app
        cfId = field("Cloudflare Access Client ID (optioneel)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        cfId.setText(prefs.getString("cf_id", ""));
        remoteExtra.addView(cfId, margins(0, 12, 0, 0));
        cfSecret = field(prefs.getString("cf_secret", "").isEmpty() ? "Client Secret (optioneel)" : "Client Secret is ingesteld (leeg = houden)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        remoteExtra.addView(cfSecret, margins(0, 12, 0, 0));
        remoteExtra.addView(text("Met het wachtwoord wordt je telefoon een bron: wat je in Spotify en andere muziek-apps afspeelt, komt op je NAS. "
                + "De app maakt daar een API-sleutel \"" + MediaListener.NAS_KEY_LABEL + "\" aan; het wachtwoord zelf wordt niet bewaard.",
                13, m.c("on_surface_variant"), false), margins(0, 4, 0, 0));
        col.addView(card(1, "Mijn eigen server", "Je draait Playtrail al op een NAS of server. De app opent die.", remoteExtra), margins(0, 12, 0, 0));

        // 3: demo
        col.addView(card(2, "Demo bekijken", "Rondkijken met een verzonnen luistergeschiedenis. Er wordt niets opgeslagen.", null), margins(0, 12, 0, 0));

        Button go = new Button(a);
        go.setText("Doorgaan");
        go.setAllCaps(false);
        go.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        go.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        go.setTextColor(m.c("on_primary"));
        go.setBackground(m.shape(m.c("primary"), 20, 0, 0));
        go.setStateListAnimator(null);
        go.setOnClickListener(v -> save());
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.px(48));
        gp.topMargin = m.px(28);
        col.addView(go, gp);

        if (!DEMO.equals(mode)) col.addView(listening(), margins(0, 32, 0, 0));

        select(sel);
        ScrollView sv = new ScrollView(a);
        sv.setBackgroundColor(m.c("surface"));
        sv.setFillViewport(true);
        sv.addView(col);
        return sv;
    }

    private View card(int i, String title, String body, View extra) {
        LinearLayout c = column();
        c.setPadding(m.px(16), m.px(16), m.px(16), m.px(16));
        c.addView(text(title, 18, m.c("on_surface"), true));
        c.addView(text(body, 14, m.c("on_surface_variant"), false), margins(0, 4, 0, 0));
        if (extra != null) c.addView(extra);
        c.setClickable(true);
        c.setFocusable(true);
        c.setOnClickListener(v -> select(i));
        cards[i] = c;
        extras[i] = extra;
        return c;
    }

    private void select(int i) {
        sel = i;
        for (int k = 0; k < cards.length; k++) {
            boolean on = k == i;
            // selected: tonal fill and a primary outline, like an M3 selected card
            cards[k].setBackground(on ? m.shape(m.c("secondary_container"), 12, m.c("primary"), 2)
                    : m.shape(m.c("surface_container_low"), 12, m.c("outline_variant"), 1));
            if (extras[k] != null) extras[k].setVisibility(on ? View.VISIBLE : View.GONE);
        }
    }

    private void save() {
        SharedPreferences.Editor e = prefs.edit();
        if (sel == 0) {
            String p = pw.getText().toString();
            boolean have = prefs.getString("password", null) != null;
            if (!(p.isEmpty() && have)) {
                String err = passwordProblem(p);
                if (err != null) {
                    pw.setError(err);
                    return;
                }
                e.putString("password", p);
            }
            e.putString("mode", LOCAL).putBoolean("lan", lan.isChecked());
        } else if (sel == 1) {
            String u = url.getText().toString().trim();
            if (!u.matches("(?i)https?://.*")) u = "http://" + u;
            if (!u.matches("(?i)https?://[^/\\s]+.*")) {
                url.setError("Vul een adres in");
                return;
            }
            if (!u.endsWith("/")) u += "/";
            String id = cfId.getText().toString().trim(), secret = cfSecret.getText().toString().trim();
            if (secret.isEmpty()) secret = prefs.getString("cf_secret", "");
            if (id.isEmpty()) secret = ""; // no ID: no service token at all
            if (!id.isEmpty() && secret.isEmpty()) {
                cfSecret.setError("Vul ook het Client Secret in");
                return;
            }
            prefs.edit().putString("cf_id", id).putString("cf_secret", secret).apply();
            String nas = nasPw.getText().toString();
            if (!nas.isEmpty()) {
                String user = nasUser.getText().toString().trim();
                prefs.edit().putString("nas_user", user).apply();
                linkNas(u, user, nas, MediaListener.cfHeaders(id, secret)); // saves and continues once the key is made
                return;
            }
            e.putString("mode", REMOTE).putString("url", u);
        } else {
            e.putString("mode", DEMO);
        }
        e.apply();
        finish();
    }

    private void finish() {
        a.stopService(new Intent(a, ServerService.class)); // restarted with the new settings, or not at all
        done.run();
    }

    /** Makes the API key on your own server, so this phone becomes a source there; then asks for notification access. */
    private void linkNas(String u, String user, String password, java.util.Map<String, String> cf) {
        Toast.makeText(a, "Koppelen met je server…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                String tok = MediaListener.makeToken(u.replaceAll("/+$", ""), user, password, MediaListener.NAS_KEY_LABEL, cf);
                prefs.edit().putString("mode", REMOTE).putString("url", u).putString("nas_token", tok).putString("nas_token_url", u).commit();
                a.runOnUiThread(() -> {
                    ComponentName cn = new ComponentName(a, MediaListener.class);
                    if (!a.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(cn)) {
                        Toast.makeText(a, "Zet Playtrail aan om mee te luisteren", Toast.LENGTH_LONG).show();
                        a.startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, cn.flattenToString()));
                    } else {
                        Toast.makeText(a, "Gekoppeld: je telefoon is nu een bron voor je NAS", Toast.LENGTH_LONG).show();
                    }
                    finish();
                });
            } catch (Exception ex) {
                a.runOnUiThread(() -> nasPw.setError("Koppelen mislukt: " + ex.getMessage()));
            }
        }).start();
    }

    /** Asks Android to put the "Thuisnetwerk" tile in Quick Settings (Android 13+ shows its own yes/no dialog). */
    private void addTile() {
        android.app.StatusBarManager sb = a.getSystemService(android.app.StatusBarManager.class);
        int icon = a.getResources().getIdentifier("ic_lan", "drawable", a.getPackageName());
        sb.requestAddTileService(new android.content.ComponentName(a, LanTile.class), "Thuisnetwerk",
                android.graphics.drawable.Icon.createWithResource(a, icon), a.getMainExecutor(), result -> {
                    if (result == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)
                        android.widget.Toast.makeText(a, "De tegel staat al in Snelle instellingen", android.widget.Toast.LENGTH_SHORT).show();
                });
    }

    /** Status, battery and which apps count: these take effect right away, without Doorgaan. */
    private View listening() {
        LinearLayout c = column();
        c.setPadding(m.px(16), m.px(16), m.px(16), m.px(8));
        c.setBackground(m.shape(m.c("surface_container"), 16, m.c("outline_variant"), 1));
        c.addView(text("Meeluisteren", 22, m.c("on_surface"), false));
        c.addView(text(MediaListener.status(a), 14, m.c(a.getSharedPreferences("cfg", 0).contains("st_err") ? "error" : "on_surface_variant"), false), margins(0, 8, 0, 0));
        if (!batteryOk(a)) {
            c.addView(text("Android kan het meeluisteren stilleggen als je de app een paar dagen niet opent.", 14, m.c("on_surface_variant"), false), margins(0, 12, 0, 0));
            c.addView(textButton("Batterijbeheer uitzetten voor Playtrail", v -> askBattery(a)));
        }
        c.addView(text("Deze apps tellen mee:", 14, m.c("on_surface_variant"), false), margins(0, 12, 0, 0));
        for (String app : new java.util.TreeSet<>(MediaListener.APPS.values())) {
            Switch s = new Switch(a);
            s.setText(app);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            s.setTextColor(m.c("on_surface"));
            s.setThumbTintList(stateColors(m.c("on_primary"), m.c("outline")));
            s.setTrackTintList(stateColors(m.c("primary"), m.c("outline_variant")));
            s.setMinHeight(m.px(48));
            s.setChecked(MediaListener.appOn(a, app));
            s.setOnCheckedChangeListener((b, on) -> {
                java.util.Set<String> off = new java.util.HashSet<>(prefs.getStringSet("apps_off", java.util.Collections.emptySet()));
                if (on) off.remove(app);
                else off.add(app);
                prefs.edit().putStringSet("apps_off", off).apply();
            });
            c.addView(s);
        }
        return c;
    }

    static boolean batteryOk(android.content.Context c) {
        return c.getSystemService(android.os.PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName());
    }

    /** Android's own yes/no dialog; the user decides. */
    static void askBattery(android.app.Activity a) {
        try {
            a.startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + a.getPackageName())));
        } catch (Exception e) {
            a.startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    private View textButton(String label, View.OnClickListener click) {
        TextView b = text(label, 14, m.c("primary"), true);
        b.setPadding(0, m.px(12), 0, m.px(12));
        b.setOnClickListener(click);
        return b;
    }

    /** Same rules as isWeakPassword in internal/server/config.go: the server refuses to start otherwise. */
    static String passwordProblem(String p) {
        if (p.length() < 8) return "Minimaal 8 tekens";
        if (Arrays.asList("change-this-password", "changeme", "password", "wachtwoord", "12345678", "123456789",
                "admin123", "qwerty123").contains(p.trim().toLowerCase(Locale.ROOT))) return "Te makkelijk wachtwoord, kies een ander";
        return null;
    }

    private EditText field(String hint, int type) {
        EditText f = new EditText(a);
        f.setHint(hint);
        f.setSingleLine(true); // before setInputType: it would reset a password field to visible text
        f.setInputType(type);
        f.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        f.setTextColor(m.c("on_surface"));
        f.setHintTextColor(m.c("on_surface_variant"));
        f.setPadding(m.px(16), 0, m.px(16), 0);
        f.setMinHeight(m.px(56));
        // M3 outlined text field: 1dp outline, 2dp primary while focused
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused}, m.shape(0, 4, m.c("primary"), 2));
        bg.addState(new int[]{}, m.shape(0, 4, m.c("outline"), 1));
        f.setBackground(bg);
        return f;
    }

    private TextView text(String s, float sp, int color, boolean medium) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        if (medium) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setGravity(Gravity.START);
        return t;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout.LayoutParams margins(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(m.px(l), m.px(t), m.px(r), m.px(b));
        return p;
    }

    private static ColorStateList stateColors(int on, int off) {
        return new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{on, off});
    }
}
