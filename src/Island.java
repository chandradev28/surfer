package org.surfer.island;

import static org.surfer.island.Art.*;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

class Island extends FrameLayout {
  Session s;
  WindowManager wm;
  WindowManager.LayoutParams params;
  LinearLayout panel, details;
  TextView state, msg, mic;
  Art wave;
  boolean open;
  long start;
  int dy;
  float y;
  boolean drag;

  int d(int v) {
    return dp(s, v);
  }

  TextView button(String text, int color, Runnable fn) {
    TextView v = label(s, text, 14, color, true);
    v.setGravity(17);
    v.setBackground(box(s, 0xff192534, 20, 0xff273748));
    v.setOnClickListener(t -> fn.run());
    return v;
  }

  void cell(LinearLayout row, TextView t) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, d(40), 1);
    p.setMargins(d(3), 0, d(3), 0);
    row.addView(t, p);
  }

  LinearLayout confirm;

  Island(Session context) {
    super(context);
    s = context;
    wm = s.getSystemService(WindowManager.class);
    params =
        new WindowManager.LayoutParams(
            d(190),
            -2,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT);
    params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
    params.y = d(8);
    setPadding(d(1), d(1), d(1), d(1));
    GradientDrawable edge =
        new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[] {mint, 0xff214367, 0xff8b75fb, 0xff18233a});
    edge.setCornerRadius(d(26));
    setBackground(edge);
    panel = new LinearLayout(s);
    panel.setOrientation(1);
    panel.setBackground(box(s, 0xff070d18, 25, 0));
    addView(panel, -1, -2);
    LinearLayout top = new LinearLayout(s);
    top.setGravity(16);
    top.setPadding(d(16), 0, d(7), 0);
    panel.addView(top, -1, d(48));
    wave = new Art(s, true);
    top.addView(wave, d(38), d(36));
    state = label(s, "Starting", 13, white, true);
    state.setGravity(17);
    state.setSingleLine();
    top.addView(state, new LinearLayout.LayoutParams(0, -1, 1));
    TextView stop = button("■", 0xffff928d, s::end);
    stop.setContentDescription("End Surfer");
    top.addView(stop, d(35), d(35));
    details = new LinearLayout(s);
    details.setOrientation(1);
    details.setPadding(d(13), 0, d(13), d(14));
    panel.addView(details, -1, -2);
    TextView tag =
        label(
            s,
            s.live ? "●   GEMINI LIVE   /   SCREEN SHARING" : "●   SURFER   /   ON DEVICE",
            11,
            mint,
            true);
    tag.setLetterSpacing(.1f);
    tag.setPadding(d(5), d(4), 0, d(6));
    details.addView(tag);
    msg = label(s, "Say a command", 16, white, false);
    msg.setPadding(d(5), d(4), d(5), d(14));
    msg.setMaxLines(6);
    msg.setEllipsize(android.text.TextUtils.TruncateAt.END);
    details.addView(msg);
    confirm = new LinearLayout(s);
    confirm.setPadding(0, 0, 0, d(8));
    cell(confirm, button("Decline", 0xffffa09b, () -> s.answer(false)));
    cell(confirm, button("Approve", mint, () -> s.answer(true)));
    details.addView(confirm);
    confirm.setVisibility(GONE);
    LinearLayout row = new LinearLayout(s);
    mic = button("Mute", white, s::toggle);
    cell(row, mic);
    cell(row, button("Collapse", white, () -> expand(false)));
    cell(row, button("End", 0xffffa09b, s::end));
    details.addView(row);
    details.setVisibility(GONE);
    top.setContentDescription("Surfer island");
    top.setOnClickListener(v -> expand(!open));
    top.setOnTouchListener(
        (v, e) -> {
          switch (e.getActionMasked()) {
            case 0:
              dy = params.y;
              y = e.getRawY();
              drag = false;
              break;
            case 2:
              int delta = Math.round(e.getRawY() - y);
              if (Math.abs(delta) > d(4)) drag = true;
              if (drag) {
                params.y =
                    Math.max(
                        0,
                        Math.min(
                            getResources().getDisplayMetrics().heightPixels - getHeight() - d(78),
                            dy + delta));
                if (isAttachedToWindow()) wm.updateViewLayout(this, params);
              }
              break;
            case 1:
              if (!drag) v.performClick();
              break;
          }
          return true;
        });
    wm.addView(this, params);
  }

  void expand(boolean yes) {
    open = yes;
    params.width =
        yes ? Math.min(d(348), getResources().getDisplayMetrics().widthPixels - d(20)) : d(190);
    details.setVisibility(yes ? VISIBLE : GONE);
    if (yes)
      params.y =
          Math.min(params.y, Math.max(0, getResources().getDisplayMetrics().heightPixels - d(390)));
    wm.updateViewLayout(this, params);
    if (yes) {
      details.setAlpha(0);
      details.animate().alpha(1).setDuration(200).start();
    }
  }

  void show(String title, String body) {
    state.setText(title);
    msg.setText(body);
  }

  void close() {
    wm.removeViewImmediate(this);
  }
}
