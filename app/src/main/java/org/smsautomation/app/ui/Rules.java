package org.smsautomation.app.ui;

import static org.smsautomation.app.R.color.*;
import static org.smsautomation.app.R.drawable.*;
import static org.smsautomation.app.R.string.*;

import android.database.Cursor;
import android.view.*;
import android.widget.*;
import org.smsautomation.app.R;
import org.smsautomation.app.backup.Codec;
import org.smsautomation.app.engine.*;
import org.smsautomation.app.queue.Dispatch;

abstract class Rules extends Panels {
  long editing;
  boolean duplicateMode, byName;
  int offset;
  static final int PAGE = 20;

  abstract void go(int id);

  abstract void render();

  void pages(long total) {
    if (total == 0) {
      card();
      text(t(empty));
    }
    if (offset > 0)
      button(
          previous,
          () -> {
            offset -= PAGE;
            render();
          });
    if (offset + PAGE < total)
      button(
          next,
          () -> {
            offset += PAGE;
            render();
          });
  }

  void openRule(long id, boolean copy) {
    editing = id;
    duplicateMode = copy;
    go(id == 0 || copy ? new_rule : edit);
  }

  void listRules() {
    box = page;
    button(
        byName ? sort_order : sort,
        () -> {
          byName = !byName;
          offset = 0;
          render();
        });
    String order = byName ? "title COLLATE NOCASE,id" : "priority,id";
    try (Cursor c =
        s.rows(
            "SELECT id,data,runs,last FROM "
                + s.ruleList()
                + " ORDER BY "
                + order
                + " LIMIT ? OFFSET ?",
            PAGE,
            offset)) {
      while (c.moveToNext()) {
        long id = c.getLong(0);
        Rule r = Codec.rule(c.getString(1));
        card();
        LinearLayout panel = box;
        LinearLayout header = row();
        TextView nameView = label(header, r.name(), 18, ink, true, true);
        if (!byName) draggable(panel, header, id, offset + c.getPosition());
        if (!r.active()) {
          android.graphics.ColorMatrix matrix = new android.graphics.ColorMatrix();
          matrix.setSaturation(0);
          android.graphics.Paint gray = new android.graphics.Paint();
          gray.setColorFilter(new android.graphics.ColorMatrixColorFilter(matrix));
          panel.setLayerType(View.LAYER_TYPE_HARDWARE, gray);
          panel.setAlpha(.8f);
        }
        Switch enabledBox = new Switch(this);
        enabledBox.setMinHeight(dp(48));
        enabledBox.setChecked(r.active());
        enabledBox.setContentDescription(t(enabled) + " · " + r.name());
        header.addView(enabledBox);
        ruleStep(
            if_label,
            array(R.array.methods)[r.mode()] + " “" + r.query() + "”",
            ic_search,
            blue,
            background);
        ruleStep(then_label, getString(send_to, r.body(), r.number()), ic_plane, accent, mint);
        LinearLayout footer = row();
        TextView lastView =
            label(footer, time(c.getLong(3)) + " · " + c.getLong(2) + "×", 12, muted, false, true);
        lastView.setCompoundDrawablesRelative(glyph(ic_clock, muted, 16), null, null, null);
        lastView.setContentDescription(
            t(last_run) + " " + time(c.getLong(3)) + " · " + t(runs) + " " + c.getLong(2));
        label(
            footer,
            t(r.active() ? is_active : is_idle),
            13,
            r.active() ? accent : muted,
            true,
            false);
        panel.setOnClickListener(v -> openRule(id, false));
        enabledBox.setOnClickListener(
            v ->
                safe(
                    () -> {
                      enabledBox.setChecked(r.active());
                      if (!r.active() && (r.premium() || r.sim() != -1)) {
                        openRule(id, false);
                        return;
                      }
                      persist(id, r.changed(!r.active(), r.priority()));
                    }));
      }
    }
    box = page;
    pages(s.count("SELECT count(*) FROM rules"));
    page.addView(new android.widget.Space(this), -1, dp(80));
  }

  private void draggable(LinearLayout panel, LinearLayout header, long id, int index) {
    ImageView grip = new ImageView(this);
    grip.setImageDrawable(glyph(ic_grip, muted, 22));
    grip.setContentDescription(t(drag));
    header.addView(grip, 0, new LinearLayout.LayoutParams(dp(36), dp(48)));
    panel.setAccessibilityDelegate(
        new View.AccessibilityDelegate() {
          @Override
          public void onInitializeAccessibilityNodeInfo(
              View v, android.view.accessibility.AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(v, info);
            if (index > 0)
              info.addAction(
                  new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                      up, t(up)));
            info.addAction(
                new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                    down, t(down)));
          }

          @Override
          public boolean performAccessibilityAction(View v, int action, android.os.Bundle args) {
            if (action == up || action == down) {
              safe(() -> moveRule(id, index + (action == up ? -1 : 1)));
              return true;
            }
            return super.performAccessibilityAction(v, action, args);
          }
        });
    panel.setOnLongClickListener(
        v ->
            v.startDragAndDrop(
                android.content.ClipData.newPlainText("", ""),
                new View.DragShadowBuilder(header),
                Long.valueOf(id),
                0));
    panel.setOnDragListener(
        (v, e) -> {
          if (!(e.getLocalState() instanceof Long source)) return false;
          switch (e.getAction()) {
            case DragEvent.ACTION_DRAG_ENTERED:
              if (source != id) v.setForeground(rounded(mint, 14));
              break;
            case DragEvent.ACTION_DRAG_LOCATION:
              if (v.getForeground() != null) v.getForeground().setAlpha(100);
              int[] pos = new int[2];
              v.getLocationOnScreen(pos);
              ScrollView scroll = findViewById(R.id.scroll);
              int y = pos[1] + (int) e.getY();
              scroll.getLocationOnScreen(pos);
              if (y < pos[1] + dp(60)) scroll.scrollBy(0, -dp(12));
              if (y > pos[1] + scroll.getHeight() - dp(60)) scroll.scrollBy(0, dp(12));
              break;
            case DragEvent.ACTION_DROP:
              if (source != id) panel.post(() -> safe(() -> moveRule(source, index)));
              break;
            case DragEvent.ACTION_DRAG_EXITED:
            case DragEvent.ACTION_DRAG_ENDED:
              v.setForeground(null);
              break;
          }
          return true;
        });
  }

  void moveRule(long id, int target) {
    java.util.List<Long> ids = new java.util.ArrayList<>();
    try (Cursor c = s.rows("SELECT id FROM rules ORDER BY priority,id")) {
      while (c.moveToNext()) ids.add(c.getLong(0));
    }
    int index = ids.indexOf(id);
    if (index < 0 || target < 0 || target >= ids.size()) return;
    ids.remove(index);
    ids.add(target, id);
    s.tx(
        () -> {
          for (int i = 0; i < ids.size(); i++) {
            long key = ids.get(i);
            Rule r = Codec.rule(s.one("SELECT data FROM " + s.ruleList() + " WHERE id=?", key));
            if (r.priority() != i) s.save(key, r.changed(r.active(), i));
          }
        });
    render();
  }

  void persist(long id, Rule r) {
    s.tx(
        () -> {
          if (id != 0) s.cancelRule(id);
          s.save(id, r);
        });
    go(rules);
  }

  boolean loop(Rule candidate, long id) {
    if (candidate.matches(candidate.body())) return true;
    try (Cursor c = s.rows("SELECT data FROM " + s.ruleList() + " WHERE id<>?", id)) {
      while (c.moveToNext()) {
        Rule other = Codec.rule(c.getString(0));
        if (other.matches(candidate.body()) || candidate.matches(other.body())) return true;
      }
    }
    return false;
  }

  void editor() {
    Rule r =
        editing == 0
            ? null
            : Codec.rule(s.one("SELECT data FROM " + s.ruleList() + " WHERE id=?", editing));
    long id = duplicateMode ? 0 : editing;
    section(general, ic_tree);
    EditText title = field(name, r == null ? "" : r.name());
    CheckBox live = check(enabled, r != null && !duplicateMode && r.active());
    EditText order =
        field(
            priority,
            r == null ? s.count("SELECT coalesce(max(priority),-1)+1 FROM rules") : r.priority());
    section(if_label, ic_search);
    EditText term = field(query, r == null ? "" : r.query());
    Spinner mode = select(method, array(R.array.methods), r == null ? o.mode() : r.mode());
    CheckBox exact = check(sensitive, r == null ? o.sensitive() : r.sensitive());
    EditText from = field(sender, r == null ? "" : r.sender());
    section(then_label, ic_plane);
    EditText dest = field(number, r == null ? "" : r.number());
    EditText msg = field(body, r == null ? "" : r.body());
    Sims subscription = new Sims(r == null ? o.sim() : r.sim());
    button(
        segments,
        () ->
            new android.app.AlertDialog.Builder(this)
                .setMessage(
                    t(segments)
                        + " · "
                        + radio.estimate(subscription.id(), msg.getText().toString()))
                .setPositiveButton(android.R.string.ok, null)
                .show());
    section(delivery, ic_clock);
    EditText delay = field(cooldown, r == null ? o.cooldown() : r.cooldown());
    button(
        save,
        () -> {
          String search = term.getText().toString(),
              phone = Rule.normalize(dest.getText().toString());
          if (!phone.matches("\\+?[0-9]{2,15}")) {
            dest.setError(t(bad_number));
            dest.requestFocus();
            return;
          }
          if (search.trim().isEmpty()) {
            term.setError(t(invalid));
            return;
          }
          if (mode.getSelectedItemPosition() == 4)
            try {
              new SafeRegex(search, exact.isChecked());
            } catch (IllegalArgumentException ex) {
              term.setError(t(bad_regex));
              return;
            }
          Rule candidate =
              new Rule(
                  title.getText().toString().trim(),
                  search,
                  phone,
                  msg.getText().toString(),
                  live.isChecked(),
                  mode.getSelectedItemPosition(),
                  exact.isChecked(),
                  number(order),
                  from.getText().toString().trim(),
                  subscription.id(),
                  number(delay),
                  Rule.risk(phone));
          Runnable commit = () -> persist(id, candidate);
          Runnable verify =
              () -> {
                if (loop(candidate, id)) confirm(t(R.string.loop), commit);
                else commit.run();
              };
          if (candidate.premium()) confirm(phone + "\n" + t(premium), verify);
          else verify.run();
        });
    if (id != 0) {
      card();
      button(duplicate, () -> openRule(id, true));
      button(
          delete,
          () ->
              confirm(
                  t(delete) + " · " + r.name() + "?\n" + t(change),
                  () -> {
                    s.tx(
                        () -> {
                          s.cancelRule(id);
                          s.sql("DELETE FROM rules WHERE id=?", id);
                        });
                    go(rules);
                  }));
    }
  }

  void simulate() {
    section(test, ic_plane);
    text(t(simulation));
    EditText from = field(sender, ""), msg = field(incoming, "");
    EditText simulated = field(simulated_sim, "");
    simulated.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    button(
        R.string.simulate,
        () -> {
          while (page.getChildCount() > 1) page.removeViewAt(1);
          for (Dispatch.Preview p :
              new Dispatch(s)
                  .preview(
                      from.getText().toString(),
                      msg.getText().toString(),
                      simulated.length() == 0 ? -1 : number(simulated))) {
            card();
            heading(p.name());
            text(array(R.array.methods)[p.rule().mode()] + " · " + p.rule().query());
            Engine.Decision result = p.result();
            if (result != Engine.Decision.OFF
                && result != Engine.Decision.MISS
                && result != Engine.Decision.FILTER
                && result != Engine.Decision.INVALID) {
              text(
                  result == Engine.Decision.MATCH
                      ? status("MATCH")
                      : status("MATCH") + " · " + status(result.name()));
              text(p.rule().number() + " → " + p.rule().body());
              line(segments, p.parts());
            } else text(status(result.name()));
          }
          if (page.getChildCount() == 1) {
            card();
            text(t(no_rules));
          }
        });
  }
}
