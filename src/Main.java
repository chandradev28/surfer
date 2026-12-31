package org.surfer.island;

import static org.surfer.island.Art.*;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.drawable.*;
import android.media.projection.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public class Main extends Activity {
  LinearLayout body;
  boolean live;
  SharedPreferences prefs;

  int d(int n) {
    return dp(this, n);
  }

  TextView txt(String t, int n, int color, boolean bold) {
    return label(this, t, n, color, bold);
  }

  void add(View v, int h, int gap) {
    LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(-1, h < 0 ? h : d(h));
    a.topMargin = d(gap);
    body.addView(v, a);
  }

  void half(LinearLayout v, View child) {
    v.addView(child, new LinearLayout.LayoutParams(0, -1, 1));
  }

  LinearLayout line() {
    LinearLayout v = new LinearLayout(this);
    v.setGravity(16);
    return v;
  }

  boolean mic() {
    return checkSelfPermission("android.permission.RECORD_AUDIO") == 0;
  }

  void access() {
    new AlertDialog.Builder(this)
        .setTitle("Control other apps")
        .setMessage(
            "Surfer can read visible controls, tap, scroll and enter drafts. Enable Surfer controls"
                + " in Accessibility if you want those commands. While idle Surfer ignores screen"
                + " events. On sideloaded installs Android may restrict this setting. Enable it"
                + " only if you trust this build.")
        .setPositiveButton(
            "Open settings",
            (a, b) -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
        .setNegativeButton("Cancel", null)
        .show();
  }

  boolean notifications() {
    return Build.VERSION.SDK_INT < 33
        || checkSelfPermission("android.permission.POST_NOTIFICATIONS") == 0;
  }

  void notifyAccess() {
    if (!notifications() && !prefs.getBoolean("asked", false)) {
      prefs.edit().putBoolean("asked", true).apply();
      requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 3);
    } else
      startActivity(
          new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
              .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
  }

  void picker(java.util.Map<ComponentName, String> apps, boolean notes) {
    java.util.ArrayList<ComponentName> keys = new java.util.ArrayList<>(apps.keySet());
    keys.sort((a, b) -> apps.get(a).compareToIgnoreCase(apps.get(b)));
    java.util.ArrayList<String> names = new java.util.ArrayList<>();
    if (notes) names.add("Automatic");
    for (ComponentName k : keys) names.add(apps.get(k) + "\n" + k.getPackageName());
    new AlertDialog.Builder(this)
        .setTitle(notes ? "Use for “Open Notes”" : "Say “Open” and the app name")
        .setItems(
            names.toArray(new String[0]),
            (dialog, index) -> {
              if (notes) {
                prefs
                    .edit()
                    .putString("notes", index == 0 ? "" : keys.get(index - 1).flattenToString())
                    .apply();
                render();
              } else toast("Say “Open " + apps.get(keys.get(index)) + "”");
            })
        .setNegativeButton("Close", null)
        .show();
  }

  void row(String name, String action, boolean enabled, Runnable r) {
    LinearLayout v = line();
    v.setPadding(d(16), 0, d(16), 0);
    v.setBackground(box(this, card, 16, 0xff1b2a3a));
    half(v, txt(name, 15, white, true));
    v.addView(
        txt(enabled ? "✓  " + action : action + "   ›", 14, enabled ? mint : 0xffacc5ff, true));
    v.setOnClickListener(x -> r.run());
    add(v, 54, 7);
  }

  public void onCreate(Bundle state) {
    super.onCreate(state);
    prefs = getSharedPreferences("s", 0);
    live = prefs.getBoolean("live", false);
  }

  protected void onResume() {
    super.onResume();
    render();
    String err = prefs.getString("error", "");
    if (!err.isEmpty()) {
      prefs.edit().remove("error").apply();
      new AlertDialog.Builder(this)
          .setTitle("Session ended")
          .setMessage(err)
          .setPositiveButton("OK", null)
          .show();
    }
  }

  void render() {
    ScrollView sc = new ScrollView(this);
    sc.setBackgroundColor(bg);
    body = new LinearLayout(this);
    body.setOrientation(1);
    sc.setOnApplyWindowInsetsListener(
        (v, i) -> {
          v.setPadding(0, i.getSystemWindowInsetTop(), 0, i.getSystemWindowInsetBottom());
          return i;
        });
    body.setPadding(d(22), d(16), d(22), d(24));
    sc.addView(body);
    setContentView(sc);
    LinearLayout top = line();
    ImageView logo = new ImageView(this);
    logo.setImageResource(getApplicationInfo().icon);
    top.addView(logo, d(42), d(42));
    half(top, txt("  Surfer", 26, white, true));
    TextView help = txt("  Guide   ↗  ", 14, dim, true);
    help.setOnClickListener(v -> guide());
    top.addView(help, -2, -1);
    add(top, 48, 0);
    add(new Art(this, false), 135, 6);
    boolean active = Session.active != null;
    TextView title = txt(active ? "Voice control active" : "Your phone, by voice", 26, white, true);
    title.setGravity(17);
    add(title, -2, 2);
    TextView desc =
        txt(
            active
                ? "Say “Stop” or use the notification to end."
                : live
                    ? "Direct commands plus Gemini screen help."
                    : "English commands run offline with TinyASR.",
            14,
            dim,
            false);
    desc.setGravity(17);
    add(desc, -2, 7);
    LinearLayout tabs = line();
    tabs.setPadding(d(4), d(4), d(4), d(4));
    tabs.setBackground(box(this, card, 26, 0xff243449));
    for (int i = 0; i < 2; i++) {
      boolean choice = i == 1, sel = choice == live;
      TextView t = txt(choice ? "✦  Gemini Live" : "◉  On device", 15, sel ? white : dim, true);
      t.setGravity(17);
      if (sel) t.setBackground(box(this, 0xff274057, 25, 0xff395770));
      t.setOnClickListener(
          v -> {
            if (active) {
              toast("End this session to switch modes");
              return;
            }
            live = choice;
            prefs.edit().putBoolean("live", live).apply();
            render();
          });
      half(tabs, t);
    }
    add(tabs, 54, 22);
    boolean key = !Keys.read(this).isEmpty();
    TextView start =
        txt(
            active
                ? "■    End session"
                : !mic()
                    ? "Allow microphone"
                    : Control.current == null
                        ? "Connect phone controls"
                        : live && !key
                            ? "Add Gemini key"
                            : "Start " + (live ? "live session" : "voice control") + "     →",
            17,
            bg,
            true);
    start.setGravity(17);
    GradientDrawable g =
        new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            active ? new int[] {0xffffacaa, 0xffffd2bc} : new int[] {mint, 0xff85dbff});
    g.setCornerRadius(d(30));
    start.setBackground(g);
    add(start, 58, 14);
    start.setOnClickListener(
        v -> {
          if (Session.active != null) {
            Session.active.end();
            render();
            return;
          }
          if (!mic()) {
            requestPermissions(new String[] {"android.permission.RECORD_AUDIO"}, 2);
            return;
          }
          if (Control.current == null) {
            access();
            return;
          }
          if (!notifications() && !prefs.getBoolean("asked", false)) {
            notifyAccess();
            return;
          }
          if (live && !key) {
            keys();
            return;
          }
          if (live)
            new AlertDialog.Builder(this)
                .setTitle("Share with Gemini Live?")
                .setMessage(
                    "Google receives about one screen frame per second, spoken requests that need"
                        + " Gemini as text, and visible control labels across apps during tasks."
                        + " Your mic audio stays on this device. API usage may cost money. Avoid"
                        + " sensitive content. Android will ask what to share. Choose the entire"
                        + " screen for cross-app tasks. End from the notification or say Stop.")
                .setPositiveButton(
                    "Continue",
                    (x, y) ->
                        startActivityForResult(
                            getSystemService(MediaProjectionManager.class)
                                .createScreenCaptureIntent(),
                            7))
                .setNegativeButton("Cancel", null)
                .show();
          else launch(null);
        });
    TextView section = txt("SESSION SETTINGS", 11, dim, true);
    section.setLetterSpacing(.16f);
    add(section, 22, 20);
    row(
        "Phone controls",
        Control.current != null ? "Ready" : "Enable",
        Control.current != null,
        this::access);
    if (live) row("Gemini API key", key ? "Manage" : "Set up", key, this::keys);
    java.util.Map<ComponentName, String> apps = Apps.list(this);
    String choice = apps.get(ComponentName.unflattenFromString(prefs.getString("notes", "")));
    row("Notes app", choice == null ? "Automatic" : choice, false, () -> picker(apps, true));
    row("Detected apps", String.valueOf(apps.size()), false, () -> picker(apps, false));
    row(
        "Notifications",
        notifications() ? "Allowed" : "Allow",
        notifications(),
        this::notifyAccess);
    row(
        "Microphone",
        mic() ? "Allowed" : "Allow",
        mic(),
        () ->
            startActivity(
                new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()))));
    TextView tip =
        txt(
            live
                ? "Try “Explain this screen” or “Scroll down.”"
                : "Try “Open Notes”, “Tap New note” or “Type buy milk”.",
            14,
            dim,
            false);
    tip.setGravity(17);
    add(tip, -2, 19);
  }

  public void onRequestPermissionsResult(int r, String[] p, int[] results) {
    super.onRequestPermissionsResult(r, p, results);
    render();
  }

  protected void onActivityResult(int r, int code, Intent data) {
    super.onActivityResult(r, code, data);
    if (r == 7 && code == RESULT_OK && data != null) launch(data);
  }

  void launch(Intent data) {
    Intent i = new Intent(this, Session.class);
    if (data != null) i.putExtra("share", data);
    startForegroundService(i);
    body.postDelayed(
        () -> {
          if (Session.active != null) moveTaskToBack(true);
          else render();
        },
        450);
  }

  void toast(String m) {
    Toast.makeText(this, m, Toast.LENGTH_SHORT).show();
  }

  void guide() {
    new AlertDialog.Builder(this)
        .setTitle("Using Surfer")
        .setMessage(
            "Say “Open Notes”, “Tap new note”, then “Type buy milk”. Or try “Take a note buy milk”."
                + " Pick your Notes app in Settings here first. Check the result before leaving the"
                + " editor.\n\n"
                + "In either mode say “Tap Search”, “Scroll down”, “Swipe left”, “Go back”, “Go"
                + " home”, “Recent apps” or chain steps with “and then”. Type appends to a focused"
                + " field. Direct commands act immediately.\n\n"
                + "Gemini can use your screen for other requests. Check the notification and say"
                + " “Confirm” or “Cancel” for suggested taps and drafts. Do sensitive actions"
                + " manually. Pause stops the mic only. Say “Stop” to end everything.\n\n"
                + "Surfer 0.2  •  TinyASR  •  Inspired by BUADive")
        .setPositiveButton("Done", null)
        .show();
  }

  void keys() {
    LinearLayout p = new LinearLayout(this);
    p.setOrientation(1);
    p.setPadding(d(22), 0, d(22), 0);
    EditText k = new EditText(this);
    k.setHint("Paste your own key");
    k.setInputType(129);
    k.setSingleLine();
    p.addView(k);
    EditText m = new EditText(this);
    m.setHint("Live model ID");
    m.setSingleLine();
    m.setText(prefs.getString("model", "gemini-live-1"));
    p.addView(m);
    TextView link = txt("Get a key in AI Studio  ↗", 15, mint, true);
    p.addView(link, -1, d(50));
    link.setOnClickListener(
        v ->
            startActivity(
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))));
    AlertDialog a =
        new AlertDialog.Builder(this)
            .setTitle("Gemini Live")
            .setMessage(
                "Stored encrypted on this phone. Leave the key blank to keep the current one. Use a"
                    + " model supporting BidiGenerateContent.")
            .setView(p)
            .setPositiveButton(
                "Save",
                (b, j) -> {
                  try {
                    String s = k.getText().toString().trim();
                    if (!s.isEmpty()) Keys.save(this, s);
                    String model = m.getText().toString().trim();
                    if (model.matches("[A-Za-z0-9._-]+"))
                      prefs.edit().putString("model", model).apply();
                    render();
                  } catch (Exception e) {
                    toast("Could not store key");
                  }
                })
            .setNeutralButton(
                "Forget key",
                (b, j) -> {
                  prefs.edit().remove("token").apply();
                  render();
                })
            .setNegativeButton("Cancel", null)
            .create();
    a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    a.show();
  }
}
