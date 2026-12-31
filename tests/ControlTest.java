package org.surfer.island;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.function.*;

public class ControlTest extends Instrumentation {
  public void onCreate(Bundle b) {
    start();
  }

  void check(String what, BooleanSupplier ok) throws Exception {
    long end = SystemClock.elapsedRealtime() + 9500;
    do {
      if (ok.getAsBoolean()) {
        android.util.Log.i("SurferTest", "PASS " + what);
        return;
      }
      Thread.sleep(150);
    } while (SystemClock.elapsedRealtime() < end);
    throw new AssertionError(
        what
            + " status="
            + (Session.active == null ? "no session" : Session.active.lastStatus)
            + " screen="
            + (Control.current == null ? "no control" : Control.current.inspect()));
  }

  void say(String text) {
    runOnMainSync(() -> Session.active.command(text));
  }

  String view() {
    return Control.current.inspect();
  }

  public void onStart() {
    Bundle results = new Bundle();
    try {
      Context c = getTargetContext();
      UiAutomation ui = getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
      try (InputStream in =
          new ParcelFileDescriptor.AutoCloseInputStream(
              ui.executeShellCommand(
                  "settings put secure enabled_accessibility_services"
                      + " org.surfer.island/org.surfer.island.Control"))) {
        while (in.read() != -1) {}
      }
      check("accessibility connected", () -> Control.current != null);
      startActivitySync(new Intent(c, Main.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      c.startForegroundService(new Intent(c, Session.class));
      check(
          "listening",
          () -> Session.active != null && Session.active.lastStatus.contains("Open Notes"));
      say("Open the note app.");
      check(
          "launch by alias",
          () -> view().contains("Create new note") && Session.active.lastStatus.contains("opened"));
      runOnMainSync(() -> Session.active.live = true);
      say("Scroll down.");
      check(
          "scroll down in Live mode",
          () -> !view().contains("Create new note") && view().contains("Item "));
      Thread.sleep(800);
      say("Swipe down");
      check("reverse scroll", () -> view().contains("Create new note"));
      Thread.sleep(800);
      say("Click on the new note button");
      check("click content description", () -> view().contains("Title"));
      say("Tap Note and then type buy milk");
      check("enter text", () -> hasText("buy milk"));
      Thread.sleep(700);
      say("Type tomorrow");
      check("append", () -> hasText("buy milk tomorrow"));
      Thread.sleep(700);
      say("Stop");
      check("stop session", () -> Session.active == null);
      results.putString("controls", "PASS");
    } catch (Throwable e) {
      results.putString("failure", android.util.Log.getStackTraceString(e));
    }
    finish(-1, results);
  }

  boolean hasText(String value) {
    for (android.view.accessibility.AccessibilityNodeInfo n :
        Control.nodes(Control.current.getRootInActiveWindow()))
      if (n.isEditable()
          && "Note".contentEquals(Control.str(n.getHintText()))
          && value.equals(Control.value(n))) return true;
    return false;
  }
}
