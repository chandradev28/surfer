package org.surfer.island;

import android.app.*;
import android.content.*;
import android.media.projection.*;
import android.os.*;
import android.widget.Toast;
import java.util.*;
import java.util.function.*;

public class Session extends Service {
  static volatile Session active;
  volatile boolean done, muted;
  volatile long epoch;
  boolean live;
  volatile Cloud cloud;
  Handler handler = new Handler(Looper.getMainLooper());
  int task;
  boolean remoteBusy;
  int remaining;
  long until;
  Consumer<Boolean> pending;
  volatile String lastStatus = "";

  public IBinder onBind(Intent i) {
    return null;
  }

  PendingIntent button(String action, int id) {
    return PendingIntent.getService(
        this, id, new Intent(this, Session.class).setAction(action), PendingIntent.FLAG_IMMUTABLE);
  }

  Notification notice(String title, String detail) {
    Notification.Builder b =
        new Notification.Builder(this, "control")
            .setSmallIcon(getResources().getIdentifier("wave", "drawable", getPackageName()))
            .setColor(0xff008979)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setContentTitle("Surfer · " + title)
            .setContentText(detail)
            .setStyle(new Notification.BigTextStyle().bigText(detail))
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0, new Intent(this, Main.class), PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .addAction(
                new Notification.Action.Builder(
                        null, muted ? "Resume" : "Pause", button("pause", 1))
                    .build())
            .addAction(new Notification.Action.Builder(null, "End", button("end", 2)).build());
    if (Build.VERSION.SDK_INT >= 31)
      b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
    return b.build();
  }

  public int onStartCommand(Intent i, int flags, int id) {
    if (i == null || "end".equals(i.getAction())) {
      end();
      return START_NOT_STICKY;
    }
    if ("pause".equals(i.getAction())) {
      if (active == this) toggle();
      else end();
      return START_NOT_STICKY;
    }
    if (active != null) return START_NOT_STICKY;
    Intent data = i.getParcelableExtra("share");
    live = data != null;
    active = this;
    try {
      getSystemService(NotificationManager.class)
          .createNotificationChannel(new NotificationChannel("control", "Voice control", 2));
      startForeground(17, notice("Starting", "Preparing voice control"), 128 | (live ? 32 : 0));
      if (Control.current == null) {
        fail("Connect Surfer controls in Accessibility first");
        return START_NOT_STICKY;
      }
      if (live) {
        try {
          MediaProjection mp =
              getSystemService(MediaProjectionManager.class).getMediaProjection(-1, data);
          cloud = new Cloud(this, mp);
          cloud.connect();
        } catch (Exception e) {
          offline("Screen sharing unavailable");
        }
      }
      Speech.worker.execute(() -> Speech.run(this));
    } catch (Throwable e) {
      fail("Could not start • " + e.getClass().getSimpleName());
    }
    return START_NOT_STICKY;
  }

  void post(Runnable r) {
    handler.post(
        () -> {
          if (!done && active == this) r.run();
        });
  }

  void ready() {
    if (!muted)
      status(
          "Listening",
          live ? "Direct commands ready • screen sharing" : "Try “Open Notes” or “Scroll down”");
  }

  void status(String title, String body) {
    if (done || pending != null && title.equals("Live")) return;
    lastStatus = body;
    getSystemService(NotificationManager.class)
        .notify(17, notice(title + (live ? " · Sharing" : ""), body));
  }

  void tell(String message) {
    status("Listening", message);
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
  }

  void fail(String detail) {
    if (done) return;
    end();
    Toast.makeText(this, detail, Toast.LENGTH_LONG).show();
    getSharedPreferences("s", 0).edit().putString("error", detail).apply();
  }

  void offline(String reason) {
    if (done || !live) return;
    live = false;
    disarm();
    if (cloud != null) cloud.close();
    cloud = null;
    tell(reason + " • local commands still available");
  }

  void toggle() {
    muted = !muted;
    epoch++;
    cancel();
    if (muted) status("Paused", live ? "Mic off • screen sharing continues" : "Mic off");
    else ready();
  }

  void disarm() {
    remoteBusy = false;
    remaining = 0;
    until = 0;
    answer(false);
  }

  void cancel() {
    task++;
    disarm();
    if (cloud != null) cloud.quiet();
  }

  void command(String text) {
    if (done || muted) return;
    String x = Commands.clean(Commands.prefix(text));
    if (x.matches("stop|stop surfer|end session|stop listening")) {
      end();
      return;
    }
    if (x.matches("mute|mute microphone|pause")) {
      toggle();
      return;
    }
    if (x.matches("cancel|never mind|cancel task|no")) {
      cancel();
      tell("Canceled");
      return;
    }
    if (pending != null && x.matches("yes|confirm|do it")) {
      answer(true);
      return;
    }
    cancel();
    if (Control.current == null) {
      tell("Reconnect Surfer in Accessibility");
      return;
    }
    List<Commands> steps = Commands.parse(text);
    if (!steps.isEmpty()) {
      run(steps, 0, task);
      return;
    }
    if (live && cloud != null && cloud.ready) {
      remaining = 10;
      until = SystemClock.elapsedRealtime() + 60000;
      status("Thinking", "Checking the shared screen");
      if (!cloud.ask(text)) offline("Gemini unavailable");
    } else tell(live ? "Gemini is connecting • try again" : "Try “Tap Search” or “Type buy milk”");
  }

  boolean valid(int id) {
    return !done && !muted && id == task;
  }

  void run(List<Commands> steps, int index, int id) {
    if (!valid(id)) return;
    Control c = Control.current;
    if (c == null) {
      tell("Accessibility disconnected");
      return;
    }
    Commands step = steps.get(index);
    status("Listening", "Running " + step.op + " · " + (index + 1) + "/" + steps.size());
    c.act(
        step,
        () -> valid(id),
        result -> {
          if (!valid(id)) return;
          if (!result.startsWith("OK")) {
            tell(result);
            return;
          }
          if (index + 1 < steps.size()) handler.postDelayed(() -> run(steps, index + 1, id), 550);
          else status("Listening", result);
        });
  }

  boolean remoteAllowed() {
    return live && !muted && !done && SystemClock.elapsedRealtime() < until;
  }

  void act(String op, String arg, Consumer<String> reply) {
    Control c = Control.current;
    if (!remoteAllowed() || remaining <= 0 || remoteBusy || c == null || !c.unlocked()) {
      reply.accept("Unavailable or busy. Wait for a new user request.");
      return;
    }
    remaining--;
    if (op.equals("inspect")) {
      reply.accept(c.inspect());
      return;
    }
    if (!op.matches("tap|draft|open|up|down|left|right|back|home|recents") || arg.length() > 500) {
      reply.accept("Unsupported action");
      return;
    }
    int id = task;
    String pkg = c.foreground();
    android.view.accessibility.AccessibilityNodeInfo original = c.getRootInActiveWindow();
    int window = original == null ? -1 : original.getWindowId();

    remoteBusy = true;
    Consumer<String> finish =
        result -> {
          if (valid(id)) remoteBusy = false;
          if (valid(id) && remoteAllowed()) status("Live", result.split(" • screen: ", 2)[0]);
          reply.accept(result);
        };
    Consumer<Boolean> perform =
        yes -> {
          if (!yes
              || !valid(id)
              || !remoteAllowed()
              || !pkg.equals(c.foreground())
              || original == null
              || !original.refresh()
              || window != original.getWindowId()) {
            finish.accept("Declined or screen changed");
            return;
          }
          c.act(
              new Commands(op, arg),
              () -> valid(id) && remoteAllowed(),
              result -> {
                handler.postDelayed(
                    () ->
                        finish.accept(
                            valid(id) && remoteAllowed() && c.unlocked()
                                ? result + " • screen: " + c.inspect()
                                : "Canceled"),
                    580);
              });
        };
    if (op.matches("tap|draft")) {
      pending = perform;
      tell(
          "Say confirm to "
              + op
              + " “"
              + arg.substring(0, Math.min(arg.length(), 90))
              + "” or cancel");
      handler.postDelayed(
          () -> {
            if (pending == perform) answer(false);
          },
          15000);
    } else perform.accept(true);
  }

  void answer(boolean yes) {
    Consumer<Boolean> p = pending;
    pending = null;
    if (p != null) p.accept(yes);
  }

  void end() {
    if (done) return;
    done = true;
    epoch++;
    task++;
    pending = null;
    if (active == this) active = null;
    handler.removeCallbacksAndMessages(null);
    if (cloud != null) cloud.close();
    stopForeground(true);
    stopSelf();
  }

  public void onDestroy() {
    end();
    super.onDestroy();
  }

  public void onTaskRemoved(Intent i) {
    end();
  }
}
