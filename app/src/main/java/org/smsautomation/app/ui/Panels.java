package org.smsautomation.app.ui;

import static org.smsautomation.app.R.color.*;
import static org.smsautomation.app.R.drawable.*;
import static org.smsautomation.app.R.string.*;

import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import org.smsautomation.app.R;

abstract class Panels extends Screen {
  GradientDrawable rounded(int color, int radius) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(getColor(color));
    d.setCornerRadius(dp(radius));
    return d;
  }

  LinearLayout row() {
    LinearLayout l = add(new LinearLayout(this));
    l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  Drawable glyph(int id, int color, int size) {
    Drawable d = getDrawable(id).mutate();
    d.setTint(getColor(color));
    d.setBounds(0, 0, dp(size), dp(size));
    return d;
  }

  TextView label(
      LinearLayout parent, String value, int size, int color, boolean bold, boolean expand) {
    TextView v = new TextView(this);
    parent.addView(v, new LinearLayout.LayoutParams(expand ? 0 : -2, -2, expand ? 1 : 0));
    v.setText(value);
    v.setTextSize(size);
    v.setTextColor(getColor(color));
    if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
    v.setPadding(dp(5), dp(6), dp(5), dp(6));
    v.setCompoundDrawablePadding(dp(6));
    return v;
  }

  void ruleStep(int title, String value, int icon, int color, int fill) {
    LinearLayout l = row();
    l.setBackground(rounded(fill, 12));
    l.setMinimumHeight(dp(50));
    TextView tag = label(l, t(title), 13, color, true, false);
    tag.setCompoundDrawablesRelative(glyph(icon, color, 20), null, null, null);
    label(l, value, 15, ink, true, true);
    ((LinearLayout.LayoutParams) l.getLayoutParams()).bottomMargin = dp(6);
  }

  void chrome(int screen) {
    int[] tabs = {app_name, rules, log, more};
    int[] titles = {home, rules, log, more};
    int[] icons = {ic_house, ic_tree, ic_book, ic_dots};
    boolean main = screen == app_name || screen == rules || screen == log || screen == more;
    ImageButton left = findViewById(R.id.back);
    left.setImageResource(main ? ic_bubble : ic_arrow);
    left.setEnabled(!main);
    left.setContentDescription(main ? null : t(back));
    TextView title = findViewById(R.id.title);
    title.setText(main ? app_name : screen);
    title.setTextSize(getResources().getConfiguration().screenWidthDp < 380 ? 16 : 18);
    ImageButton mode = findViewById(R.id.mode);
    int current = prefs.getInt("theme", 0);
    String[] choices = array(R.array.themes);
    mode.setImageResource(new int[] {ic_auto, ic_sun, ic_moon}[current]);
    mode.setContentDescription(t(theme) + " · " + choices[current]);
    mode.setOnClickListener(v -> setMode((current + 1) % 3));
    View gear = findViewById(R.id.gear);
    gear.setVisibility(main ? View.VISIBLE : View.GONE);
    gear.setOnClickListener(v -> go(settings));
    View fab = findViewById(R.id.create);
    fab.setVisibility(screen == rules ? View.VISIBLE : View.GONE);
    fab.setBackground(rounded(accent, 30));
    LinearLayout nav = findViewById(R.id.nav);
    nav.removeAllViews();
    nav.setVisibility(main ? View.VISIBLE : View.GONE);
    for (int i = 0; i < tabs.length; i++) {
      int id = tabs[i];
      boolean chosen = id == screen;
      int color = chosen ? accent : muted;
      TextView tab = label(nav, t(titles[i]), 13, color, chosen, true);
      tab.setGravity(Gravity.CENTER);
      tab.setSelected(chosen);
      tab.setCompoundDrawables(null, glyph(icons[i], color, 23), null, null);
      if (chosen) tab.setBackground(rounded(mint, 18));
      tab.setOnClickListener(v -> go(id));
    }
  }

  void setMode(int index) {
    prefs.edit().putInt("theme", index).apply();
    recreate();
  }

  void watch(Spinner input, Runnable change) {
    int initial = input.getSelectedItemPosition();
    input.setSaveEnabled(false);
    input.setOnItemSelectedListener(
        new AdapterView.OnItemSelectedListener() {
          public void onNothingSelected(AdapterView<?> v) {}

          public void onItemSelected(AdapterView<?> v, View child, int index, long id) {
            if (index != initial && input.isAttachedToWindow()) safe(change);
          }
        });
  }

  void section(int title, int icon) {
    card();
    TextView h = text(t(title));
    h.setTextColor(getColor(accent));
    h.setTextSize(18);
    h.setTypeface(Typeface.DEFAULT_BOLD);
    h.setCompoundDrawablesRelative(glyph(icon, accent, 22), null, null, null);
    h.setCompoundDrawablePadding(dp(10));
    h.setPadding(0, dp(2), 0, dp(10));
  }

  void link(int title, int icon) {
    Button action = button(title, () -> go(title));
    action.setTextSize(17);
    action.setTextColor(getColor(ink));
    action.setMinHeight(dp(60));
    action.setCompoundDrawablesRelative(
        glyph(icon, accent, 23), null, glyph(ic_next, muted, 18), null);
    action.setCompoundDrawablePadding(dp(14));
  }

  void option(CheckBox cb, int title, boolean value) {
    add(cb);
    cb.setText(title);
    cb.setTextColor(getColor(ink));
    cb.setMinHeight(dp(50));
    cb.setChecked(value);
    cb.setSaveEnabled(false);
  }

  @Override
  Button button(int title, Runnable action) {
    Button v = super.button(title, action);
    int color =
        title == delete || title == erase || title == clear || title == cancel_send
            ? danger
            : accent;
    v.setTextColor(getColor(color));
    v.setTextSize(15);
    if (title == save || title == R.string.simulate) {
      v.setBackground(rounded(accent, 14));
      v.setTextColor(getColor(surface));
      v.setGravity(Gravity.CENTER);
      ((LinearLayout.LayoutParams) v.getLayoutParams()).topMargin = dp(12);
    } else {
      v.setCompoundDrawablesRelative(null, null, glyph(ic_next, color, 18), null);
    }
    return v;
  }

  @Override
  EditText field(int title, Object value) {
    EditText field = super.field(title, value);
    field.setBackground(rounded(background, 12));
    field.setPadding(dp(12), dp(11), dp(12), dp(11));
    field.setTextSize(16);
    field.setTextColor(getColor(ink));
    ((LinearLayout.LayoutParams) field.getLayoutParams()).bottomMargin = dp(10);
    if (title == body || title == incoming) {
      field.setMinLines(3);
      field.setGravity(Gravity.TOP | Gravity.START);
    }
    return field;
  }

  @Override
  void line(int title, Object value) {
    LinearLayout l = row();
    l.setMinimumHeight(dp(46));
    TextView key = label(l, t(title), 14, muted, false, true);
    TextView detail = label(l, String.valueOf(value), 15, ink, true, true);
    detail.setGravity(Gravity.END);
  }

  abstract void go(int id);
}
