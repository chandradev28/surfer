package org.surfer.island;

import android.accessibilityservice.*;
import android.os.*;
import android.view.accessibility.*;
import java.util.*;

class Target {
  String pkg, label, value;
  int window;
  boolean edit;

  Target(AccessibilityNodeInfo n, String l, String v) {
    pkg = "" + n.getPackageName();
    window = n.getWindowId();
    label = l;
    value = v;
    edit = v != null;
  }
}

public class Control extends AccessibilityService {
  static volatile Control current;

  protected void onServiceConnected() {
    current = this;
  }

  public void onInterrupt() {
    if (Session.active != null) Session.active.end();
  }

  public void onDestroy() {
    if (current == this) current = null;
    super.onDestroy();
  }

  public void onAccessibilityEvent(AccessibilityEvent e) {}

  static String clean(String s) {
    return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", "").trim();
  }

  static boolean unsafe(AccessibilityNodeInfo n) {
    String p = "" + n.getPackageName();
    return n.isPassword()
        || p.matches(
            "(?i).*(permissioncontroller|packageinstaller|systemui|bank|wallet|authenticator|password|keyguard|surfer.island).*");
  }

  AccessibilityNodeInfo find(String name, boolean edit, boolean scroll) {
    AccessibilityNodeInfo r = getRootInActiveWindow();
    if (r == null || unsafe(r)) return null;
    ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<>();
    q.add(r);
    int limit = 400;
    AccessibilityNodeInfo hit = null;
    while (!q.isEmpty() && limit-- > 0) {
      AccessibilityNodeInfo n = q.remove();
      if (unsafe(n)) continue;
      if (n.isEnabled() && n.isVisibleToUser()) {
        if (scroll && n.isScrollable()) return n;
        if (edit && n.isEditable() && n.isFocused() && !n.isPassword()) return n;
        if (!scroll
            && !edit
            && !name.isEmpty()
            && (name.equals(clean(Objects.toString(n.getText(), "")))
                || name.equals(clean(Objects.toString(n.getContentDescription(), ""))))) {
          AccessibilityNodeInfo a = n;
          for (int i = 0; i < 3 && a != null && !a.isClickable(); i++) a = a.getParent();
          if (a != null && a.isClickable() && !unsafe(a)) {
            if (hit != null && !hit.equals(a)) return null;
            hit = a;
          }
        }
      }
      for (int i = 0; i < n.getChildCount(); i++) {
        AccessibilityNodeInfo child = n.getChild(i);
        if (child != null) q.add(child);
      }
    }
    return hit;
  }

  boolean scroll(boolean down) {
    AccessibilityNodeInfo a = find("", false, true);
    return a != null && a.performAction(down ? 4096 : 8192);
  }

  boolean apply(Target t, AccessibilityNodeInfo old) {
    AccessibilityNodeInfo n = find(t.label, t.edit, false);
    if (n == null
        || !n.equals(old)
        || !t.pkg.equals("" + n.getPackageName())
        || t.window != n.getWindowId()
        || !n.refresh()
        || unsafe(n)) return false;
    if (!t.edit) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    if (!n.isEditable()
        || !n.isFocused()
        || (n.getText() != null && n.getText().length() > 0 && !n.isShowingHintText()))
      return false;
    Bundle b = new Bundle();
    b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, t.value);
    return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
  }
}
