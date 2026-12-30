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
  private final ArrayList<Integer> trail = new ArrayList<>();
  private int screen = app_name, filterIndex;
  private static final String[] FILTERS = {
    "", "match", "SENT", "FAILED", "BLOCKED", "RETRY", "UNCERTAIN", "content", "RECEIVED"
  };

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    if (b != null) {
      trail.addAll(b.getIntegerArrayList("trail"));
      screen = b.getInt("screen");
      editing = b.getLong("id");
      duplicateMode = b.getBoolean("copy");
      offset = b.getInt("offset");
      filterIndex = b.getInt("filter");
    }
    findViewById(R.id.back).setOnClickListener(v -> backPage());
    if (Build.VERSION.SDK_INT >= 33)
      getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::backPage);
    render();
    if (!prefs.getBoolean("unusedTipSeen", false)) {
      new AlertDialog.Builder(this)
          .setTitle(unused_apps)
          .setMessage(unused_tip)
          .setPositiveButton(open_android, (d, i) -> unused())
          .setNegativeButton(android.R.string.ok, null)
          .setOnDismissListener(
              d -> {
                if (!isChangingConfigurations())
                  prefs.edit().putBoolean("unusedTipSeen", true).apply();
              })
          .show();
    }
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
    if ((screen == app_name || screen == log || screen == queue || screen == diagnostics)
        && s != null) render();
  }

  @Override
  public void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    b.putIntegerArrayList("trail", new ArrayList<>(trail));
    b.putInt("screen", screen);
    b.putLong("id", editing);
    b.putBoolean("copy", duplicateMode);
    b.putInt("offset", offset);
    b.putInt("filter", filterIndex);
  }

  // API 33+ uses the native dispatcher registered in onCreate. Older versions require this
  // fallback.
  @android.annotation.SuppressLint("GestureBackNavigation")
  @Override
  public void onBackPressed() {
    backPage();
  }

  private void backPage() {
    if (finishEdit != null) finishEdit.accept(this::popPage);
    else popPage();
  }

  private void popPage() {
    if (screen == app_name) finish();
    else {
      screen = trail.isEmpty() ? app_name : trail.remove(trail.size() - 1);
      offset = 0;
      render();
    }
  }

  @Override
  void go(int id) {
    if (id == rules || id == more || id == log || id == app_name) trail.clear();
    else if (id != screen && !(screen == edit && id == new_rule)) trail.add(screen);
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
          finishEdit = null;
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
            section(app_name, R.drawable.icon);
            line(version, appVersion());
            card();
            text(t(privacy));
            card();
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
      master.setTextColor(getColor(s.enabled() ? accent : danger));
      master.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
      master.setCompoundDrawablesRelative(
          glyph(s.enabled() ? ic_tick : ic_warn, s.enabled() ? accent : danger, 24),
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
  }

  private void dashboard() {
    card();
    box.setBackground(rounded(s.enabled() ? mint : rose, 16));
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
    String[] keys = {"RECEIVED", "SENT", "", "FAILED"};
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
      long a = i == 2 ? waiting() : s.logged(k, start);
      long b = i == 2 ? 0 : s.logged(k, monthly ? firstDay : 0);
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
      count.setText(i == 2 ? Long.toString(a) : numbers);
      count.setPadding(dp(5), 0, 0, dp(4));
      int target = i == 2 ? queue : log;
      int filter = i == 3 ? 3 : i == 1 ? 2 : 8;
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
        TextView entry =
            label(
                l,
                c.getString(2).isEmpty() ? status(kind) : c.getString(2) + "\n" + status(kind),
                16,
                ink,
                false,
                true);
        entry.setCompoundDrawablesRelative(
            glyph(
                success ? ic_tick : issue ? ic_warn : kind.equals("RECEIVED") ? ic_mail : ic_clock,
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

  private long waiting() {
    return s.count("SELECT count(*) FROM outbox WHERE status IN ('QUEUED','RETRY','REQUESTED')");
  }

  private void extras() {
    section(tools, ic_tree);
    link(test, ic_plane);
    link(queue, ic_clock);
    section(app_name, R.drawable.icon);
    link(settings, ic_gear);
    link(diagnostics, ic_search);
    link(about, ic_info);
  }

  private void permissionLine(int title, String permission) {
    if (radio.has(permission)) {
      line(title, t(available));
      return;
    }
    button(
            title,
            () -> {
              if (prefs.getBoolean(permission, false)
                  && !shouldShowRequestPermissionRationale(permission)) appSettings();
              else {
                prefs.edit().putBoolean(permission, true).apply();
                requestPermissions(new String[] {permission}, 12);
              }
            })
        .setText(getString(permission_missing, t(title)));
  }

  private void appSettings() {
    startActivity(
        new Intent(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.parse("package:" + getPackageName())));
  }

  private void unused() {
    if (Build.VERSION.SDK_INT >= 30) {
      try {
        startActivity(
            new Intent(
                Intent.ACTION_AUTO_REVOKE_PERMISSIONS,
                android.net.Uri.parse("package:" + getPackageName())));
        return;
      } catch (ActivityNotFoundException | SecurityException ignored) {
      }
    }
    appSettings();
  }

  void batterySettings() {
    try {
      startActivity(
          new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    } catch (ActivityNotFoundException | SecurityException e) {
      appSettings();
    }
  }

  void warnDelay() {
    if (!getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()))
      new AlertDialog.Builder(this)
          .setMessage(doze_info)
          .setPositiveButton(battery_menu, (d, i) -> batterySettings())
          .setNegativeButton(android.R.string.cancel, null)
          .show();
  }

  private void systemInfo() {
    section(diagnostics, ic_info);
    line(platform, Build.VERSION.RELEASE + " / " + Build.VERSION.SDK_INT);
    line(version, appVersion());
    section(permissions, ic_tick);
    permissionLine(inbound, Manifest.permission.RECEIVE_SMS);
    permissionLine(outbound, Manifest.permission.SEND_SMS);
    permissionLine(sim, Manifest.permission.READ_PHONE_STATE);
    text(t(unused_tip));
    button(open_android, this::unused);
    line(automation, yes(s.enabled()));
    line(active, s.count("SELECT count(*) FROM rules WHERE active=1"));
    line(inactive, s.count("SELECT count(*) FROM rules WHERE active=0"));
    section(sim, ic_bubble);
    line(support, t(radio.supported() ? available : restriction));
    if (radio.has(Manifest.permission.READ_PHONE_STATE))
      line(sim, radio.sims().isEmpty() ? t(unknown) : radio.sims().values());
    int sub = radio.resolve(-1);
    line(default_sim, sub < 0 ? t(unconfigured) : "#" + sub);
    line(
        battery,
        yes(
            !getSystemService(PowerManager.class)
                .isIgnoringBatteryOptimizations(getPackageName())));
    button(battery_menu, this::batterySettings);
    line(direct, yes(Store.direct(this)));
    line(unlocked, yes(Store.unlocked(this)));
    section(recent, ic_clock);
    line(
        actions,
        s.count("SELECT count(*) FROM " + s.history() + " WHERE kind='REQUESTED' AND attempt=1"));
    line(last, time(s.count("SELECT coalesce(max(ts),0) FROM " + s.history())));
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

  private void redrawSettings() {
    ScrollView view = findViewById(R.id.scroll);
    int position = view.getScrollY();
    render();
    view.post(() -> view.scrollTo(0, position));
  }

  private void setting(int id, int value, int min, int max, java.util.function.IntConsumer update) {
    setting(t(id), value, min, max, update);
  }

  private void setting(
      String label, int value, int min, int max, java.util.function.IntConsumer update) {
    LinearLayout l = row();
    label(l, label, 15, ink, false, true);
    TextView display = label(l, Integer.toString(value), 16, accent, true, false);
    display.setBackground(rounded(mint, 10));
    l.setMinimumHeight(dp(56));
    l.setOnClickListener(
        v -> {
          NumberPicker picker = new NumberPicker(this);
          picker.setMinValue(min);
          picker.setMaxValue(max);
          picker.setWrapSelectorWheel(false);
          picker.setValue(value);
          AlertDialog dialog =
              new AlertDialog.Builder(this)
                  .setTitle(label)
                  .setView(picker)
                  .setPositiveButton(
                      android.R.string.ok,
                      (d, i) -> {
                        picker.clearFocus();
                        safe(() -> update.accept(picker.getValue()));
                      })
                  .setNegativeButton(android.R.string.cancel, null)
                  .create();
          dialog.show();
        });
  }

  private void preferences() {
    section(general, ic_gear);
    toggle();
    Switch boot = check(direct, Store.direct(this));
    boot.setOnClickListener(
        v -> {
          boolean early = boot.isChecked();
          boot.setChecked(!early);
          Runnable move =
              () -> {
                try {
                  Store.move(this, early);
                } finally {
                  redrawSettings();
                }
              };
          if (early) confirm(t(direct_info), move);
          else safe(move);
        });
    Switch firstBox = check(first, o.first());
    section(defaults, ic_tree);
    Spinner methodInput = select(method, array(R.array.methods), o.mode());
    Switch exact = check(sensitive, o.sensitive());
    Sims subs = radio.has(Manifest.permission.READ_PHONE_STATE) ? new Sims(o.sim()) : null;
    if (!radio.has(Manifest.permission.READ_PHONE_STATE))
      button(
          phone,
          () ->
              confirm(
                  t(phone_info),
                  () ->
                      requestPermissions(new String[] {Manifest.permission.READ_PHONE_STATE}, 2)));
    int[] n = {o.cooldown(), o.attempts(), o.minute(), o.hour(), o.day(), o.retention()};
    int[] intervals = new int[9];
    String[] original = o.delays().split(",");
    for (int i = 0; i < intervals.length; i++)
      intervals[i] = Integer.parseInt(original[Math.min(i, original.length - 1)].trim());

    Switch retryBox = new Switch(this), enabledLog = new Switch(this), full = new Switch(this);
    Runnable apply =
        () -> {
          try {
            StringJoiner times = new StringJoiner(",");
            for (int i = 0; i < Math.max(original.length, n[1] - 1); i++)
              times.add(String.valueOf(intervals[i]));
            Options changed =
                new Options(
                    firstBox.isChecked(),
                    methodInput.getSelectedItemPosition(),
                    exact.isChecked(),
                    subs == null ? o.sim() : subs.id(),
                    n[0],
                    retryBox.isChecked(),
                    n[1],
                    times.toString(),
                    n[2],
                    n[3],
                    n[4],
                    enabledLog.isChecked(),
                    full.isChecked(),
                    n[5]);
            s.tx(
                () -> {
                  s.set(changed);
                  if (o.retry() && !changed.retry())
                    s.sql("UPDATE outbox SET status='CANCELLED',body=NULL WHERE status='RETRY'");
                });
            if (getDatabasePath("transcript.db").exists()) {
              try (SQLiteDatabase db = ContentLog.open(this)) {
                ContentLog.prune(db, changed);
              }
            }
          } finally {
            redrawSettings();
          }
        };
    setting(
        cooldown,
        n[0],
        0,
        2592000,
        v -> {
          n[0] = v;
          apply.run();
          if (v >= 60 && v != o.cooldown()) warnDelay();
        });
    section(delivery, ic_plane);
    option(retryBox, auto_retry, o.retry());
    if (o.retry()) {
      setting(
          attempts,
          n[1],
          1,
          10,
          v -> {
            n[1] = v;
            apply.run();
          });
      for (int i = 0; i < n[1] - 1; i++) {
        int index = i;
        setting(
            getString(delays, i + 2),
            intervals[i],
            1,
            1440,
            v -> {
              intervals[index] = v;
              apply.run();
              warnDelay();
            });
      }
    }
    section(limits, ic_clock);
    setting(
        minute,
        n[2],
        1,
        Math.min(60, n[3]),
        v -> {
          n[2] = v;
          apply.run();
        });
    setting(
        hour,
        n[3],
        n[2],
        Math.min(500, n[4]),
        v -> {
          n[3] = v;
          apply.run();
        });
    setting(
        day,
        n[4],
        n[3],
        2000,
        v -> {
          n[4] = v;
          apply.run();
        });
    section(log, ic_book);
    option(enabledLog, logging, o.logging());
    option(full, content, o.content());
    full.setEnabled(o.logging());
    setting(
        days,
        n[5],
        1,
        Integer.MAX_VALUE,
        v -> {
          n[5] = v;
          apply.run();
        });
    for (Switch cb : new Switch[] {firstBox, exact, retryBox, enabledLog, full})
      cb.setOnClickListener(
          v -> {
            safe(apply);
            if (cb == retryBox && cb.isChecked()) warnDelay();
          });
    watch(methodInput, apply);
    if (subs != null) watch(subs.input, apply);
    section(files, ic_bubble);
    button(export_rules, () -> chooseParts(7, this::exportFile));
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

  private void exportFile(int mask) {
    confirm(
        t(sensitive_file),
        () ->
            startActivityForResult(
                new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json")
                    .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                    .putExtra(Intent.EXTRA_TITLE, "sms-autoresponder.json"),
                100 + mask));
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
                } else if (request > 100 && request <= 107) {
                  try (OutputStream output =
                      getContentResolver().openOutputStream(data.getData(), "wt")) {
                    synchronized (Store.class) {
                      Backup.write(Store.get(this), output, request - 100);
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

  private void chooseParts(int available, java.util.function.IntConsumer done) {
    int[] mask = {available};
    List<String> names = new ArrayList<>();
    List<Integer> bits = new ArrayList<>();
    for (int bit : new int[] {1, 2, 4})
      if ((available & bit) != 0) {
        names.add(t(bit == 1 ? rules : bit == 2 ? settings : log));
        bits.add(bit);
      }
    boolean[] selected = new boolean[bits.size()];
    Arrays.fill(selected, true);
    AlertDialog dialog =
        new AlertDialog.Builder(this)
            .setTitle(components)
            .setMultiChoiceItems(
                names.toArray(new String[0]),
                selected,
                (d, i, on) -> {
                  if (on) mask[0] |= bits.get(i);
                  else mask[0] &= ~bits.get(i);
                  ((AlertDialog) d)
                      .getButton(DialogInterface.BUTTON_POSITIVE)
                      .setEnabled(mask[0] != 0);
                })
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(positive, (d, i) -> safe(() -> done.accept(mask[0])))
            .show();
  }

  private void reviewImport(Codec.Import source) {
    if (isFinishing() || isDestroyed()) return;
    chooseParts(
        source.mask(),
        mask -> {
          Codec.Import selection = source.select(mask);
          StringBuilder message = new StringBuilder(t(mask == 4 ? log : review));
          if ((mask & 1) != 0)
            for (Rule r : selection.rules())
              message
                  .append("\n\n")
                  .append(r.name())
                  .append(" · ")
                  .append(r.query())
                  .append("\n")
                  .append(r.number())
                  .append(" → ")
                  .append(r.body());
          if ((mask & 2) != 0) {
            Options cfg = selection.options();
            message
                .append("\n\n")
                .append(t(limits))
                .append("\n")
                .append(cfg.minute())
                .append(" / ")
                .append(cfg.hour())
                .append(" / ")
                .append(cfg.day())
                .append("\n")
                .append(t(content))
                .append(" · ")
                .append(yes(cfg.content()));
            if (selection.ui() != null && selection.ui().direct())
              message.append("\n").append(t(direct_info));
          }
          if ((mask & 4) != 0)
            message
                .append("\n\n")
                .append(t(log))
                .append(" · ")
                .append(selection.log().size())
                .append(" + ")
                .append(selection.transcript().size());
          AlertDialog.Builder b =
              new AlertDialog.Builder(this)
                  .setMessage(message)
                  .setNegativeButton(android.R.string.cancel, null);
          if ((mask & 5) != 0)
            b.setPositiveButton(add, (d, i) -> safe(() -> restore(selection, false, false)));
          b.setNeutralButton(
                  replace,
                  (d, i) -> {
                    if ((mask & 1) != 0 && selection.rules().stream().anyMatch(Rule::active)) {
                      new AlertDialog.Builder(this)
                          .setMessage(restore_states)
                          .setPositiveButton(
                              positive, (x, y) -> safe(() -> restore(selection, true, true)))
                          .setNeutralButton(
                              off, (x, y) -> safe(() -> restore(selection, true, false)))
                          .setNegativeButton(android.R.string.cancel, null)
                          .show();
                    } else safe(() -> restore(selection, true, false));
                  })
              .show();
        });
  }

  private void restore(Codec.Import selection, boolean replaceExisting, boolean activeRules) {
    Codec.Preferences ui = selection.ui();
    if (ui != null && ui.direct() != Store.direct(this)) {
      Store.move(this, ui.direct());
      s = Store.get(this);
    }
    Backup.apply(s, selection, replaceExisting, activeRules);
    if (ui != null)
      prefs.edit().putInt("theme", ui.theme()).putBoolean("monthly", ui.monthly()).apply();
    Runnable finish =
        () -> {
          toast(done);
          if (ui != null) recreate();
          else render();
        };
    if (ui != null && ui.enabled() && radio.allowed()) {
      new AlertDialog.Builder(this)
          .setMessage(t(running) + "?\n" + t(risk))
          .setNegativeButton(off, (d, i) -> finish.run())
          .setPositiveButton(
              on,
              (d, i) ->
                  safe(
                      () -> {
                        s.enable(true);
                        finish.run();
                      }))
          .setCancelable(false)
          .show();
    } else finish.run();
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
    section(queue, ic_clock);
    line(pending, waiting());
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
    section(log, ic_book);
    Spinner choice = select(filter, array(R.array.filters), filterIndex);
    watch(
        choice,
        () -> {
          filterIndex = choice.getSelectedItemPosition();
          offset = 0;
          render();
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
        heading(status(c.getString(1)) + (c.getString(2).isEmpty() ? "" : " · " + c.getString(2)));
        text(time(c.getLong(0)) + (c.getString(3).isEmpty() ? "" : " · " + c.getString(3)));
        if (!c.getString(5).isEmpty()) text(status(c.getString(5)));
        if (c.getInt(6) > 0) line(retry_count, c.getInt(6));
      }
    }
    pages(s.count("SELECT count(*) FROM " + s.history() + " WHERE ?='' OR kind=?", k, k));
  }
}
