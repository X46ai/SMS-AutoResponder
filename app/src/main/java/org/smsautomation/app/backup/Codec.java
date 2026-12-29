package org.smsautomation.app.backup;

import java.util.*;
import org.json.*;
import org.smsautomation.app.engine.*;

public final class Codec {
  private static final String[] RULE =
      "name query number body active mode sensitive priority sender sim cooldown premium"
          .split(" ");
  private static final String[] CONFIG =
      "first mode sensitive sim cooldown retry attempts delays minute hour day logging content retention records"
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
        o.retention(),
        o.records());
  }

  private final JSONObject j;

  private Codec(String s, String[] keys) {
    try {
      j = new JSONObject(s);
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
        c.i("retention"),
        c.i("records"));
  }

  public record Import(Options options, List<Rule> rules) {}

  public static Import parse(String raw) throws JSONException {
    if (raw.length() > 8388608) throw new IllegalArgumentException();
    JSONObject root = new JSONObject(raw);
    if (!Integer.valueOf(1).equals(root.opt("schema"))) throw new IllegalArgumentException();
    Options o = options(root.getJSONObject("settings").toString());
    JSONArray array = root.getJSONArray("rules");
    List<Rule> rules = new ArrayList<>();
    for (int k = 0; k < array.length(); k++) {
      Rule r = rule(array.getJSONObject(k).toString());
      rules.add(r.changed(false, r.priority()));
    }
    return new Import(o, rules);
  }
}
