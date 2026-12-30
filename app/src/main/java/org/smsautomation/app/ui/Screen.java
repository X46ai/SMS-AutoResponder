package org.smsautomation.app.ui;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.text.DateFormat;
import java.util.*;
import org.smsautomation.app.R;
import org.smsautomation.app.database.Store;
import org.smsautomation.app.engine.*;
import org.smsautomation.app.sms.Radio;

abstract class Screen extends Activity {
  LinearLayout page, box;
  Store s;
  Radio radio;
  Options o;
  int serial;
  SharedPreferences prefs;

  @Override
  protected void attachBaseContext(Context base) {
    int theme = base.getSharedPreferences("ui", 0).getInt("theme", 0);
    Configuration cfg = new Configuration(base.getResources().getConfiguration());
    if (theme != 0)
      cfg.uiMode =
          (cfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
              | (theme == 2 ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
    super.attachBaseContext(base.createConfigurationContext(cfg));
  }

  @Override
  public void onCreate(Bundle b) {
    boolean dark =
        (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    setTheme(dark ? R.style.Dark : R.style.AppTheme);
    super.onCreate(b);
    setContentView(R.layout.main);
    if (Build.VERSION.SDK_INT >= 30) {
      getWindow().setDecorFitsSystemWindows(false);
      findViewById(R.id.root)
          .setOnApplyWindowInsetsListener(
              (v, insets) -> {
                android.graphics.Insets a =
                    insets.getInsets(
                        WindowInsets.Type.systemBars()
                            | WindowInsets.Type.displayCutout()
                            | WindowInsets.Type.ime());
                v.setPadding(a.left, a.top, a.right, a.bottom);
                return insets;
              });
    }
    page = findViewById(R.id.page);
    prefs = getSharedPreferences("ui", 0);
    radio = new Radio(this);
  }

  String t(int id) {
    return getString(id);
  }

  String[] array(int id) {
    return getResources().getStringArray(id);
  }

  String time(long millis) {
    return millis == 0
        ? "—"
        : DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
            .format(new Date(millis));
  }

  String yes(boolean value) {
    return t(value ? R.string.on : R.string.off);
  }

  String status(String name) {
    if (name == null || name.isEmpty()) return "";
    try {
      return array(R.array.statuses)[Engine.Status.valueOf(name).ordinal()];
    } catch (IllegalArgumentException ex) {
      try {
        return array(R.array.decisions)[Engine.Decision.valueOf(name).ordinal()];
      } catch (IllegalArgumentException ignored) {
        return switch (name) {
          case "RECEIVED" -> t(R.string.inbound);
          case "match" -> array(R.array.decisions)[0];
          case "error" -> t(R.string.failed);
          case "TIMEOUT" -> array(R.array.errors)[0];
          case "HANDOFF" -> array(R.array.errors)[1];
          case "DELIVERY" -> array(R.array.errors)[2];
          case "SCHEDULE" -> t(R.string.restriction);
          default -> name;
        };
      }
    }
  }

  void toast(int id) {
    Toast.makeText(this, id, Toast.LENGTH_LONG).show();
  }

  void safe(Runnable r) {
    try {
      synchronized (Store.class) {
        r.run();
      }
    } catch (IllegalArgumentException e) {
      toast(R.string.invalid);
    } catch (RuntimeException e) {
      toast(R.string.error);
    }
  }

  void confirm(String message, Runnable action) {
    new AlertDialog.Builder(this)
        .setMessage(message)
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(R.string.positive, (d, i) -> safe(action))
        .show();
  }

  void card() {
    box = (LinearLayout) getLayoutInflater().inflate(R.layout.card, page, false);
    page.addView(box);
  }

  int dp(int size) {
    return Math.round(size * getResources().getDisplayMetrics().density);
  }

  <T extends View> T add(T v) {
    v.setId(++serial);
    box.addView(v, new LinearLayout.LayoutParams(-1, -2));
    return v;
  }

  TextView text(String value) {
    TextView v = add(new TextView(this));
    v.setText(value);
    v.setTextSize(16);
    v.setPadding(0, dp(5), 0, dp(5));
    return v;
  }

  void line(int label, Object value) {
    text(t(label) + "   " + value);
  }

  void heading(String value) {
    TextView v = text(value);
    v.setTextSize(19);
    v.setTextColor(getColor(R.color.accent));
    v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
  }

  Button button(int label, Runnable action) {
    Button b = add(new Button(this, null, android.R.attr.borderlessButtonStyle));
    b.setMinHeight(dp(48));
    b.setText(label);
    b.setTextColor(getColor(R.color.accent));
    b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    b.setAllCaps(false);
    b.setOnClickListener(v -> safe(action));
    return b;
  }

  Switch check(int label, boolean initial) {
    Switch b = add(new Switch(this));
    b.setMinHeight(dp(48));
    b.setText(label);
    b.setChecked(initial);
    return b;
  }

  TextView messageCounter;

  EditText field(int label, Object value) {
    TextView title;
    if (label == R.string.body) {
      LinearLayout parent = box;
      box = add(new LinearLayout(this));
      title = new TextView(this);
      title.setText(label);
      title.setTextSize(16);
      box.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
      messageCounter = new TextView(this);
      messageCounter.setTextColor(getColor(R.color.accent));
      messageCounter.setPadding(0, dp(6), 0, dp(6));
      box.addView(messageCounter);
      box = parent;
    } else title = text(t(label));
    EditText e = add(new EditText(this));
    title.setLabelFor(e.getId());
    e.setMinHeight(dp(48));
    e.setText(String.valueOf(value));
    if (value instanceof Number) e.setInputType(InputType.TYPE_CLASS_NUMBER);
    if (label == R.string.number) e.setInputType(InputType.TYPE_CLASS_PHONE);
    return e;
  }

  int number(EditText v) {
    return Integer.parseInt(v.getText().toString().trim());
  }

  Spinner select(int label, String[] values, int chosen) {
    TextView title = text(t(label));
    Spinner sp = add(new Spinner(this));
    title.setLabelFor(sp.getId());
    sp.setMinimumHeight(dp(48));
    ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values);
    a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    sp.setAdapter(a);
    sp.setSelection(chosen);
    return sp;
  }

  class Sims {
    final List<Integer> ids;
    final Spinner input;

    Sims(int selected) {
      Map<Integer, String> all = new LinkedHashMap<>();
      all.put(-1, t(R.string.default_sim));
      all.putAll(radio.sims());
      if (!all.containsKey(selected)) all.put(selected, t(R.string.unknown) + " #" + selected);
      ids = new ArrayList<>(all.keySet());
      input = select(R.string.sim, all.values().toArray(new String[0]), ids.indexOf(selected));
    }

    int id() {
      return ids.get(input.getSelectedItemPosition());
    }
  }
}
