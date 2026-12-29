package org.smsautomation.app.database;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import android.os.*;
import java.util.*;
import org.smsautomation.app.backup.Codec;
import org.smsautomation.app.engine.*;

/** All writes, including storage moves, are serialized by the same process lock. */
public final class Store extends SQLiteOpenHelper {
  // Only application or device-protected application contexts are retained.
  @android.annotation.SuppressLint("StaticFieldLeak")
  private static Store instance;

  private static final String FILE = "automation.db";
  public final Context context;
  public final SQLiteDatabase db;
  private final long offset;
  private boolean attached;
  private static final String HISTORY = "private-history.db";

  // A single SQLite connection and rollback journal keep the two storage domains
  // transactionally consistent. No private file is opened before user unlock.
  private void attachHistory(Context app) {
    if (attached) return;
    db.execSQL("ATTACH DATABASE ? AS vault", new Object[] {app.getDatabasePath(HISTORY).getPath()});
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS vault.inactive(id INTEGER PRIMARY KEY,data TEXT,title TEXT)");
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS vault.completed(id INTEGER PRIMARY KEY,name TEXT,dest TEXT,body"
            + " TEXT)");
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS vault.history(id INTEGER PRIMARY KEY AUTOINCREMENT,ts"
            + " INTEGER,kind TEXT,name TEXT,dest TEXT,status TEXT,error TEXT,attempt INTEGER)");
    db.execSQL("CREATE INDEX IF NOT EXISTS vault.history_kind ON history(kind,id)");
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS unsealed ON outbox(id) WHERE dest<>'' AND status NOT IN"
            + " ('QUEUED','RETRY','REQUESTED')");
    db.execSQL("CREATE INDEX IF NOT EXISTS hidden ON rules(id) WHERE active=0 AND data<>''");
    // Only UI and manual operations use the joined views. Receivers read active rules directly.
    db.execSQL(
        "CREATE TEMP VIEW rule_list AS SELECT"
            + " r.id,r.priority,r.last,r.safetyLast,r.runs,coalesce(i.data,r.data)"
            + " data,coalesce(i.title,r.title) title FROM rules r LEFT JOIN vault.inactive i ON"
            + " i.id=r.id AND r.active=0");
    db.execSQL(
        "CREATE TEMP VIEW message_list AS SELECT"
            + " q.id,q.rule,q.status,q.error,q.attempt,q.due,coalesce(h.name,q.name)"
            + " name,coalesce(h.dest,q.dest) dest,coalesce(h.body,q.body) body FROM outbox q LEFT"
            + " JOIN vault.completed h ON h.id=q.id");
    db.execSQL(
        "CREATE TEMP TRIGGER dropInactive AFTER DELETE ON main.rules BEGIN DELETE FROM inactive"
            + " WHERE id=old.id; END");
    db.execSQL(
        "CREATE TEMP TRIGGER dropCompleted AFTER DELETE ON main.outbox BEGIN DELETE FROM completed"
            + " WHERE id=old.id; END");
    attached = true;
    tx(
        () -> {
          sql(
              "INSERT INTO vault.history(ts,kind,name,dest,status,error,attempt) SELECT"
                  + " ts,kind,name,dest,status,error,attempt FROM event_log ORDER BY id");
          sql("DELETE FROM event_log");
        });
  }

  private void protectHistory() {
    sql(
        "INSERT OR REPLACE INTO vault.inactive SELECT id,data,title FROM rules WHERE active=0 AND"
            + " data<>''");
    sql("UPDATE rules SET data='',title='' WHERE active=0 AND data<>''");
    String closed = "dest<>'' AND status NOT IN ('QUEUED','RETRY','REQUESTED')";
    sql(
        "INSERT OR REPLACE INTO vault.completed SELECT id,name,dest,body FROM outbox WHERE "
            + closed);
    sql("UPDATE outbox SET name='',dest='',body=NULL WHERE " + closed);
  }

  public String ruleList() {
    return attached ? "rule_list" : "rules";
  }

  public String messageList() {
    return attached ? "message_list" : "outbox";
  }

  public String history() {
    return attached ? "vault.history" : "event_log";
  }

  public void restoreManual(long msg) {
    if (!attached) return;
    sql(
        "UPDATE outbox SET name=(SELECT name FROM vault.completed WHERE id=?),dest=(SELECT dest"
            + " FROM vault.completed WHERE id=?),body=(SELECT body FROM vault.completed WHERE id=?)"
            + " WHERE id=?",
        msg,
        msg,
        msg,
        msg);
    sql("DELETE FROM vault.completed WHERE id=?", msg);
  }

  // Safety deadlines run on elapsed time. On a reboot start from the last recorded
  // tick plus current uptime, without giving credit for unverifiable time powered off.
  public long tick() {
    return offset + SystemClock.elapsedRealtime();
  }

  public long checkpoint() {
    long t = tick();
    put("tick", t);
    return t;
  }

  public long displayTime(long tick) {
    return System.currentTimeMillis() + tick - tick();
  }

  private Store(Context c) {
    this(c, FILE);
  }

  Store(Context c, String name) {
    super(c, name, null, 2);
    context = c;
    db = getWritableDatabase();
    long boot =
        android.provider.Settings.Global.getInt(
            c.getContentResolver(), android.provider.Settings.Global.BOOT_COUNT, -1);
    long high = stat("tick");
    long elapsed = SystemClock.elapsedRealtime();
    offset =
        high == 0
            ? System.currentTimeMillis() - elapsed
            : boot >= 0 && stat("boot") == boot ? Math.max(stat("offset"), high - elapsed) : high;
    tx(
        () -> {
          put("boot", boot);
          put("offset", offset);
          checkpoint();
        });
  }

  public static boolean unlocked(Context c) {
    return c.getSystemService(UserManager.class).isUserUnlocked();
  }

  public static boolean direct(Context c) {
    return c.createDeviceProtectedStorageContext()
        .getSharedPreferences("boot", 0)
        .getBoolean("direct", false);
  }

  public static synchronized Store get(Context c) {
    Context app = c.getApplicationContext();
    boolean early = direct(app);
    if (!early && !unlocked(app)) throw new IllegalStateException();
    if (instance == null) {
      Context target = early ? app.createDeviceProtectedStorageContext() : app;
      if (unlocked(app)) {
        Context other = early ? app : app.createDeviceProtectedStorageContext();
        if (other.getDatabasePath(FILE).exists()) {
          // An interrupted move is never allowed to start a second, empty queue.
          if (target.getDatabasePath(FILE).exists() || !target.moveDatabaseFrom(other, FILE))
            throw new IllegalStateException();
        }
      } else if (!target.getDatabasePath(FILE).exists()) throw new IllegalStateException();
      instance = new Store(target);
    }
    if (!instance.attached && unlocked(app) && (early || app.getDatabasePath(HISTORY).exists()))
      instance.attachHistory(app);
    return instance;
  }

  public static synchronized void move(Context c, boolean early) {
    Context app = c.getApplicationContext(), device = app.createDeviceProtectedStorageContext();
    if (!unlocked(app) || early == direct(app)) return;
    Store old = get(c);
    if (old.enabled()
        || old.count("SELECT count(*) FROM outbox WHERE status IN ('REQUESTED','RETRY','QUEUED')")
            > 0) throw new IllegalStateException();
    if (early) {
      old.attachHistory(app);
      // Rebuild the file before moving it so that freed pages do not carry old text.
      old.db.execSQL("VACUUM");
    }
    old.close();
    instance = null;
    Context target = early ? device : app;
    if (!target.moveDatabaseFrom(early ? app : device, FILE)) throw new IllegalStateException();
    if (!device.getSharedPreferences("boot", 0).edit().putBoolean("direct", early).commit())
      throw new IllegalStateException();
    get(c);
  }

  @Override
  public void onConfigure(SQLiteDatabase db) {
    db.setForeignKeyConstraintsEnabled(true);
  }

  @Override
  public void onCreate(SQLiteDatabase d) {
    d.execSQL(
        "CREATE TABLE automation_settings(id INTEGER PRIMARY KEY,enabled INTEGER NOT NULL,options"
            + " TEXT NOT NULL)");
    d.execSQL(
        "INSERT INTO automation_settings VALUES(1,0,?)",
        new Object[] {Codec.encode(Options.DEFAULT)});
    d.execSQL(
        "CREATE TABLE rules(id INTEGER PRIMARY KEY AUTOINCREMENT,data TEXT NOT NULL,title"
            + " TEXT,active INTEGER,priority INTEGER,created INTEGER,modified INTEGER,last INTEGER"
            + " DEFAULT 0,safetyLast INTEGER DEFAULT 0,runs INTEGER DEFAULT 0)");
    d.execSQL("CREATE INDEX ordering ON rules(active,priority,id)");
    d.execSQL(
        "CREATE TABLE received_events(id INTEGER PRIMARY KEY AUTOINCREMENT,fp TEXT UNIQUE,ts"
            + " INTEGER,sender TEXT,body TEXT,position INTEGER DEFAULT -1,cursorId INTEGER DEFAULT"
            + " 0,matched INTEGER DEFAULT 0)");
    d.execSQL(
        "CREATE TABLE outbox(id INTEGER PRIMARY KEY AUTOINCREMENT,event INTEGER,rule INTEGER,name"
            + " TEXT,dest TEXT,body TEXT,sim INTEGER,status TEXT,attempt INTEGER DEFAULT 0,due"
            + " INTEGER,error TEXT DEFAULT '',created INTEGER,UNIQUE(event,rule))");
    d.execSQL("CREATE INDEX due ON outbox(status,due)");
    d.execSQL(
        "CREATE TABLE send_attempts(id INTEGER PRIMARY KEY AUTOINCREMENT,msg INTEGER REFERENCES"
            + " outbox ON DELETE CASCADE,ts INTEGER,parts INTEGER,token TEXT UNIQUE)");
    d.execSQL(
        "CREATE TABLE message_parts(attempt INTEGER REFERENCES send_attempts ON DELETE CASCADE,part"
            + " INTEGER,sent INTEGER DEFAULT 0,delivered INTEGER DEFAULT 0,code INTEGER,PRIMARY"
            + " KEY(attempt,part))");
    d.execSQL("CREATE TABLE rate_events(ts INTEGER,segments INTEGER,digest TEXT,rule INTEGER)");
    d.execSQL("CREATE INDEX rate_window ON rate_events(ts)");
    d.execSQL(
        "CREATE TABLE event_log(id INTEGER PRIMARY KEY AUTOINCREMENT,ts INTEGER,kind TEXT,name"
            + " TEXT,dest TEXT,status TEXT,error TEXT,attempt INTEGER)");
    d.execSQL("CREATE INDEX events ON event_log(kind,id)");
    onUpgrade(d, 1, 2);
  }

  @Override
  public void onUpgrade(SQLiteDatabase d, int old, int next) {
    if (old == 1 && next == 2)
      d.execSQL("CREATE TABLE statistics(k TEXT PRIMARY KEY,v INTEGER NOT NULL)");
    else throw new SQLiteException("Unsupported migration");
  }

  public void tx(Runnable work) {
    boolean outer = !db.inTransaction();
    db.beginTransaction();
    try {
      work.run();
      if (outer && attached) protectHistory();
      db.setTransactionSuccessful();
    } finally {
      db.endTransaction();
    }
  }

  public void sql(String query, Object... params) {
    db.execSQL(query, params);
  }

  private static String[] args(Object[] values) {
    String[] result = new String[values.length];
    for (int i = 0; i < values.length; i++) result[i] = String.valueOf(values[i]);
    return result;
  }

  public Cursor rows(String query, Object... params) {
    return db.rawQuery(query, args(params));
  }

  public long count(String query, Object... params) {
    return DatabaseUtils.longForQuery(db, query, args(params));
  }

  public String one(String query, Object... params) {
    try (Cursor c = rows(query, params)) {
      return c.moveToFirst() ? c.getString(0) : "";
    }
  }

  public long id() {
    return count("SELECT last_insert_rowid()");
  }

  public Options options() {
    return Codec.options(one("SELECT options FROM automation_settings"));
  }

  public boolean enabled() {
    return count("SELECT enabled FROM automation_settings") == 1;
  }

  public void enable(boolean on) {
    tx(
        () -> {
          sql("UPDATE automation_settings SET enabled=?", on ? 1 : 0);
          if (!on) {
            try (Cursor pending =
                rows("SELECT name,dest,attempt FROM outbox WHERE status IN ('QUEUED','RETRY')")) {
              while (pending.moveToNext())
                log(
                    "CANCELLED",
                    pending.getString(0),
                    pending.getString(1),
                    "CANCELLED",
                    "",
                    pending.getInt(2));
            }
            sql(
                "UPDATE outbox SET status='CANCELLED',body=NULL WHERE status IN"
                    + " ('QUEUED','RETRY')");
            sql("UPDATE received_events SET body=NULL,sender=NULL");
          }
        });
  }

  public void set(Options o) {
    sql("UPDATE automation_settings SET options=?", Codec.encode(o));
  }

  public void save(long id, Rule r) {
    if (attached && id != 0) sql("DELETE FROM vault.inactive WHERE id=?", id);
    long now = System.currentTimeMillis();
    if (id == 0)
      sql(
          "INSERT INTO rules(data,title,active,priority,created,modified) VALUES(?,?,?,?,?,?)",
          Codec.encode(r),
          r.name(),
          r.active() ? 1 : 0,
          r.priority(),
          now,
          now);
    else
      sql(
          "UPDATE rules SET data=?,title=?,active=?,priority=?,modified=? WHERE id=?",
          Codec.encode(r),
          r.name(),
          r.active() ? 1 : 0,
          r.priority(),
          now,
          id);
  }

  public void cancelRule(long id) {
    sql(
        "UPDATE outbox SET status='CANCELLED',body=NULL WHERE rule=? AND status IN"
            + " ('QUEUED','RETRY')",
        id);
  }

  public long stat(String key) {
    return count("SELECT coalesce(max(v),0) FROM statistics WHERE k=?", key);
  }

  public void put(String key, long value) {
    sql("INSERT OR REPLACE INTO statistics VALUES(?,?)", key, value);
  }

  public void inc(String key) {
    put(key, stat(key) + 1);
    if (key.equals("relevant") || key.equals("FAILED") || key.equals("SENT")) {
      java.time.LocalDate now = java.time.LocalDate.now();
      for (boolean month : new boolean[] {false, true}) {
        String prefix = key + (month ? ".month" : ".day");
        long stamp = (month ? now.withDayOfMonth(1) : now).toEpochDay();
        put(prefix, period(key, now, month) + 1);
        put(prefix + ".date", stamp);
      }
    }
  }

  public long period(String key, java.time.LocalDate date, boolean month) {
    String prefix = key + (month ? ".month" : ".day");
    long stamp = (month ? date.withDayOfMonth(1) : date).toEpochDay();
    return stat(prefix + ".date") == stamp ? stat(prefix) : 0;
  }

  public void log(String kind, String name, String dest, String status, String error, int attempt) {
    long now = System.currentTimeMillis();
    put("activity", now);
    if (!error.isEmpty()) put("error", now);
    if (options().logging())
      sql(
          "INSERT INTO "
              + history()
              + "(ts,kind,name,dest,status,error,attempt) VALUES(?,?,?,?,?,?,?)",
          now,
          kind,
          context.isDeviceProtectedStorage() && !attached ? "" : name,
          context.isDeviceProtectedStorage() && !attached ? "" : dest,
          status,
          error,
          attempt);
  }

  public void maintain() {
    Options o = options();
    long now = System.currentTimeMillis();
    sql(
        "DELETE FROM "
            + history()
            + " WHERE ts<? OR id <= (SELECT id FROM "
            + history()
            + " ORDER BY id DESC LIMIT"
            + " 1 OFFSET ?)",
        now - o.retention() * 86400000L,
        o.records());
    sql("DELETE FROM received_events WHERE body IS NULL AND ts<?", tick() - 120000);
    sql("DELETE FROM rate_events WHERE ts<?", tick() - 86400000);
    sql(
        "DELETE FROM outbox WHERE status IN"
            + " ('CANCELLED','BLOCKED','UNKNOWN','DELIVERED','FAILED','UNCERTAIN') AND created<?",
        now - o.retention() * 86400000L);
  }
}
