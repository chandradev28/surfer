package org.surfer.island;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

class Art extends View {
  static final int mint = 0xff65fbd8,
      blue = 0xff599bff,
      pink = 0xffbd8bff,
      bg = 0xff060b13,
      card = 0xff111c29,
      dim = 0xff99acbf,
      white = 0xffeff8ff;

  static int dp(Context c, float n) {
    return Math.round(c.getResources().getDisplayMetrics().density * n);
  }

  static GradientDrawable box(Context c, int color, float r, int border) {
    GradientDrawable b = new GradientDrawable();
    b.setColor(color);
    b.setCornerRadius(dp(c, r));
    if (border != 0) b.setStroke(dp(c, 1), border);
    return b;
  }

  static TextView label(Context c, String t, int size, int color, boolean bold) {
    TextView v = new TextView(c);
    v.setText(t);
    v.setTextSize(size);
    v.setTextColor(color);
    v.setTypeface(Typeface.create("sans-serif" + (bold ? "-medium" : ""), 0));
    v.setGravity(Gravity.CENTER_VERTICAL);
    return v;
  }

  final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
  final Path path = new Path();
  float level, amp;
  boolean compact;
  float d;

  Art(Context c, boolean small) {
    super(c);
    compact = small;
    d = getResources().getDisplayMetrics().density;
  }

  public void onDraw(Canvas c) {
    float w = getWidth(), h = getHeight();
    if (w == 0 || h == 0) return;
    double time = SystemClock.uptimeMillis() * .002;
    amp += .28f * (level - amp);
    if (!compact) {
      p.setStyle(Paint.Style.FILL);
      p.setShader(
          new RadialGradient(
              .46f * w, h * .54f, w * .58f, 0x48245da3, 0x002c5689, Shader.TileMode.CLAMP));
      c.drawRect(0, 0, w, h, p);
    }
    p.setShader(
        new LinearGradient(
            0,
            0,
            w,
            h,
            new int[] {pink, blue, 0xff4fe5ff, mint, 0xffacf8a5},
            null,
            Shader.TileMode.CLAMP));
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeCap(Paint.Cap.ROUND);
    int count = compact ? 7 : 40;
    for (int j = 0; j < count; j++) {
      double q = j * 1.0 / (count - 1);
      path.reset();
      for (int i = 0; i <= 100; i++) {
        double x = i * .01, u = Math.sin(Math.PI * x);
        double y =
            .5
                + u
                    * (.21 * Math.sin(x * 8 + time + q * 3.4)
                        + .105 * Math.cos(x * 13 - time * .65 + q * 1.9)
                        + .2 * (q - .5))
                    * (compact ? .55 + amp * .95 : 1);
        if (i == 0) path.moveTo(0, h * .5f);
        else path.lineTo((float) x * w, (float) y * h);
      }
      p.setAlpha(compact ? 210 : 40 + (int) (145 * Math.pow(q, 3)));
      p.setStrokeWidth(d * (compact ? 1.4f : .81f));
      c.drawPath(path, p);
    }
    p.setAlpha(255);
    p.setShader(null);
    if (!compact) {
      p.setStyle(Paint.Style.FILL);
      for (int i = 1; i < 46; i++) {
        p.setColor(i % 3 == 0 ? mint : blue);
        p.setAlpha((int) (95 + 70 * Math.sin(time + i)));
        c.drawCircle(
            w * ((i * 37) % 97) / 97f,
            h * (.09f + .8f * ((i * 71) % 113) / 113f),
            d * (i % 4 == 0 ? 1 : .55f),
            p);
      }
    }
    postInvalidateDelayed(compact ? 40 : 55);
  }
}
