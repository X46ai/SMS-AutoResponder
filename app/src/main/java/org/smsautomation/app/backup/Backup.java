package org.smsautomation.app.backup;

import android.database.Cursor;
import android.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import org.smsautomation.app.database.Store;
import org.smsautomation.app.engine.*;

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

  public static void write(Store s, OutputStream stream, boolean logs) throws Exception {
    JSONObject root =
        new JSONObject()
            .put("schema", 1)
            .put("settings", new JSONObject(Codec.encode(s.options())));
    JSONArray rules = new JSONArray();
    try (Cursor c = s.rows("SELECT data FROM " + s.ruleList() + " ORDER BY priority,id")) {
      while (c.moveToNext()) rules.put(new JSONObject(c.getString(0)));
    }
    root.put("rules", rules);
    if (logs) {
      JSONArray log = new JSONArray();
      try (Cursor c = s.rows("SELECT * FROM " + s.history() + " ORDER BY id")) {
        while (c.moveToNext()) {
          JSONObject row = new JSONObject();
          for (int i = 0; i < c.getColumnCount(); i++) row.put(c.getColumnName(i), c.getString(i));
          log.put(row);
        }
      }
      root.put("log", log);
    }
    byte[] data = root.toString().getBytes(StandardCharsets.UTF_8);
    if (data.length > LIMIT) throw new IOException();
    stream.write(data);
  }

  private static String identity(Rule r) {
    return Codec.encode(r.changed(false, 0));
  }

  public static int apply(Store s, Codec.Import source, boolean replace) {
    Set<String> seen = new HashSet<>();
    int[] added = {0};
    s.tx(
        () -> {
          s.enable(false);
          if (replace) s.sql("DELETE FROM rules");
          try (Cursor c = s.rows("SELECT data FROM " + s.ruleList())) {
            while (c.moveToNext()) seen.add(identity(Codec.rule(c.getString(0))));
          }
          for (Rule r : source.rules())
            if (seen.add(identity(r))) {
              s.save(0, r.changed(false, r.priority()));
              added[0]++;
            }
          Options o = source.options();
          s.set(
              new Options(
                  o.first(),
                  o.mode(),
                  o.sensitive(),
                  -1,
                  o.cooldown(),
                  o.retry(),
                  o.attempts(),
                  o.delays(),
                  o.minute(),
                  o.hour(),
                  o.day(),
                  o.logging(),
                  false,
                  o.retention(),
                  o.records()));
        });
    return added[0];
  }
}
