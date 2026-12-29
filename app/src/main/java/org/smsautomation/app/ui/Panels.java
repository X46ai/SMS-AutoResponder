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
    mode.setOnClickListener(
        v ->
            new android.app.AlertDialog.Builder(this)
                .setTitle(theme)
                .setSingleChoiceItems(
                    choices,
                    current,
                    (d, i) -> {
                      d.dismiss();
                      if (i != current) {
                        prefs.edit().putInt("theme", i).apply();
                        recreate();
                      }
                    })
                .show());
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

  abstract void go(int id);
}
