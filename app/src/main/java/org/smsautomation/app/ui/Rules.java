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

  abstract void warnDelay();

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
    panel.setTag(id);
    panel.setOnLongClickListener(
        v -> {
          boolean started =
              v.startDragAndDrop(
                  android.content.ClipData.newPlainText("", ""),
                  new View.DragShadowBuilder(panel),
                  panel,
                  0);
          if (started) v.setAlpha(0f);
          return started;
        });
    page.setOnDragListener(
        (v, e) -> {
          if (!(e.getLocalState() instanceof LinearLayout source) || source.getParent() != page)
            return false;
          if (e.getAction() == DragEvent.ACTION_DRAG_LOCATION) {
            ScrollView scroll = findViewById(R.id.scroll);
            float y = e.getY() - scroll.getScrollY();
            if (y < dp(55)) scroll.scrollBy(0, -dp(12));
            if (y > scroll.getHeight() - dp(55)) scroll.scrollBy(0, dp(12));
            int from = page.indexOfChild(source);
            for (int i = 1; i < page.getChildCount(); i++) {
              View child = page.getChildAt(i);
              if (!(child.getTag() instanceof Long) || child == source) continue;
              if (e.getY() >= child.getTop() && e.getY() < child.getBottom()) {
                int direction = Integer.signum(i - from);
                if ((e.getY() - child.getTop() - child.getHeight() / 2f) * direction < 0) break;
                android.transition.ChangeBounds change = new android.transition.ChangeBounds();
                change.excludeTarget(source, true);
                change.setDuration(145);
                android.transition.TransitionManager.beginDelayedTransition(page, change);
                page.removeView(source);
                page.addView(source, i);
                break;
              }
            }
          } else if (e.getAction() == DragEvent.ACTION_DROP) {
            int target = offset + page.indexOfChild(source) - 1;
            long key = (Long) source.getTag();
            page.post(() -> safe(() -> moveRule(key, target)));
          } else if (e.getAction() == DragEvent.ACTION_DRAG_ENDED && !e.getResult())
            page.post(this::render);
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
    ScrollView scroll = findViewById(R.id.scroll);
    int position = scroll.getScrollY();
    render();
    scroll.post(() -> scroll.scrollTo(0, position));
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

  java.util.function.Consumer<Runnable> finishEdit;
  boolean restoring;

  @Override
  protected void onRestoreInstanceState(android.os.Bundle state) {
    restoring = true;
    try {
      super.onRestoreInstanceState(state);
    } finally {
      restoring = false;
    }
  }

  void editor() {
    Rule r =
        editing == 0
            ? null
            : Codec.rule(s.one("SELECT data FROM " + s.ruleList() + " WHERE id=?", editing));
    long id = duplicateMode ? 0 : editing;
    section(general, ic_tree);
    EditText title = field(name, r == null ? "" : r.name());
    Switch live = check(enabled, r != null && !duplicateMode && r.active());
    EditText order =
        field(
            priority,
            r == null ? s.count("SELECT coalesce(max(priority),-1)+1 FROM rules") : r.priority());
    section(if_label, ic_search);
    EditText term = field(query, r == null ? "" : r.query());
    Spinner mode = select(method, array(R.array.methods), r == null ? o.mode() : r.mode());
    Switch exact = check(sensitive, r == null ? o.sensitive() : r.sensitive());
    EditText from = field(sender, r == null ? "" : r.sender());
    section(then_label, ic_plane);
    EditText dest = field(number, r == null ? "" : r.number());
    EditText msg = field(body, r == null ? "" : r.body());
    TextView counter = messageCounter;
    int selected = r == null ? o.sim() : r.sim();
    Sims subscription =
        radio.has(android.Manifest.permission.READ_PHONE_STATE) ? new Sims(selected) : null;
    section(delivery, ic_clock);
    EditText delay = field(cooldown, r == null ? o.cooldown() : r.cooldown());
    TextView size = counter;
    class AutoSave {
      Rule previous = id == 0 ? null : r;
      long key = id;
      String approved = r != null && r.active() && r.premium() ? r.number() : "";
      Rule candidate;
      boolean pending;

      void update() {
        int[] length =
            android.telephony.SmsMessage.calculateLength(msg.getText().toString(), false);
        int parts = Math.max(1, length[0]);
        int capacity = length[1] + length[2];
        size.setText(
            parts > 1
                ? getString(sms_multi, length[1], capacity, parts)
                : getString(sms_single, length[1], Math.max(1, capacity)));
        String phone = Rule.normalize(dest.getText().toString());
        String search = term.getText().toString();
        String label = title.getText().toString().trim();
        boolean risky = Rule.risk(phone) && !phone.equals(approved);
        try {
          candidate =
              new Rule(
                  label,
                  search,
                  phone,
                  msg.getText().toString(),
                  live.isChecked() && !risky,
                  mode.getSelectedItemPosition(),
                  exact.isChecked(),
                  number(order),
                  from.getText().toString().trim(),
                  subscription == null ? selected : subscription.id(),
                  number(delay),
                  Rule.risk(phone));
        } catch (IllegalArgumentException ex) {
          candidate = null;

          return;
        }
        // Never dispatch to a partially typed destination while editing a live rule.
        if (!candidate.equals(previous) && candidate.active()) pending = true;
        Rule next = pending ? candidate.changed(false, candidate.priority()) : candidate;
        if (!next.equals(previous)) {

          s.tx(
              () -> {
                if (key != 0) s.cancelRule(key);
                s.save(key, next);
                if (key == 0) key = s.id();
              });
          previous = next;
          editing = key;
          duplicateMode = false;
        }
      }

      void leave(Runnable done) {
        update();
        if (candidate == null) {
          String hint =
              !Rule.normalize(dest.getText().toString()).matches("[+]?[0-9]{2,15}")
                  ? t(bad_number)
                  : "";
          if (mode.getSelectedItemPosition() == 4) {
            try {
              new SafeRegex(term.getText().toString(), exact.isChecked());
            } catch (IllegalArgumentException ex) {
              hint = t(bad_regex);
            }
          }
          confirm((hint.isEmpty() ? "" : hint + "\n") + t(discard_invalid), done);
          return;
        }
        Runnable finish =
            () -> {
              Runnable commit =
                  () ->
                      safe(
                          () -> {
                            if (pending && candidate.active()) s.tx(() -> s.save(key, candidate));
                            done.run();
                            if (candidate.cooldown() >= 60
                                && candidate.cooldown()
                                    != (r == null ? o.cooldown() : r.cooldown())) warnDelay();
                          });
              if (pending && candidate.active() && loop(candidate, key))
                confirm(t(R.string.loop), commit);
              else commit.run();
            };
        if (live.isChecked() && !candidate.active()) {
          confirm(
              candidate.number() + "\n" + t(premium),
              () -> {
                approved = candidate.number();
                update();
                finish.run();
              });
        } else finish.run();
      }
    }
    AutoSave auto = new AutoSave();
    Runnable update = () -> safe(auto::update);
    finishEdit = done -> safe(() -> auto.leave(done));
    android.text.TextWatcher watcher =
        new android.text.TextWatcher() {
          public void beforeTextChanged(CharSequence t, int a, int b, int c) {}

          public void onTextChanged(CharSequence t, int a, int b, int c) {}

          public void afterTextChanged(android.text.Editable t) {
            if (!restoring) update.run();
          }
        };
    for (EditText f : new EditText[] {title, term, dest, msg, order, from, delay})
      f.addTextChangedListener(watcher);
    live.setOnClickListener(v -> update.run());
    exact.setOnClickListener(v -> update.run());
    watch(mode, update);
    if (subscription != null) watch(subscription.input, update);
    if (r != null) update.run();
    else size.setText(getString(sms_single, 0, 160));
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
