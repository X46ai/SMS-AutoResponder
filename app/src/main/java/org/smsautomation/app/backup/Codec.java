package org.smsautomation.app.backup;

import java.util.*;
import org.json.*;
import org.smsautomation.app.engine.*;

public final class Codec {
  private static final String[] RULE =
      "name query number body active mode sensitive priority sender sim cooldown premium"
          .split(" ");
  private static final String[] CONFIG =
      "first mode sensitive sim cooldown retry attempts delays minute hour day logging content retention"
          .split(" ");

  private static String encode(String[] keys, Object... values) {
    JSONObject j = new JSONObject();
    try {
      for (int i = 0; i < keys.length; i++) j.put(keys[i], values[i]);
    } catch (JSONException e) {
      throw new IllegalArgumentException(e);
    }
    return j.toString();
  }

  public static String encode(Rule r) {
    return encode(
        RULE,
        r.name(),
        r.query(),
        r.number(),
        r.body(),
        r.active(),
        r.mode(),
        r.sensitive(),
        r.priority(),
        r.sender(),
        r.sim(),
        r.cooldown(),
        r.premium());
  }

  public static String encode(Options o) {
    return encode(
        CONFIG,
        o.first(),
        o.mode(),
        o.sensitive(),
        o.sim(),
        o.cooldown(),
        o.retry(),
        o.attempts(),
        o.delays(),
        o.minute(),
        o.hour(),
        o.day(),
        o.logging(),
        o.content(),
        o.retention());
  }

  private final JSONObject j;

  private Codec(String s, String[] keys) {
    try {
      j = new JSONObject(s);
      if (keys == CONFIG) j.remove("records");
      if (j.length() != keys.length) throw new IllegalArgumentException();
      for (String k : keys) if (!j.has(k)) throw new IllegalArgumentException();
    } catch (JSONException e) {
      throw new IllegalArgumentException(e);
    }
  }

  private int i(String key) {
    return (Integer) j.opt(key);
  }

  private String s(String key) {
    return (String) j.opt(key);
  }

  private boolean b(String key) {
    return (Boolean) j.opt(key);
  }

  public static Rule rule(String json) {
    Codec c = new Codec(json, RULE);
    return new Rule(
        c.s("name"),
        c.s("query"),
        c.s("number"),
        c.s("body"),
        c.b("active"),
        c.i("mode"),
        c.b("sensitive"),
        c.i("priority"),
        c.s("sender"),
        c.i("sim"),
        c.i("cooldown"),
        c.b("premium"));
  }

  public static Options options(String json) {
    Codec c = new Codec(json, CONFIG);
    return new Options(
        c.b("first"),
        c.i("mode"),
        c.b("sensitive"),
        c.i("sim"),
        c.i("cooldown"),
        c.b("retry"),
        c.i("attempts"),
        c.s("delays"),
        c.i("minute"),
        c.i("hour"),
        c.i("day"),
        c.b("logging"),
        c.b("content"),
        c.i("retention"));
  }

  public record Entry(
      long ts, String kind, String name, String dest, String status, String error, int attempt) {}

  public record Transcript(long ts, String sender, String body) {}

  public record History(long created, long modified, long last, long runs) {}

  public record Preferences(int theme, boolean monthly, boolean direct, boolean enabled) {}

  public record Import(
      Options options,
      List<Rule> rules,
      List<History> history,
      List<Entry> log,
      List<Transcript> transcript,
      Preferences ui,
      int mask) {
    public Import select(int parts) {
      if (parts == 0 || (parts & mask) != parts) throw new IllegalArgumentException();
      return new Import(
          (parts & 2) != 0 ? options : null,
          (parts & 1) != 0 ? rules : Collections.emptyList(),
          history,
          (parts & 4) != 0 ? log : Collections.emptyList(),
          (parts & 4) != 0 ? transcript : Collections.emptyList(),
          (parts & 2) != 0 ? ui : null,
          parts);
    }
  }

  private static String text(JSONObject row, String key, int max) throws JSONException {
    if (!(row.get(key) instanceof String value) || value.length() > max)
      throw new IllegalArgumentException();
    return value;
  }

  private static long number(JSONObject row, String key) throws JSONException {
    Object n = row.get(key);
    if (!(n instanceof Long || n instanceof Integer || n instanceof String))
      throw new IllegalArgumentException();
    long v = Long.parseLong(n.toString());
    if (v < 0) throw new IllegalArgumentException();
    return v;
  }

  public static Import parse(String raw) throws JSONException {
    if (raw.length() > 8388608) throw new IllegalArgumentException();
    JSONObject root = new JSONObject(raw);
    boolean legacy = Integer.valueOf(1).equals(root.opt("schema"));
    if (!legacy && !Integer.valueOf(2).equals(root.opt("schema")))
      throw new IllegalArgumentException();
    int mask =
        (root.has("rules") ? 1 : 0) | (root.has("settings") ? 2 : 0) | (root.has("log") ? 4 : 0);
    if (mask == 0 || legacy && (mask & 3) != 3) throw new IllegalArgumentException();
    Options config = (mask & 2) == 0 ? null : options(root.getJSONObject("settings").toString());
    Preferences prefs = null;
    if (root.has("ui")) {
      JSONObject u = root.getJSONObject("ui");
      int theme = (Integer) u.get("theme");
      if (config == null || theme < 0 || theme > 2) throw new IllegalArgumentException();
      prefs =
          new Preferences(
              theme,
              (Boolean) u.get("monthly"),
              (Boolean) u.get("direct"),
              (Boolean) u.get("enabled"));
    }
    List<Rule> rules = new ArrayList<>();
    List<History> stats = new ArrayList<>();
    if ((mask & 1) != 0) {
      JSONArray arr = root.getJSONArray("rules");
      for (int i = 0; i < arr.length(); i++) {
        Rule rule = rule(arr.getJSONObject(i).toString());
        rules.add(legacy ? rule.changed(false, rule.priority()) : rule);
      }
      if (root.has("history")) {
        JSONArray h = root.getJSONArray("history");
        if (h.length() != rules.size()) throw new IllegalArgumentException();
        for (int i = 0; i < h.length(); i++) {
          JSONObject row = h.getJSONObject(i);
          stats.add(
              new History(
                  number(row, "created"),
                  number(row, "modified"),
                  number(row, "last"),
                  number(row, "runs")));
        }
      }
    }
    List<Entry> events = new ArrayList<>();
    List<Transcript> transcripts = new ArrayList<>();
    if ((mask & 4) != 0) {
      JSONArray log = root.getJSONArray("log");
      for (int i = 0; i < log.length(); i++) {
        JSONObject e = log.getJSONObject(i);
        int tries = Math.toIntExact(number(e, "attempt"));
        String kind = text(e, "kind", 32);
        if (!kind.equals("RECEIVED") && !kind.equals("match") && !kind.equals("error"))
          Engine.Status.valueOf(kind);
        events.add(
            new Entry(
                number(e, "ts"),
                kind,
                text(e, "name", 256),
                text(e, "dest", 64),
                text(e, "status", 64),
                text(e, "error", 128),
                tries));
      }
      if (root.has("transcript")) {
        JSONArray transcript = root.getJSONArray("transcript");
        for (int i = 0; i < transcript.length(); i++) {
          JSONObject t = transcript.getJSONObject(i);
          transcripts.add(
              new Transcript(number(t, "ts"), text(t, "sender", 512), text(t, "body", 65536)));
        }
      }
    }
    return new Import(config, rules, stats, events, transcripts, prefs, mask);
  }
}
