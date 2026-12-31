package org.surfer.island;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.nio.*;

public class Probe extends Instrumentation {
  public void onCreate(Bundle b) {
    start();
  }

  public void onStart() {
    Bundle results = new Bundle();
    try {
      Context c = getTargetContext();
      System.loadLibrary("surfer");
      String err =
          Speech.begin(Speech.unpack(c, "en-ru-uk.tzf"), Speech.unpack(c, "silero_vad.onnx"));
      if (err != null) throw new IOException(err);
      InputStream in = getContext().getAssets().open("voice.pcm");
      byte[] pcm = new byte[2560];
      int n;
      StringBuilder events = new StringBuilder();
      while ((n = in.read(pcm)) > 0) {
        short[] x = new short[n / 2];
        ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(x);
        events.append(Speech.feed(x, x.length));
      }
      for (int i = 0; i < 20; i++) events.append(Speech.feed(new short[1280], 1280));
      events.append(Speech.feed(null, 0));
      Speech.release();
      results.putString("speech", events.toString());
    } catch (Throwable e) {
      results.putString("error", android.util.Log.getStackTraceString(e));
    }
    finish(-1, results);
  }
}
