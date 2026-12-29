package org.smsautomation.app.queue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import org.smsautomation.app.engine.Options;

/** The optional transcript never moves to device protected storage. */
public final class ContentLog {
  public static SQLiteDatabase open(Context c) {
    SQLiteDatabase db = c.getApplicationContext().openOrCreateDatabase("transcript.db", 0, null);
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS transcript(id INTEGER PRIMARY KEY, ts INTEGER, sender TEXT,"
            + " body TEXT)");
    return db;
  }

  public static void add(Context c, String from, String text, Options o) {
    try (SQLiteDatabase db = open(c)) {
      db.execSQL(
          "INSERT INTO transcript(ts,sender,body) VALUES(?,?,?)",
          new Object[] {System.currentTimeMillis(), from, text});
      prune(db, o);
    } catch (android.database.SQLException ignored) {
      /* Logging must not replay a message. */
    }
  }

  public static void prune(SQLiteDatabase db, Options o) {
    db.execSQL(
        "DELETE FROM transcript WHERE ts<? OR id <= (SELECT id FROM transcript ORDER BY id DESC"
            + " LIMIT 1 OFFSET ?)",
        new Object[] {System.currentTimeMillis() - 86400000L * o.retention(), o.records()});
  }
}
