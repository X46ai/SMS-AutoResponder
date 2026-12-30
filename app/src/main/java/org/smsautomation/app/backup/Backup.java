package org.smsautomation.app.backup;

import android.database.Cursor;
import android.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import org.smsautomation.app.database.Store;
import org.smsautomation.app.engine.*;
import org.smsautomation.app.queue.ContentLog;

public final class Backup {
  private static final int LIMIT = 8388608;

  public static Codec.Import read(InputStream input) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buffer = new byte[8192];
    for (int n; (n = input.read(buffer)) != -1; ) {
      if (out.size() + n > LIMIT) throw new IOException();
      out.write(buffer, 0, n);
    }
    String text =
        StandardCharsets.UTF_8
            .newDecoder()
            .decode(java.nio.ByteBuffer.wrap(out.toByteArray()))
            .toString();
    try (JsonReader reader = new JsonReader(new StringReader(text))) {
      verify(reader, 0);
      if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException();
    }
    return Codec.parse(text);
  }

  private static void verify(JsonReader reader, int depth) throws IOException {
    if (depth > 8) throw new IOException();
    switch (reader.peek()) {
      case BEGIN_OBJECT:
        reader.beginObject();
        HashSet<String> names = new HashSet<>();
        while (reader.hasNext()) {
          if (!names.add(reader.nextName())) throw new IOException();
          verify(reader, depth + 1);
        }
        reader.endObject();
        break;
      case BEGIN_ARRAY:
        reader.beginArray();
        while (reader.hasNext()) verify(reader, depth + 1);
        reader.endArray();
        break;
      default:
        reader.skipValue();
    }
  }

  // Stop reading an unbounded history before materialising the entire database.
  private static final class Budget {
    int remaining = LIMIT;

    void append(JSONArray target, JSONObject row) throws IOException {
      remaining -= row.toString().getBytes(StandardCharsets.UTF_8).length;
      if (remaining < 0) throw new IOException();
      target.put(row);
    }
  }

  public static void write(Store s, OutputStream stream, int mask) throws Exception {
    if (mask < 1 || mask > 7) throw new IllegalArgumentException();
    android.content.Context app = s.context.getApplicationContext();
    Budget budget = new Budget();
    JSONObject root = new JSONObject().put("schema", 2);
    if ((mask & 2) != 0) {
      android.content.SharedPreferences prefs = app.getSharedPreferences("ui", 0);
      root.put("settings", new JSONObject(Codec.encode(s.options())));
      root.put(
          "ui",
          new JSONObject()
              .put("theme", prefs.getInt("theme", 0))
              .put("monthly", prefs.getBoolean("monthly", false))
              .put("direct", Store.direct(app))
              .put("enabled", s.enabled()));
    }
    if ((mask & 1) != 0) {
      JSONArray rules = new JSONArray(), history = new JSONArray();
      try (Cursor c =
          s.rows(
              "SELECT l.data,r.created,r.modified,r.last,r.runs FROM "
                  + s.ruleList()
                  + " l JOIN rules r ON l.id=r.id ORDER BY r.priority,r.id")) {
        while (c.moveToNext()) {
          budget.append(rules, new JSONObject(c.getString(0)));
          budget.append(
              history,
              new JSONObject()
                  .put("created", c.getLong(1))
                  .put("modified", c.getLong(2))
                  .put("last", c.getLong(3))
                  .put("runs", c.getLong(4)));
        }
      }
      root.put("rules", rules).put("history", history);
    }
    if ((mask & 4) != 0) {
      JSONArray log = new JSONArray(), transcript = new JSONArray();
      try (Cursor c = s.rows("SELECT * FROM " + s.history() + " ORDER BY id")) {
        while (c.moveToNext()) {
          JSONObject row = new JSONObject();
          for (int i = 0; i < c.getColumnCount(); i++) row.put(c.getColumnName(i), c.getString(i));
          budget.append(log, row);
        }
      }
      try (android.database.sqlite.SQLiteDatabase db = ContentLog.open(app)) {
        ContentLog.prune(db, s.options());
        try (Cursor c = db.rawQuery("SELECT ts,sender,body FROM transcript ORDER BY id", null)) {
          while (c.moveToNext())
            budget.append(
                transcript,
                new JSONObject()
                    .put("ts", c.getLong(0))
                    .put("sender", c.getString(1))
                    .put("body", c.getString(2)));
        }
      }
      root.put("log", log).put("transcript", transcript);
    }
    byte[] data = root.toString().getBytes(StandardCharsets.UTF_8);
    if (data.length > LIMIT) throw new IOException();
    stream.write(data);
  }

  private static String identity(Rule r) {
    return Codec.encode(r.changed(false, 0));
  }

  public static int apply(Store s, Codec.Import source, boolean replace) {
    return apply(s, source, replace, false);
  }

  public static int apply(Store s, Codec.Import source, boolean replace, boolean restoreActive) {
    Set<String> seen = new HashSet<>();
    int[] added = {0};
    boolean logs = (source.mask() & 4) != 0;
    if (logs) {
      android.content.Context app = s.context.getApplicationContext();
      try (android.database.sqlite.SQLiteDatabase db = ContentLog.open(app)) {
        s.db.execSQL("ATTACH DATABASE ? AS archive", new Object[] {db.getPath()});
      }
    }
    try {
      s.tx(
          () -> {
            if ((source.mask() & 3) != 0) s.enable(false);
            if ((source.mask() & 1) != 0) {
              if (replace) s.sql("DELETE FROM rules");
              try (Cursor c = s.rows("SELECT data FROM " + s.ruleList())) {
                while (c.moveToNext()) seen.add(identity(Codec.rule(c.getString(0))));
              }
              for (int i = 0; i < source.rules().size(); i++) {
                Rule r = source.rules().get(i);
                if (!replace && !seen.add(identity(r))) continue;
                s.save(0, r.changed(restoreActive && r.active() && !r.premium(), r.priority()));
                if (!source.history().isEmpty()) {
                  Codec.History h = source.history().get(i);
                  s.sql(
                      "UPDATE rules SET created=?,modified=?,last=?,runs=? WHERE id=?",
                      h.created(),
                      h.modified(),
                      h.last(),
                      h.runs(),
                      s.id());
                }
                added[0]++;
              }
            }
            if (source.options() != null) s.set(source.options());
            if (logs) {
              if (replace) {
                s.sql("DELETE FROM " + s.history());
                s.sql("DELETE FROM archive.transcript");
              }
              for (Codec.Entry e : source.log())
                s.sql(
                    "INSERT INTO "
                        + s.history()
                        + "(ts,kind,name,dest,status,error,attempt) VALUES(?,?,?,?,?,?,?)",
                    e.ts(),
                    e.kind(),
                    e.name(),
                    e.dest(),
                    e.status(),
                    e.error(),
                    e.attempt());
              for (Codec.Transcript t : source.transcript())
                s.sql(
                    "INSERT INTO archive.transcript(ts,sender,body) VALUES(?,?,?)",
                    t.ts(),
                    t.sender(),
                    t.body());
            }
          });
    } finally {
      if (logs) s.db.execSQL("DETACH DATABASE archive");
    }
    return added[0];
  }
}
