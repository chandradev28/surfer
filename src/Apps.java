package org.surfer.island;

import android.content.*;
import android.content.pm.*;
import android.os.Process;
import java.util.*;

final class Apps {
  static String key(String s) {
    return Commands.clean(s).replace(" ", "");
  }

  static boolean notes(String k) {
    return k.matches("note|notes|notepad|notebook|mynotes|mynote");
  }

  static Map<ComponentName, String> list(Context c) {
    Map<ComponentName, String> result = new LinkedHashMap<>();
    PackageManager pm = c.getPackageManager();
    for (ResolveInfo r :
        pm.queryIntentActivities(
            new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
      ComponentName cn = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
      result.put(cn, r.loadLabel(pm).toString());
    }
    try {
      for (LauncherActivityInfo app :
          c.getSystemService(LauncherApps.class).getActivityList(null, Process.myUserHandle()))
        result.put(app.getComponentName(), app.getLabel().toString());
    } catch (RuntimeException ignored) {
    }
    result.keySet().removeIf(x -> x.getPackageName().equals(c.getPackageName()));
    return result;
  }

  static ComponentName find(Context c, Map<ComponentName, String> all, String name) {
    String k = key(name);
    if (k.isEmpty()) return null;
    if (notes(k)) {
      String custom = c.getSharedPreferences("s", 0).getString("notes", "");
      if (!custom.isEmpty()) {
        ComponentName app = ComponentName.unflattenFromString(custom);
        if (all.containsKey(app)) return app;
        throw new IllegalStateException("Choose a Notes app in Surfer");
      }
    }
    int best = 0;
    ComponentName hit = null;
    boolean tie = false;
    for (Map.Entry<ComponentName, String> e : all.entrySet()) {
      String p = e.getKey().getPackageName(), l = key(e.getValue());
      int score = l.equals(k) || key(p).equals(k) ? 100 : 0;
      if (score == 0 && notes(k)) {
        if (p.matches("com\\.(oneplus|oplus|coloros|heytap)\\.notes?")) score = 95;
        else if (l.matches("notes?|notepad|oneplusnotes")) score = 90;
        else if (p.equals("com.google.android.keep")) score = 85;
        else if (l.endsWith("notes") || l.equals("simplenote")) score = 65;
      }
      if (score == 0
          && (("keep".equals(k) || "googlekeep".equals(k)) && p.equals("com.google.android.keep")
              || k.equals("youtube") && p.equals("com.google.android.youtube")
              || k.equals("whatsapp") && p.equals("com.whatsapp"))) score = 94;
      if (score == 0 && k.length() >= 3 && (l.startsWith(k) || l.endsWith(k))) score = 50;
      if (score > best) {
        hit = e.getKey();
        best = score;
        tie = false;
      } else if (score > 0 && score == best && !hit.getPackageName().equals(p)) tie = true;
    }
    if (tie) throw new IllegalStateException("Multiple matches • say the full app name");
    return hit;
  }
}
