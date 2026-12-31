package org.surfer.island;

import static android.view.accessibility.AccessibilityNodeInfo.*;
import static org.surfer.island.Commands.clean;

import android.accessibilityservice.*;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.accessibility.*;
import java.util.*;
import java.util.function.*;

public class Control extends AccessibilityService {
  static volatile Control current;
  long scrollEvent;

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

  public boolean onUnbind(Intent intent) {
    if (current == this) current = null;
    return super.onUnbind(intent);
  }

  public void onAccessibilityEvent(AccessibilityEvent e) {
    if (e.getEventType() == AccessibilityEvent.TYPE_VIEW_SCROLLED) scrollEvent++;
  }

  static boolean unsafe(AccessibilityNodeInfo n) {
    return n == null
        || n.isPassword()
        || String.valueOf(n.getPackageName())
            .matches(
                "(?i).*(permissioncontroller|packageinstaller|systemui|bank|wallet|authenticator|password|keyguard|surfer\\.island).*");
  }

  static final String restricted =
      ".*\\b(send|post|pay|buy|purchase|confirm|delete|remove|allow|install|transfer|approve|submit|order|share|call|grant|erase|reset|uninstall|subscribe|publish|password|otp|pin|passcode|verification"
          + " code|credit card|cvv|sign in|log in|accept|authorize)\\b.*";

  static Rect bounds(AccessibilityNodeInfo n) {
    Rect r = new Rect();
    n.getBoundsInScreen(r);
    return r;
  }

  static String str(CharSequence s) {
    return Objects.toString(s, "");
  }

  static List<String> labels(AccessibilityNodeInfo n) {
    String id =
        str(n.getViewIdResourceName())
            .replaceFirst("^.*/", "")
            .replaceAll("([a-z])([A-Z])", "$1 $2");
    String desc = str(n.getContentDescription());
    return Arrays.asList(
        desc.equals("+") ? "plus" : desc,
        n.isEditable() ? "" : str(n.getText()),
        str(n.getHintText()),
        id);
  }

  static boolean risky(AccessibilityNodeInfo n) {
    if (unsafe(n)) return true;
    for (String l : labels(n)) if (clean(l).matches(restricted)) return true;
    return false;
  }

  static List<AccessibilityNodeInfo> nodes(AccessibilityNodeInfo root) {
    ArrayList<AccessibilityNodeInfo> out = new ArrayList<>();
    if (unsafe(root)) return out;
    ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<>();
    q.add(root);
    int count = 0;
    while (!q.isEmpty() && count++ < 750) {
      AccessibilityNodeInfo n = q.remove();
      if (unsafe(n)) continue;
      if (n.isEnabled() && n.isVisibleToUser() && !bounds(n).isEmpty()) out.add(n);
      for (int i = 0; i < n.getChildCount() && count + q.size() < 750; i++) {
        AccessibilityNodeInfo child = n.getChild(i);
        if (child != null) q.add(child);
      }
    }
    return out;
  }

  String inspect() {
    AccessibilityNodeInfo root = getRootInActiveWindow();
    if (unsafe(root)) return "Unavailable";
    StringBuilder b = new StringBuilder(str(root.getPackageName()));
    for (AccessibilityNodeInfo n : nodes(root)) {
      if (risky(n)) continue;
      for (String label : labels(n)) {
        if (!label.trim().isEmpty() && label.length() < 60) {
          b.append(n.isEditable() ? n.isFocused() ? " | focused field " : " | field " : " | ")
              .append(label);
          break;
        }
      }
      if (b.length() > 1100) break;
    }
    return b.toString();
  }

  static int rank(String name, String raw, boolean create) {
    String l = raw.equals("+") ? "plus" : clean(raw);
    if (l.isEmpty() || name.isEmpty()) return 0;
    if (l.equals(name)) return 100;
    if (l.replace(" ", "").equals(name.replace(" ", ""))) return 96;
    if (create || name.matches("plus|add|new note|create note|add note")) {
      if (l.matches(
              "(?:(?:create|add|compose|take|write|make) (?:a )?)?(?:new )?(?:text )?note(?:"
                  + " button)?")
          && !l.equals("note")) return 93;
      if (l.matches(
          "plus|new|create|add|compose|text|text note|fab|add button|btn add|fab add|create text"
              + " note|new text note")) return 80;
    }
    if (l.startsWith(name + " ") || l.endsWith(" " + name)) return 75;
    if (name.length() > 2 && (" " + l + " ").contains(" " + name + " ")) return 60;
    return 0;
  }

  static AccessibilityNodeInfo target(List<AccessibilityNodeInfo> list, Commands cmd) {
    boolean edit = cmd.op.matches("draft|body");
    AccessibilityNodeInfo hit = null;
    boolean tie = false;
    int best = 0;
    for (AccessibilityNodeInfo n : list) {
      int score = 0;
      AccessibilityNodeInfo a = n;
      if (edit) {
        if (!n.isEditable()) continue;
        String hint = clean(String.join(" ", labels(n)));
        boolean body =
            hint.matches(".*\\b(note|body|content|description|detail|details|write|message)\\b.*")
                && !hint.contains("title");
        score = cmd.op.equals("body") && body ? 150 : n.isFocused() ? 120 : body ? 90 : 50;
      } else {
        for (String l : labels(n))
          score = Math.max(score, rank(clean(cmd.arg), l, cmd.op.equals("new")));
        if (score == 0) continue;
        if (risky(n)) continue;
        for (int d = 0; d < 6 && a != null && !a.isClickable() && !a.isEditable(); d++)
          a = a.getParent();
        if (a == null || (!a.isClickable() && !a.isEditable())) {
          a = n;
          score -= 20;
        }
      }
      if (score > best) {
        best = score;
        hit = a;
        tie = false;
      } else if (score == best && !a.equals(hit)) tie = true;
    }
    if (tie) throw new IllegalStateException("Multiple matches • use a more specific label");
    return hit;
  }

  static String value(AccessibilityNodeInfo n) {
    return n.isShowingHintText() ? "" : str(n.getText());
  }

  boolean unlocked() {
    return current == this && !getSystemService(KeyguardManager.class).isDeviceLocked();
  }

  String foreground() {
    AccessibilityNodeInfo r = getRootInActiveWindow();
    return r == null ? "" : str(r.getPackageName());
  }

  final Handler main = new Handler(Looper.getMainLooper());

  void act(Commands cmd, BooleanSupplier valid, Consumer<String> reply) {
    if (!valid.getAsBoolean()) return;
    try {
      if (!unlocked()) {
        reply.accept("Unlock phone or reconnect Accessibility");
        return;
      }
      String op = cmd.op;
      if (op.equals("open")) {
        Intent intent;
        if (clean(cmd.arg).matches("(?:phone |system |android )?settings?"))
          intent = new Intent(android.provider.Settings.ACTION_SETTINGS);
        else {
          ComponentName app = Apps.find(this, Apps.list(this), cmd.arg);
          if (app == null) {
            reply.accept("App not found • check Detected apps in Surfer");
            return;
          }
          intent = Intent.makeMainActivity(app);
        }
        ComponentName cn = intent.resolveActivity(getPackageManager());
        if (cn == null) cn = intent.getComponent();
        String pkg = cn == null ? "com.android.settings" : cn.getPackageName();
        startActivity(
            intent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        waitForApp(pkg, valid, reply, 15);
        return;
      }
      if (op.matches("home|back|recents")) {
        boolean ok =
            performGlobalAction(
                op.equals("home")
                    ? GLOBAL_ACTION_HOME
                    : op.equals("back") ? GLOBAL_ACTION_BACK : GLOBAL_ACTION_RECENTS);
        reply.accept(ok ? "OK • " + op : "Navigation blocked");
        return;
      }
      String pkg = foreground();
      runAction(cmd, pkg, valid, reply, 5);
    } catch (RuntimeException e) {
      reply.accept(
          e instanceof IllegalStateException
              ? Objects.toString(e.getMessage(), "Unavailable")
              : "Android blocked this action");
    }
  }

  void waitForApp(String pkg, BooleanSupplier valid, Consumer<String> reply, int tries) {
    main.postDelayed(
        () -> {
          if (!valid.getAsBoolean()) return;
          if (unlocked() && pkg.equals(foreground())) reply.accept("OK • opened " + pkg);
          else if (tries > 0) waitForApp(pkg, valid, reply, tries - 1);
          else reply.accept("Could not verify launch • " + pkg);
        },
        200);
  }

  void runAction(
      Commands cmd, String pkg, BooleanSupplier valid, Consumer<String> reply, int tries) {
    if (!valid.getAsBoolean()) return;
    try {
      AccessibilityNodeInfo r = getRootInActiveWindow();
      if (!unlocked() || unsafe(r) || !pkg.equals(str(r.getPackageName()))) {
        reply.accept("Screen unavailable, protected or changed");
        return;
      }
      List<AccessibilityNodeInfo> list = nodes(r);
      String op = cmd.op;
      if (op.matches("up|down|left|right")) {
        scroll(op, r, list, reply);
        return;
      }
      if (!op.matches("tap|draft|body|new") || cmd.arg.trim().isEmpty()) {
        reply.accept("Missing action or target");
        return;
      }
      boolean edit = op.matches("draft|body");
      AccessibilityNodeInfo a = target(list, cmd);
      if (a == null) {
        // Google Keep may open its format chooser before it exposes the note editor.
        if (op.equals("body")
            && tries == 3
            && pkg.equals("com.google.android.keep")
            && list.stream().noneMatch(AccessibilityNodeInfo::isEditable)) {
          AccessibilityNodeInfo text = target(list, new Commands("tap", "text"));
          if (text != null
              && !risky(text)
              && labels(text).stream().anyMatch(v -> clean(v).equals("text"))
              && text.refresh()
              && text.performAction(ACTION_CLICK)) {
            main.postDelayed(() -> runAction(cmd, pkg, valid, reply, 2), 500);
            return;
          }
        }
        if (tries > 0) main.postDelayed(() -> runAction(cmd, pkg, valid, reply, tries - 1), 240);
        else reply.accept(edit ? "Tap an editable field first" : "No visible match • " + cmd.arg);
        return;
      }
      if (!a.refresh()
          || !a.isVisibleToUser()
          || !a.isEnabled()
          || risky(a)
          || (!edit && clean(cmd.arg).matches(restricted))
          || a.getWindowId() != r.getWindowId()
          || !pkg.equals(foreground())) {
        reply.accept("Complete this action manually");
        return;
      }
      if (edit) {
        String before = value(a);
        if (cmd.arg.length() > 2000
            || before.length() > 16000
            || (!before.isEmpty() && (!a.isFocused() || op.equals("body")))) {
          reply.accept("Focus the field first or start an empty note");
          return;
        }
        if (!a.isFocused()) a.performAction(ACTION_FOCUS);
        if (!a.refresh() || risky(a) || !before.equals(value(a))) {
          reply.accept("Field changed");
          return;
        }
        String desired =
            before
                + (before.isEmpty() || before.endsWith(" ") || before.endsWith("\n") ? "" : " ")
                + cmd.arg;
        Bundle b = new Bundle();
        b.putCharSequence(ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, desired);
        if (!a.performAction(ACTION_SET_TEXT, b)) {
          reply.accept("App refused text input");
          return;
        }
        main.postDelayed(
            () -> {
              if (!valid.getAsBoolean()) return;
              boolean ok = unlocked() && a.refresh() && !unsafe(a) && desired.equals(value(a));
              reply.accept(ok ? "OK • typed" : "Text could not be verified • check field");
            },
            330);
        return;
      }
      if (a.performAction(ACTION_CLICK)) {
        reply.accept("OK • click accepted");
        return;
      }
      Rect area = bounds(a);
      if (!area.intersect(bounds(r))) {
        reply.accept("Target off screen");
        return;
      }
      gesture(area, "tap", reply);
    } catch (RuntimeException e) {
      reply.accept(e instanceof IllegalStateException ? e.getMessage() : "Screen changed");
    }
  }

  void scroll(
      String direction,
      AccessibilityNodeInfo root,
      List<AccessibilityNodeInfo> list,
      Consumer<String> reply) {

    AccessibilityAction specific =
        switch (direction) {
          case "up" -> AccessibilityAction.ACTION_SCROLL_UP;
          case "left" -> AccessibilityAction.ACTION_SCROLL_LEFT;
          case "right" -> AccessibilityAction.ACTION_SCROLL_RIGHT;
          default -> AccessibilityAction.ACTION_SCROLL_DOWN;
        };
    AccessibilityNodeInfo best = null;
    long max = 0;
    for (AccessibilityNodeInfo n : list) {
      Rect b = bounds(n);
      long area = (long) b.width() * b.height();
      if (n.getActionList().contains(specific)) area *= 3;
      else if (!n.isScrollable()
          || direction.matches("left|right")
              && !str(n.getClassName()).matches(".*(Horizontal|Pager).*")) continue;
      if (area > max) {
        best = n;
        max = area;
      }
    }
    long initial = scrollEvent;
    if (best != null
        && (best.performAction(specific.getId())
            || best.performAction(
                direction.matches("down|right")
                    ? ACTION_SCROLL_FORWARD
                    : ACTION_SCROLL_BACKWARD))) {
      main.postDelayed(
          () ->
              reply.accept(
                  scrollEvent != initial
                      ? "OK • scrolled"
                      : "OK • scroll accepted, movement unverified"),
          540);
    } else gesture(best == null ? bounds(root) : bounds(best), direction, reply);
  }

  void gesture(Rect area, String dir, Consumer<String> reply) {
    float x = area.exactCenterX(), y = area.exactCenterY(), dx = 0, dy = 0;
    if (dir.equals("down")) dy = .27f * area.height();
    if (dir.equals("up")) dy = -.27f * area.height();
    if (dir.equals("right")) dx = .27f * area.width();
    if (dir.equals("left")) dx = -.27f * area.width();
    Path path = new Path();
    path.moveTo(x + dx, y + dy);
    boolean tap = dir.equals("tap");
    if (!tap) path.lineTo(x - dx, y - dy);
    GestureDescription g =
        new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path, 0, tap ? 80 : 375))
            .build();
    if (!dispatchGesture(
        g,
        new GestureResultCallback() {
          public void onCompleted(GestureDescription g) {
            reply.accept(tap ? "OK • tap delivered" : "OK • swipe delivered");
          }

          public void onCancelled(GestureDescription g) {
            reply.accept("Gesture canceled");
          }
        },
        main)) reply.accept("Gesture blocked");
  }
}
