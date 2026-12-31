package org.surfer.island;

import android.app.*;
import android.os.*;
import android.widget.*;

public class Notes extends Activity {
  public void onCreate(Bundle b) {
    super.onCreate(b);
    ScrollView sc = new ScrollView(this);
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    sc.addView(box);
    Button create = new Button(this);
    create.setText("+");
    create.setContentDescription("Create new note");
    create.setOnClickListener(
        v -> {
          LinearLayout editor = new LinearLayout(this);
          editor.setOrientation(1);
          EditText title = new EditText(this);
          title.setHint("Title");
          editor.addView(title);
          EditText body = new EditText(this);
          body.setHint("Note");
          editor.addView(body);
          Button reset = new Button(this);
          reset.setText("Start over");
          reset.setOnClickListener(x -> setContentView(sc));
          editor.addView(reset);
          setContentView(editor);
          title.requestFocus();
        });
    box.addView(create);
    for (int j = 1; j <= 90; j++) {
      TextView t = new TextView(this);
      t.setText("Item " + j);
      t.setTextSize(30);
      box.addView(t, -1, 160);
    }
    setContentView(sc);
  }
}
