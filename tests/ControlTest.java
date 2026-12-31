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

  java.util.Map<String, String> decoded = new java.util.HashMap<>();

  void recognize(Context c) throws Exception {
    System.loadLibrary("surfer");
    String model = Speech.unpack(c, "en-ru-uk.tzf"), vad = Speech.unpack(c, "silero_vad.onnx");
    try {
      for (String name : new String[] {"open", "scroll", "click", "type", "settings"}) {
        if (Speech.begin(model, vad) != null) throw new IOException("Speech unavailable");
        Speech.Decoder decoder = new Speech.Decoder(model, vad);
        try (InputStream in = getContext().getAssets().open(name + ".pcm")) {
          byte[] bytes = new byte[2560];
          String heard = "";
          for (int i = 0; i < 65; i++) {
            int n = in.read(bytes);
            short[] samples = new short[n > 0 ? n / 2 : 1280];
            if (n > 0)
              java.nio.ByteBuffer.wrap(bytes)
                  .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                  .asShortBuffer()
                  .get(samples);
            String text = decoder.accept(samples, samples.length);
            if (text != null && !text.isEmpty()) heard += text;
          }
          android.util.Log.i("SurferTest", name + " heard " + heard);
          decoded.put(name, heard);
        }
      }
    } finally {
      Speech.release();
    }
  }

  public void onStart() {
    Bundle results = new Bundle();
    try {
      Context c = getTargetContext();
      recognize(c);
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
      say(decoded.get("settings"));
      check("spoken settings", () -> Control.current.foreground().equals("com.android.settings"));
      say(decoded.get("open"));
      check(
          "launch by alias",
          () -> view().contains("Create new note") && Session.active.lastStatus.contains("opened"));
      runOnMainSync(() -> Session.active.live = true);
      say(decoded.get("scroll"));
      check(
          "scroll down in Live mode",
          () -> !view().contains("Create new note") && view().contains("Item "));
      Thread.sleep(800);
      say("Swipe down");
      check("reverse scroll", () -> view().contains("Create new note"));
      Thread.sleep(800);
      say(decoded.get("click"));
      check("click content description", () -> view().contains("Title"));
      say("Tap Note and then " + decoded.get("type"));
      check("enter text", () -> hasText("my shopping list"));
      Thread.sleep(700);
      say("Type tomorrow");
      check("append", () -> hasText("my shopping list tomorrow"));
      Thread.sleep(700);

      java.util.concurrent.atomic.AtomicReference<String> reply =
          new java.util.concurrent.atomic.AtomicReference<>();
      runOnMainSync(
          () -> {
            Session service = Session.active;
            service.remaining = 3;
            service.until = SystemClock.elapsedRealtime() + 15000;
            service.act("draft", "and coffee", reply::set);
          });
      check(
          "tool draft awaits approval",
          () -> Session.active.pending != null && hasText("my shopping list tomorrow"));
      say("Confirm");
      check(
          "approved tool draft",
          () ->
              hasText("my shopping list tomorrow and coffee")
                  && reply.get() != null
                  && reply.get().startsWith("OK"));
      say("Tap Start over");
      check("return to list", () -> view().contains("Create new note"));
      say("Open the note app and then type pick up apples.");
      check("create note sequence in body", () -> hasText("pick up apples"));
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
          && value.equalsIgnoreCase(Control.value(n))) return true;
    return false;
  }
}
