package org.surfer.island;

import android.media.*;
import android.media.audiofx.*;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.zip.*;
import org.json.*;

class Speech {
  static final ExecutorService worker = Executors.newSingleThreadExecutor();

  static native String begin(String a, String b);

  static native String feed(short[] data, int n);

  static native void release();

  static String unpack(android.content.Context s, String name) throws Exception {
    File dest = new File(s.getFilesDir(), name);
    if (dest.isFile()) return dest.getPath();
    File stage = new File(s.getFilesDir(), name + ".tmp");
    try (InputStream in = new GZIPInputStream(s.getAssets().open(name + ".gz"), 65536);
        OutputStream os = new FileOutputStream(stage)) {
      byte[] buf = new byte[65536];
      int n;
      while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
    }
    if (!stage.renameTo(dest)) throw new IOException("Model installation failed");
    return dest.getPath();
  }

  static String words(JSONArray a) {
    StringBuilder x = new StringBuilder();
    if (a != null)
      for (int i = 0; i < a.length(); i++) {
        JSONObject o = a.optJSONObject(i);
        if (o != null) {
          if (!o.optBoolean("join")) x.append(' ');
          x.append(o.optString("text"));
        }
      }
    return x.toString();
  }

  static final class Decoder {
    final String a, b;
    String finalText = "", draft = "";
    int silence, count;

    Decoder(String model, String vad) {
      a = model;
      b = vad;
    }

    String accept(short[] buf, int n) throws Exception {
      double energy = 0;
      for (int j = 0; j < n; j++) energy += buf[j] * buf[j];
      float level = (float) Math.sqrt(energy / n);

      silence = level < 260 ? silence + n : 0;
      count += n;
      boolean finish =
          (silence > 12000 && (!draft.isEmpty() || !finalText.isEmpty())) || count > 16000 * 18;
      for (int pass = 0; pass < 2; pass++) {
        if (pass == 1 && !finish) break;
        JSONArray events = new JSONArray(pass == 0 ? feed(buf, n) : feed(null, 0));
        for (int i = 0; i < events.length(); i++) {
          JSONObject o = events.getJSONObject(i);
          switch (o.optString("type")) {
            case "partial":
              draft = words(o.optJSONArray("open")) + words(o.optJSONArray("tail"));
              break;
            case "commit":
              finalText += words(o.optJSONArray("words"));
              draft = "";
              if (silence > 5500) finish = true;
              break;
            case "eou":
              if (o.optDouble("p") > .5 && silence > 5500) finish = true;
              break;
          }
        }
      }
      if (!finish) return null;
      String command = finalText.trim();
      finalText = draft = "";
      silence = count = 0;
      String failure = begin(a, b);
      if (failure != null) throw new IOException(failure);
      return command;
    }
  }

  static void run(Session s) {
    AudioRecord r = null;
    AcousticEchoCanceler echo = null;
    try {
      System.loadLibrary("surfer");
      String a = unpack(s, "en-ru-uk.tzf"), b = unpack(s, "silero_vad.onnx");
      String err = begin(a, b);
      if (err != null) throw new IOException(err);
      if (s.done) return;
      r =
          new AudioRecord(
              MediaRecorder.AudioSource.VOICE_COMMUNICATION,
              16000,
              16,
              2,
              Math.max(32000, AudioRecord.getMinBufferSize(16000, 16, 2) * 3));
      if (AcousticEchoCanceler.isAvailable()) {
        echo = AcousticEchoCanceler.create(r.getAudioSessionId());
        if (echo != null) echo.setEnabled(true);
      }
      short[] buf = new short[1280];
      Decoder decoder = new Decoder(a, b);
      long epoch = s.epoch;
      r.startRecording();
      if (r.getRecordingState() != 3) throw new IOException("Microphone unavailable");
      s.post(() -> s.ready());
      while (!s.done) {
        if (s.muted) {
          r.stop();
          while (s.muted && !s.done) Thread.sleep(70);
          if (s.done) break;
          r.startRecording();
        }
        if (epoch != s.epoch) {
          epoch = s.epoch;
          String failure = begin(a, b);
          if (failure != null) throw new IOException(failure);
          decoder = new Decoder(a, b);
        }
        int n = r.read(buf, 0, buf.length);
        if (n <= 0) throw new IOException("Microphone interrupted");
        if (s.muted || s.done) continue;
        Cloud cloud = s.cloud;
        if (cloud != null && cloud.speakingUntil > SystemClock.elapsedRealtime())
          java.util.Arrays.fill(buf, (short) 0);
        String command = decoder.accept(buf, n);
        if (command != null) {
          long gen = epoch;
          if (!command.isEmpty())
            s.post(
                () -> {
                  if (s.epoch == gen) s.command(command);
                });
        }
      }
    } catch (Throwable e) {
      s.post(
          () ->
              s.fail("Voice unavailable • " + e.getClass().getSimpleName() + " " + e.getMessage()));
    } finally {
      if (echo != null) echo.release();
      if (r != null) r.release();
      try {
        release();
      } catch (Throwable ignored) {
      }
    }
  }
}
