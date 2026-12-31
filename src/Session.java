package org.surfer.island;

import static android.accessibilityservice.AccessibilityService.*;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.media.projection.*;
import android.net.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import java.util.*;
import java.util.function.*;

public class Session extends Service {
  static volatile Session active;
  volatile boolean done, muted;
  volatile long epoch;
  boolean live;
  Island island;
  volatile Cloud cloud;
  Handler handler = new Handler(Looper.getMainLooper());
  Consumer<Boolean> pending;
  long reset;
  boolean error;

  public IBinder onBind(Intent i) {
    return null;
  }

  public int onStartCommand(Intent i, int flags, int id) {
    if (i == null || "end".equals(i.getAction())) {
      end();
      return START_NOT_STICKY;
    }
    if (active != null) return START_NOT_STICKY;
    Intent share = i.getParcelableExtra("share");
    live = share != null;
    active = this;
    try {
      NotificationManager m = getSystemService(NotificationManager.class);
      m.createNotificationChannel(new NotificationChannel("session", "Voice session", 2));
      PendingIntent end =
          PendingIntent.getService(
              this,
              0,
              new Intent(this, Session.class).setAction("end"),
              PendingIntent.FLAG_IMMUTABLE);
      Notification n =
          new Notification.Builder(this, "session")
              .setSmallIcon(android.R.drawable.ic_btn_speak_now)
              .setContentTitle("Surfer • " + (live ? "Sharing screen and voice" : "Local commands"))
              .setContentText("Tap to end session")
              .setContentIntent(end)
              .addAction(new Notification.Action.Builder(null, "End", end).build())
              .setOngoing(true)
              .build();
      startForeground(17, n, 128 | (live ? 32 : 0));
      island = new Island(this);
      island.show("Starting", "Loading TinyASR…");
      island.expand(true);
      if (live) {
        MediaProjection mp =
            getSystemService(MediaProjectionManager.class).getMediaProjection(-1, share);
        cloud = new Cloud(this, mp);
        cloud.connect();
      }
      Speech.worker.execute(() -> Speech.run(this));
    } catch (Throwable e) {
      android.widget.Toast.makeText(this, "Start failed • " + e.getClass().getSimpleName(), 1)
          .show();
      end();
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
    if (!error) {
      island.show(
          live ? (cloud.ready ? "Live" : "Connecting") : "Listening",
          live ? "Gemini Live • Say “Stop” to end" : "Try “Open Settings” or “Go home”");
      long r = reset;
      handler.postDelayed(
          () -> {
            if (!done && reset == r && pending == null && !error) island.expand(false);
          },
          3400);
    }
  }

  void fail(String detail) {
    if (done) return;
    error = true;
    end();
    android.widget.Toast.makeText(this, detail, 1).show();
    getSharedPreferences("s", 0).edit().putString("error", detail).apply();
  }

  void partial(String s) {
    if (!muted && pending == null && !live) island.show("Listening", s);
  }

  void toggle() {
    if (pending != null) answer(false);
    muted = !muted;
    epoch++;
    island.mic.setText(muted ? "Unmute" : "Mute");
    island.wave.level = 0;
    if (cloud != null) cloud.mute(muted);
    island.show(
        muted ? "Muted" : live ? "Live" : "Listening",
        muted
            ? "Microphone muted." + (live ? " Screen sharing continues." : "")
            : "Ready for your next command");
  }

  void status(String t, String b) {
    if (pending != null || done || muted) return;
    island.show(t, b);
    long tag = ++reset;
    handler.postDelayed(
        () -> {
          if (!done && !muted && pending == null && tag == reset)
            island.state.setText(live ? "Live" : "Listening");
        },
        2200);
  }

  void command(String text) {
    String x = Control.clean(text);
    if (x.equals("stop")
        || x.equals("stop surfer")
        || x.equals("end session")
        || x.equals("cancel")) {
      end();
      return;
    }
    if (x.equals("mute") || x.equals("mute microphone")) {
      toggle();
      return;
    }
    if (live || muted || pending != null) return;
    String op = "", arg = "";
    if (x.startsWith("open ") || x.startsWith("launch ")) {
      op = "open";
      arg = x.substring(x.indexOf(' ') + 1);
    } else if (x.equals("go home") || x.equals("home")) op = "home";
    else if (x.equals("go back") || x.equals("back")) op = "back";
    else if (x.contains("recent apps")) op = "recents";
    else if (x.equals("scroll up") || x.equals("scroll down"))
      op = x.endsWith("up") ? "up" : "down";
    else {
      status("Heard you", text + "\nTry “Open Maps” or “Scroll down”.");
      island.expand(true);
      return;
    }
    act(
        op,
        arg,
        result -> {
          status(result.startsWith("Requested") ? "Requested" : "Check", result);
          if (!result.startsWith("Requested")) island.expand(true);
        });
  }

  String open(String arg) {
    String name = Control.clean(arg);
    if (name.isEmpty()) return "Missing app name";
    Intent launch = null;
    if (name.equals("settings")) launch = new Intent(android.provider.Settings.ACTION_SETTINGS);
    else {
      PackageManager pm = getPackageManager();
      Intent all = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
      for (ResolveInfo item : pm.queryIntentActivities(all, 0)) {
        String label = Control.clean(item.loadLabel(pm).toString());
        if (label.replace(" ", "").equals(name.replace(" ", ""))) {
          if (launch != null) return "Multiple matches for " + arg;
          launch =
              new Intent(Intent.ACTION_MAIN)
                  .addCategory(Intent.CATEGORY_LAUNCHER)
                  .setClassName(item.activityInfo.packageName, item.activityInfo.name);
        }
      }
    }
    if (launch == null) return "App not found • " + arg;
    startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    return "Requested opening " + arg;
  }

  void act(String op, String arg, Consumer<String> reply) {
    if (done
        || muted
        || pending != null
        || getSystemService(KeyguardManager.class).isDeviceLocked()) {
      reply.accept("Unavailable or busy");
      return;
    }
    try {
      if (op.equals("open")) {
        reply.accept(open(arg));
        return;
      }
      Control c = Control.current;
      if (c == null) {
        reply.accept("Enable Surfer controls in Accessibility");
        return;
      }
      boolean ok;
      switch (op) {
        case "back":
          ok = c.performGlobalAction(GLOBAL_ACTION_BACK);
          break;
        case "home":
          ok = c.performGlobalAction(GLOBAL_ACTION_HOME);
          break;
        case "recents":
          ok = c.performGlobalAction(GLOBAL_ACTION_RECENTS);
          break;
        case "up":
        case "down":
          ok = c.scroll(op.equals("down"));
          break;
        case "tap":
        case "draft":
          boolean edit = op.equals("draft");
          String l = edit ? "" : Control.clean(arg);
          if (arg.isEmpty()
              || arg.length() > 160
              || (!edit
                  && l.matches(
                      ".*(send|post|pay|buy|purchase|confirm|delete|remove|allow|install|transfer|approve|submit|order|share|call).*"))) {
            reply.accept("Complete manually");
            return;
          }
          AccessibilityNodeInfo n = c.find(l, edit, false);
          if (n == null) {
            reply.accept("No unique available target");
            return;
          }
          Target target = new Target(n, l, edit ? arg : null);
          if (edit && n.getText() != null && n.getText().length() > 0 && !n.isShowingHintText()) {
            reply.accept("Field contains text");
            return;
          }
          pending =
              yes -> {
                boolean applied = false;
                try {
                  if (yes
                      && !done
                      && Control.current == c
                      && !getSystemService(KeyguardManager.class).isDeviceLocked())
                    applied = c.apply(target, n);
                } catch (Exception ignored) {
                }
                reply.accept(
                    applied
                        ? "Requested " + op
                        : yes ? "Screen changed or unavailable" : "Declined");
              };
          Consumer<Boolean> token = pending;
          handler.postDelayed(
              () -> {
                if (token == pending) answer(false);
              },
              15000);
          island.show("Review", (edit ? "Draft in " : "Tap in ") + target.pkg + "\n" + arg);
          island.confirm.setVisibility(View.VISIBLE);
          island.expand(true);
          return;
        default:
          reply.accept("Unknown command");
          return;
      }
      reply.accept(ok ? "Requested " + op : "Action unavailable");
    } catch (Exception e) {
      reply.accept("Android blocked this action");
    }
  }

  void answer(boolean yes) {
    if (pending == null) return;
    Consumer<Boolean> fn = pending;
    pending = null;
    island.confirm.setVisibility(View.GONE);
    island.show("Live", yes ? "Checking target…" : "Skipped");
    fn.accept(yes);
  }

  void end() {
    if (done) return;
    done = true;
    epoch++;
    pending = null;
    if (active == this) active = null;
    handler.removeCallbacksAndMessages(null);
    if (cloud != null) cloud.close();
    if (island != null) island.close();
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
