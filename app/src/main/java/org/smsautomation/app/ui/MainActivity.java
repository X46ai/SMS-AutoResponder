package org.smsautomation.app.ui;

import static org.smsautomation.app.R.color.*;
import static org.smsautomation.app.R.drawable.*;
import static org.smsautomation.app.R.string.*;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.database.*;
import android.database.sqlite.SQLiteDatabase;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.smsautomation.app.R;
import org.smsautomation.app.backup.*;
import org.smsautomation.app.database.Store;
import org.smsautomation.app.engine.*;
import org.smsautomation.app.queue.*;

public final class MainActivity extends Rules {
  private int screen = app_name, filterIndex;
  private static final String[] FILTERS = {
    "", "match", "SENT", "FAILED", "BLOCKED", "RETRY", "UNCERTAIN", "content"
  };

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    if (b != null) {
      screen = b.getInt("screen");
      editing = b.getLong("id");
      duplicateMode = b.getBoolean("copy");
      offset = b.getInt("offset");
      filterIndex = b.getInt("filter");
      byName = b.getBoolean("sort");
    }
    findViewById(R.id.back).setOnClickListener(v -> backPage());
    if (Build.VERSION.SDK_INT >= 33)
      getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::backPage);
    render();
    safe(
        () -> {
          if (s.count("SELECT count(*) FROM received_events WHERE body IS NOT NULL") > 0
              || s.count(
                      "SELECT count(*) FROM outbox WHERE status IN"
                          + " ('QUEUED','REQUESTED','RETRY','SENT')")
                  > 0) RetryJob.schedule(this, 0);
        });
  }

  @Override
  public void onResume() {
    super.onResume();
    if (screen == app_name && s != null) render();
  }

  @Override
  public void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    b.putInt("screen", screen);
    b.putLong("id", editing);
    b.putBoolean("copy", duplicateMode);
    b.putInt("offset", offset);
    b.putInt("filter", filterIndex);
    b.putBoolean("sort", byName);
  }

  // API 33+ uses the native dispatcher registered in onCreate. Older versions require this
  // fallback.
  @android.annotation.SuppressLint("GestureBackNavigation")
  @Override
  public void onBackPressed() {
    backPage();
  }

  private void backPage() {
    if (screen == app_name) finish();
    else go(screen == edit || screen == new_rule ? rules : app_name);
  }

  @Override
  void go(int id) {
    screen = id;
    offset = 0;
    render();
  }

  @Override
  void render() {
    safe(
        () -> {
          s = Store.get(this);
          o = s.options();
          s.maintain();
          if (s.enabled() && !radio.allowed()) s.enable(false);
          serial = 0;
          page.removeAllViews();
          chrome(screen);
          findViewById(R.id.create).setOnClickListener(v -> openRule(0, false));
          if (screen == more) extras();
          else if (screen == rules) listRules();
          else if (screen == edit || screen == new_rule) editor();
          else if (screen == test) simulate();
          else if (screen == settings) preferences();
          else if (screen == queue) messages();
          else if (screen == log) history();
          else if (screen == diagnostics) systemInfo();
          else if (screen == about) {
            card();
            heading(t(app_name));
            line(version, appVersion());
            text(t(privacy));
            text(t(risk));
          } else dashboard();
          ((ScrollView) findViewById(R.id.scroll)).scrollTo(0, 0);
        });
  }

  private String appVersion() {
    try {
      return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
    } catch (Exception ex) {
      return t(unknown);
    }
  }

  private void grant() {
    confirm(
        t(permission_info),
        () ->
            requestPermissions(
                new String[] {Manifest.permission.RECEIVE_SMS, Manifest.permission.SEND_SMS}, 1));
  }

  @Override
  public void onRequestPermissionsResult(int code, String[] p, int[] result) {
    super.onRequestPermissionsResult(code, p, result);
    render();
  }

  private void toggle() {
    Switch master = add(new Switch(this));
    if (screen == app_name) {
      String state = t(s.enabled() ? running : paused);
      int count = (int) s.count("SELECT count(*) FROM rules WHERE active=1");
      master.setText(getResources().getQuantityString(R.plurals.rule_count, count, state, count));
      master.setTextSize(16);
      master.setTextColor(getColor(s.enabled() ? accent : ink));
      master.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
      master.setCompoundDrawablesRelative(
          glyph(s.enabled() ? ic_tick : ic_warn, s.enabled() ? accent : muted, 24),
          null,
          null,
          null);
      master.setCompoundDrawablePadding(dp(8));
    } else master.setText(automation);
    master.setMinHeight(dp(48));
    master.setChecked(s.enabled());
    master.setOnClickListener(
        v ->
            safe(
                () -> {
                  boolean enable = !s.enabled();
                  master.setChecked(!enable);
                  if (enable && !radio.allowed()) {
                    grant();
                    return;
                  }
                  confirm(
                      t(enable ? risk : off_warning),
                      () -> {
                        s.enable(enable);
                        render();
                      });
                }));
    if (screen != app_name)
      line(
          status,
          t(
              !radio.allowed()
                  ? missing
                  : !s.enabled()
                      ? off
                      : s.count("SELECT count(*) FROM rules WHERE active=1") == 0
                          ? unconfigured
                          : on));
  }

  private void dashboard() {
    card();
    box.setBackground(rounded(s.enabled() ? mint : surface, 16));
    LinearLayout parent = box;
    box = row();
    toggle();
    box = parent;
    if (!radio.allowed()) button(permissions, this::grant);
    box = page;
    boolean monthly = prefs.getBoolean("monthly", false);
    LinearLayout period = row();
    label(period, t(today) + " /", 20, ink, true, false);
    TextView choice = label(period, t(monthly ? month : lifetime), 20, accent, true, false);
    choice.setMinHeight(dp(52));
    choice.setGravity(Gravity.CENTER_VERTICAL);
    choice.setPaintFlags(choice.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
    choice.setCompoundDrawablesRelative(null, null, glyph(ic_down, accent, 20), null);
    choice.setOnClickListener(
        v ->
            new AlertDialog.Builder(this)
                .setItems(
                    new String[] {t(lifetime), t(month)},
                    (d, i) -> {
                      prefs.edit().putBoolean("monthly", i == 1).apply();
                      render();
                    })
                .show());
    java.time.LocalDate date = java.time.LocalDate.now();
    java.time.ZoneId zone = java.time.ZoneId.systemDefault();
    long start = date.atStartOfDay(zone).toInstant().toEpochMilli();
    long firstDay = date.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli();
    String[] keys = {"relevant", "SENT", "", "FAILED"};
    int[] titles = {inbound, outbound, queue, failures};
    int[] icons = {ic_mail, ic_plane, ic_clock, ic_warn};
    int[] colors = {ink, accent, blue, danger};
    LinearLayout pair = null;
    boolean compact =
        getResources().getConfiguration().screenWidthDp < 360
            || getResources().getConfiguration().fontScale > 1.15f;
    for (int i = 0; i < 4; i++) {
      if (i % 2 == 0 || compact) pair = row();
      String k = keys[i];
      long a = i == 2 ? waiting(start) : s.period(k, date, false);
      long b =
          i == 2 ? waiting(monthly ? firstDay : 0) : monthly ? s.period(k, date, true) : s.stat(k);
      LinearLayout tile = new LinearLayout(this);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
      lp.setMargins(dp(3), dp(4), dp(3), dp(4));
      pair.addView(tile, lp);
      tile.setBackgroundResource(R.drawable.card);
      tile.setGravity(Gravity.CENTER_VERTICAL);
      tile.setPadding(dp(6), dp(9), dp(4), dp(9));
      label(tile, "", 12, ink, false, false)
          .setCompoundDrawables(glyph(icons[i], colors[i], 23), null, null, null);
      LinearLayout column = new LinearLayout(this);
      column.setOrientation(LinearLayout.VERTICAL);
      tile.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
      label(column, t(titles[i]), 14, muted, false, false);
      android.text.SpannableString numbers = new android.text.SpannableString(a + " / " + b);
      int split = String.valueOf(a).length();
      numbers.setSpan(new android.text.style.RelativeSizeSpan(.72f), split, numbers.length(), 0);
      numbers.setSpan(
          new android.text.style.ForegroundColorSpan(getColor(muted)), split, numbers.length(), 0);
      TextView count = label(column, "", 22, ink, true, false);
      count.setText(numbers);
      count.setPadding(dp(5), 0, 0, dp(4));
      int target = i == 2 ? queue : log;
      int filter = i == 3 ? 3 : i == 1 ? 2 : 0;
      tile.setOnClickListener(
          v -> {
            filterIndex = filter;
            go(target);
          });
    }
    LinearLayout recentRow = row();
    recentRow.setPadding(0, dp(12), 0, 0);
    label(recentRow, t(recent), 19, ink, true, true);
    TextView all = label(recentRow, t(all_events), 16, accent, true, false);
    all.setGravity(Gravity.CENTER);
    all.setMinHeight(dp(48));
    all.setOnClickListener(
        v -> {
          filterIndex = 0;
          go(log);
        });
    try (Cursor c =
        s.rows(
            "SELECT ts,kind,name FROM "
                + s.history()
                + " WHERE kind NOT IN ('match','REQUESTED') ORDER BY id DESC LIMIT 4")) {
      if (c.getCount() == 0) text(t(empty));
      while (c.moveToNext()) {
        String kind = c.getString(1);
        boolean success = kind.equals("SENT") || kind.equals("DELIVERED");
        boolean issue =
            kind.equals("FAILED")
                || kind.equals("BLOCKED")
                || kind.equals("error")
                || kind.equals("UNCERTAIN");
        LinearLayout l = row();
        TextView entry = label(l, c.getString(2) + "\n" + status(kind), 16, ink, false, true);
        entry.setCompoundDrawablesRelative(
            glyph(
                success ? ic_tick : issue ? ic_warn : ic_clock,
                success ? accent : issue ? danger : muted,
                22),
            null,
            null,
            null);
        long ts = c.getLong(0);
        label(
            l,
            ts >= start
                ? android.text.format.DateFormat.getTimeFormat(this).format(new Date(ts))
                : android.text.format.DateFormat.getDateFormat(this).format(new Date(ts)),
            13,
            muted,
            false,
            false);
      }
    }
  }

  private long waiting(long since) {
    return s.count(
        "SELECT count(*) FROM outbox WHERE status IN ('QUEUED','RETRY','REQUESTED') AND created>=?",
        since);
  }

  private void extras() {
    card();
    for (int id : new int[] {test, queue, settings, diagnostics, about}) button(id, () -> go(id));
    card();
    line(permissions, t(radio.allowed() ? available : missing));
    line(active, s.count("SELECT count(*) FROM rules WHERE active=1"));
    line(inactive, s.count("SELECT count(*) FROM rules WHERE active=0"));
    line(relevant, s.stat("relevant"));
    line(actions, s.stat("actions"));
    for (String k : new String[] {"SENT", "FAILED", "BLOCKED"}) text(status(k) + "   " + s.stat(k));
    line(last, time(s.stat("activity")));
    text(t(stats_help));
    button(refresh, this::render);
  }

  private void systemInfo() {
    card();
    line(platform, Build.VERSION.RELEASE + " / " + Build.VERSION.SDK_INT);
    line(version, appVersion());
    for (String p :
        new String[] {
          Manifest.permission.RECEIVE_SMS,
          Manifest.permission.SEND_SMS,
          Manifest.permission.READ_PHONE_STATE
        })
      text(p.substring(p.lastIndexOf('.') + 1) + " · " + t(radio.has(p) ? available : missing));
    line(automation, yes(s.enabled()));
    line(active, s.count("SELECT count(*) FROM rules WHERE active=1"));
    line(support, t(radio.supported() ? available : restriction));
    line(sim, radio.sims().isEmpty() ? t(unknown) : radio.sims().values());
    int sub = radio.resolve(-1);
    line(default_sim, sub < 0 ? t(unconfigured) : "#" + sub);
    line(
        battery,
        yes(
            !getSystemService(PowerManager.class)
                .isIgnoringBatteryOptimizations(getPackageName())));
    line(direct, yes(Store.direct(this)));
    line(unlocked, yes(Store.unlocked(this)));
    card();
    line(received, time(s.stat("received")));
    line(last_run, time(s.stat("executed")));
    line(requested, time(s.stat("requested")));
    line(
        failure,
        time(s.stat("error"))
            + " "
            + status(
                s.one(
                    "SELECT error FROM "
                        + s.history()
                        + " WHERE error<>'' ORDER BY id DESC LIMIT 1")));
    line(
        pending,
        s.count("SELECT count(*) FROM outbox WHERE status IN ('RETRY','QUEUED','REQUESTED')"));
    text(t(limitations));
    button(refresh, this::render);
  }

  private void preferences() {
    card();
    toggle();
    if (!radio.has(Manifest.permission.READ_PHONE_STATE))
      button(
          phone,
          () ->
              confirm(
                  t(phone_info),
                  () ->
                      requestPermissions(new String[] {Manifest.permission.READ_PHONE_STATE}, 2)));
    CheckBox firstBox = check(first, o.first());
    heading(t(defaults));
    Spinner methodInput = select(method, array(R.array.methods), o.mode());
    CheckBox exact = check(sensitive, o.sensitive());
    Sims subs = new Sims(o.sim());
    EditText wait = field(cooldown, o.cooldown());
    card();
    CheckBox retryBox = check(auto_retry, o.retry());
    EditText max = field(attempts, o.attempts()), interval = field(delays, o.delays());
    EditText m = field(minute, o.minute()), h = field(hour, o.hour()), d = field(day, o.day());
    card();
    CheckBox enabledLog = check(logging, o.logging()), full = check(content, o.content());
    EditText age = field(days, o.retention()), size = field(records, o.records());
    Spinner colors = select(theme, array(R.array.themes), prefs.getInt("theme", 0));
    button(
        save,
        () -> {
          Options changed =
              new Options(
                  firstBox.isChecked(),
                  methodInput.getSelectedItemPosition(),
                  exact.isChecked(),
                  subs.id(),
                  number(wait),
                  retryBox.isChecked(),
                  number(max),
                  interval.getText().toString(),
                  number(m),
                  number(h),
                  number(d),
                  enabledLog.isChecked(),
                  full.isChecked(),
                  number(age),
                  number(size));
          s.set(changed);
          if (getDatabasePath("transcript.db").exists()) {
            try (SQLiteDatabase db = ContentLog.open(this)) {
              ContentLog.prune(db, changed);
            }
          }
          if (!changed.retry())
            s.sql("UPDATE outbox SET status='CANCELLED',body=NULL WHERE status='RETRY'");
          prefs.edit().putInt("theme", colors.getSelectedItemPosition()).apply();
          toast(saved);
          recreate();
        });
    card();
    CheckBox boot = check(direct, Store.direct(this));
    boot.setOnClickListener(
        v -> {
          boot.setChecked(Store.direct(this));
          confirm(
              t(direct_info),
              () -> {
                Store.move(this, !Store.direct(this));
                render();
              });
        });
    button(export_rules, () -> exportFile(false));
    button(export_log, () -> exportFile(true));
    button(
        import_rules,
        () ->
            startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json")
                    .putExtra(Intent.EXTRA_LOCAL_ONLY, true),
                3));
    button(clear, this::wipeLog);
    button(diagnostics, () -> go(diagnostics));
    button(
        erase,
        () ->
            confirm(
                t(erase) + "?",
                () -> {
                  s.enable(false);
                  getSystemService(ActivityManager.class).clearApplicationUserData();
                }));
  }

  private void exportFile(boolean withLog) {
    confirm(
        t(sensitive_file),
        () ->
            startActivityForResult(
                new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json")
                    .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                    .putExtra(Intent.EXTRA_TITLE, "sms-autoresponder.json"),
                withLog ? 5 : 4));
  }

  @Override
  protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (result != RESULT_OK || data == null || data.getData() == null) return;
    new Thread(
            () -> {
              try {
                if (request == 3) {
                  try (InputStream input = getContentResolver().openInputStream(data.getData())) {
                    Codec.Import source = Backup.read(input);
                    runOnUiThread(() -> reviewImport(source));
                  }
                } else if (request == 4 || request == 5) {
                  try (OutputStream output =
                      getContentResolver().openOutputStream(data.getData(), "wt")) {
                    synchronized (Store.class) {
                      Backup.write(Store.get(this), output, request == 5);
                    }
                  }
                  runOnUiThread(() -> toast(done));
                }
              } catch (Exception e) {
                runOnUiThread(() -> toast(error));
              }
            })
        .start();
  }

  private void reviewImport(Codec.Import source) {
    if (isFinishing() || isDestroyed()) return;
    StringBuilder message =
        new StringBuilder(t(review)).append("\n").append(Codec.encode(source.options()));
    for (Rule r : source.rules())
      message
          .append("\n\n")
          .append(r.name())
          .append(" · ")
          .append(r.query())
          .append("\n")
          .append(r.number())
          .append(" → ")
          .append(r.body());
    new AlertDialog.Builder(this)
        .setMessage(message)
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(
            R.string.add,
            (a, i) ->
                safe(
                    () -> {
                      Backup.apply(s, source, false);
                      go(rules);
                    }))
        .setNeutralButton(
            replace,
            (a, i) ->
                confirm(
                    t(replace) + "?",
                    () -> {
                      Backup.apply(s, source, true);
                      go(rules);
                    }))
        .show();
  }

  private void wipeLog() {
    confirm(
        t(clear) + "?",
        () -> {
          s.sql("DELETE FROM " + s.history());
          try (SQLiteDatabase db = ContentLog.open(this)) {
            db.delete("transcript", null, null);
          }
          offset = 0;
          render();
        });
  }

  private void messages() {
    card();
    button(refresh, this::render);
    String where =
        " FROM "
            + s.messageList()
            + " WHERE status IN ('QUEUED','REQUESTED','RETRY','FAILED','UNCERTAIN')";
    try (Cursor c =
        s.rows(
            "SELECT id,name,dest,status,error,attempt,due,body"
                + where
                + " ORDER BY id DESC LIMIT ? OFFSET ?",
            PAGE,
            offset)) {
      while (c.moveToNext()) {
        long id = c.getLong(0);
        String state = c.getString(3);
        card();
        heading(c.getString(1));
        text(c.getString(2) + " → " + c.getString(7));
        text(status(state) + " · " + status(c.getString(4)));
        line(retry_count, c.getInt(5));
        if (c.getLong(6) > 0) text(time(s.displayTime(c.getLong(6))));
        if (state.equals("QUEUED") || state.equals("RETRY"))
          button(
              cancel_send,
              () -> {
                new Dispatch(s).cancel(id);
                render();
              });
        if (state.equals("UNCERTAIN") || state.equals("FAILED"))
          button(
              retry,
              () ->
                  confirm(
                      t(retry_warning),
                      () -> {
                        new Dispatch(s).manual(id);
                        render();
                      }));
      }
    }
    pages(s.count("SELECT count(*)" + where));
  }

  private void history() {
    card();
    Spinner choice = select(filter, array(R.array.filters), filterIndex);
    button(
        refresh,
        () -> {
          filterIndex = choice.getSelectedItemPosition();
          go(log);
        });
    button(clear, this::wipeLog);
    if (filterIndex == 7) {
      try (SQLiteDatabase db = ContentLog.open(this)) {
        ContentLog.prune(db, o);
        try (Cursor c =
            db.rawQuery(
                "SELECT ts,sender,body FROM transcript ORDER BY id DESC LIMIT 20 OFFSET " + offset,
                null)) {
          while (c.moveToNext()) {
            card();
            text(time(c.getLong(0)));
            text(c.getString(1));
            text(c.getString(2));
          }
        }
        pages(DatabaseUtils.longForQuery(db, "SELECT count(*) FROM transcript", null));
      }
      return;
    }
    String k = FILTERS[filterIndex];
    try (Cursor c =
        s.rows(
            "SELECT ts,kind,name,dest,status,error,attempt FROM "
                + s.history()
                + " WHERE ?='' OR kind=?"
                + " ORDER BY id DESC LIMIT ? OFFSET ?",
            k,
            k,
            PAGE,
            offset)) {
      while (c.moveToNext()) {
        card();
        heading(status(c.getString(1)) + " · " + c.getString(2));
        text(time(c.getLong(0)) + " · " + c.getString(3));
        if (!c.getString(5).isEmpty()) text(status(c.getString(5)));
        line(retry_count, c.getInt(6));
      }
    }
    pages(s.count("SELECT count(*) FROM " + s.history() + " WHERE ?='' OR kind=?", k, k));
  }
}
