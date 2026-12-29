package org.smsautomation.app.queue;

import static org.smsautomation.app.engine.Engine.Decision.*;
import static org.smsautomation.app.engine.Engine.Status.*;

import android.app.*;
import android.database.Cursor;
import android.os.*;
import android.telephony.SmsManager;
import java.util.*;
import org.smsautomation.app.backup.Codec;
import org.smsautomation.app.database.Store;
import org.smsautomation.app.engine.*;
import org.smsautomation.app.sms.Radio;

public final class Dispatch {
  private final Store s;
  private final Radio radio;
  private final Options options;
  private final java.util.function.LongConsumer planner;

  public Dispatch(Store s) {
    this(s, new Radio(s.context), ms -> RetryJob.schedule(s.context, ms));
  }

  public Dispatch(Store s, Radio radio, java.util.function.LongConsumer planner) {
    this.planner = planner;
    this.s = s;
    this.radio = radio;
    options = s.options();
  }

  private static long now() {
    return System.currentTimeMillis();
  }

  private void schedule(long ms) {
    planner.accept(ms);
  }

  public boolean receiving() {
    if (!s.enabled() || !radio.allowed()) {
      s.put("received", now());
      return false;
    }
    return true;
  }

  public void receive(String fp, String from, String text) {
    if (!receiving()) return;
    s.tx(
        () -> {
          s.put("received", now());
          s.maintain();
          s.sql(
              "INSERT OR IGNORE INTO received_events(fp,ts,sender,body) VALUES(?,?,?,?)",
              fp,
              s.checkpoint(),
              from,
              text);
        });
    // Persist first, so that a scheduling failure cannot discard the incoming action.
    try {
      schedule(60000);
    } catch (RuntimeException e) {
      s.log("error", "", "", "", "SCHEDULE", 0);
    }
  }

  private long used(long interval) {
    return s.count(
        "SELECT coalesce(sum(segments),0) FROM rate_events WHERE ts>?", s.tick() - interval);
  }

  private boolean allows(int n) {
    return options.allows(n, used(60000), used(3600000), used(86400000));
  }

  private boolean echo(String from, String text) {
    return s.count(
            "SELECT count(*) FROM rate_events WHERE ts>? AND digest=?",
            s.tick() - 600000,
            Engine.fingerprint(Rule.normalize(from), text))
        > 0;
  }

  public record Preview(String name, Rule rule, Engine.Decision result, int parts) {}

  public List<Preview> preview(String from, String text) {
    return preview(from, text, -1);
  }

  public List<Preview> preview(String from, String text, int simulatedSim) {
    List<Preview> list = new ArrayList<>();
    Engine engine = new Engine(options, from, text);
    int reserved = 0;
    try (Cursor c =
        s.rows("SELECT data,safetyLast FROM " + s.ruleList() + " ORDER BY priority,id")) {
      while (c.moveToNext()) {
        Rule r = Codec.rule(c.getString(0));
        Engine.Decision result = engine.check(r, s.tick() - c.getLong(1));
        int parts = radio.estimate(r.sim(), r.body());
        if (result == MATCH) {
          if (!s.enabled()) result = DISABLED;
          else if (!radio.allowed()) result = PERMISSION;
          else if (echo(from, text)) result = LOOP;
          else if (simulatedSim >= 0
              ? (r.sim() != -1 && r.sim() != simulatedSim)
              : radio.resolve(r.sim()) < 0) result = SIM;
          else if (!allows(reserved + parts)) result = LIMIT;
          else reserved += parts;
        }
        list.add(new Preview(r.name(), r, result, parts));
      }
    }
    return list;
  }

  // A batch and its cursor advance atomically. No external send in a DB transaction.
  private void evaluate(long event, long deadline) {
    try (Cursor e =
        s.rows(
            "SELECT sender,body,position,cursorId,matched FROM received_events WHERE id=?",
            event)) {
      if (!e.moveToFirst()) return;
      String from = e.getString(0), text = e.getString(1);
      Engine engine = new Engine(options, from, text);
      boolean loop = echo(from, text), matched = e.getInt(4) != 0;
      long priority = e.getLong(2), id = e.getLong(3);
      try (Cursor c =
          s.rows(
              "SELECT id,data,safetyLast,priority FROM rules WHERE active=1 AND (priority>? OR"
                  + " (priority=? AND id>?)) ORDER BY priority,id LIMIT 101",
              priority,
              priority,
              id)) {
        int batch = 0;
        while (c.moveToNext()) {
          if (batch++ >= 100 || SystemClock.elapsedRealtime() >= deadline) {
            s.sql(
                "UPDATE received_events SET position=?,cursorId=?,matched=? WHERE id=?",
                priority,
                id,
                matched ? 1 : 0,
                event);
            return;
          }
          id = c.getLong(0);
          priority = c.getLong(3);
          Rule r;
          try {
            r = Codec.rule(c.getString(1));
          } catch (IllegalArgumentException ex) {
            s.log("error", "", "", "", "INVALID", 0);
            continue;
          }
          Engine.Decision result = engine.check(r, s.tick() - c.getLong(2));
          if (result == INVALID) {
            s.log("error", r.name(), "", "", "INVALID", 0);
            continue;
          }
          if (result != MATCH && result != COOLDOWN) continue;
          if (!matched) {
            matched = true;
            s.inc("relevant");
            if (options.logging() && options.content() && Store.unlocked(s.context))
              ContentLog.add(s.context, from, text, options);
          }
          if (loop) result = LOOP;
          s.log("match", r.name(), r.number(), "", "", 0);
          s.sql(
              "INSERT OR IGNORE INTO outbox(event,rule,name,dest,body,sim,status,due,created)"
                  + " VALUES(?,?,?,?,?,?,'QUEUED',?,?)",
              event,
              id,
              r.name(),
              r.number(),
              r.body(),
              r.sim(),
              s.tick(),
              now());
          if (result != MATCH && s.count("SELECT changes()") == 1)
            state(s.id(), BLOCKED, result.name(), 0);
          if (options.first()) break;
        }
      }
      s.sql("UPDATE received_events SET body=NULL,sender=NULL WHERE id=?", event);
    }
  }

  private void state(long msg, Engine.Status status, String reason, long due) {
    try (Cursor c =
        s.rows("SELECT name,dest,attempt,status FROM " + s.messageList() + " WHERE id=?", msg)) {
      if (!c.moveToFirst() || status.name().equals(c.getString(3))) return;
      s.sql("UPDATE outbox SET status=?,error=?,due=? WHERE id=?", status.name(), reason, due, msg);
      if (status == SENT
          || status == UNKNOWN
          || status == DELIVERED
          || status == BLOCKED
          || status == CANCELLED) s.sql("UPDATE outbox SET body=NULL WHERE id=?", msg);
      if (status == FAILED || status == BLOCKED) s.inc(status.name());
      if ((status == SENT || status == DELIVERED || status == UNKNOWN)
          && !Arrays.asList("SENT", "UNKNOWN").contains(c.getString(3))) s.inc("SENT");
      s.log(status.name(), c.getString(0), c.getString(1), status.name(), reason, c.getInt(2));
    }
  }

  public void cancel(long msg) {
    s.tx(
        () -> {
          if (s.count(
                  "SELECT count(*) FROM outbox WHERE id=? AND status IN ('QUEUED','RETRY')", msg)
              > 0) state(msg, CANCELLED, "", 0);
        });
  }

  public void manual(long msg) {
    if (!s.enabled() || !radio.allowed()) throw new IllegalStateException();
    s.tx(
        () -> {
          if (s.count(
                  "SELECT count(*) FROM "
                      + s.messageList()
                      + " q JOIN rules r ON r.id=q.rule WHERE q.id=? AND"
                      + " q.status IN ('FAILED','UNCERTAIN') AND r.active=1 AND q.body IS NOT NULL",
                  msg)
              == 0) throw new IllegalStateException();
          s.restoreManual(msg);
          state(msg, QUEUED, "", s.tick());
        });
    schedule(0);
  }

  private void attempt(long msg) {
    try (Cursor c =
        s.rows(
            "SELECT dest,body,sim,rule,attempt FROM outbox WHERE id=? AND status IN"
                + " ('QUEUED','RETRY')",
            msg)) {
      if (!c.moveToFirst()) return;
      String dest = c.getString(0), body = c.getString(1);
      int sim = c.getInt(2), attempt = c.getInt(4);
      long rule = c.getLong(3);
      if (s.count("SELECT count(*) FROM rules WHERE id=? AND active=1", rule) != 1) {
        s.tx(() -> state(msg, CANCELLED, "OFF", 0));
        return;
      }
      if (!s.enabled() || !radio.allowed()) {
        s.tx(() -> state(msg, CANCELLED, "PERMISSION", 0));
        return;
      }
      int sub;
      try {
        sub = radio.resolve(sim);
      } catch (RuntimeException ex) {
        s.tx(() -> state(msg, FAILED, "SIM", 0));
        return;
      }
      if (sub < 0) {
        s.tx(() -> state(msg, FAILED, "SIM", 0));
        return;
      }
      ArrayList<String> parts;
      try {
        parts = radio.split(sub, body);
      } catch (RuntimeException ex) {
        s.tx(() -> state(msg, FAILED, "INVALID", 0));
        return;
      }
      String token = UUID.randomUUID().toString();
      s.tx(
          () -> {
            if (!allows(parts.size())) {
              state(msg, BLOCKED, "LIMIT", 0);
              return;
            }
            if ("RETRY".equals(s.one("SELECT status FROM outbox WHERE id=?", msg))
                && attempt >= options.attempts()) {
              state(msg, FAILED, "LIMIT", 0);
              return;
            }
            if (attempt > 0
                && !options.retry()
                && "RETRY".equals(s.one("SELECT status FROM outbox WHERE id=?", msg))) {
              state(msg, CANCELLED, "", 0);
              return;
            }
            long time = now(), tick = s.checkpoint();
            s.sql(
                "INSERT INTO rate_events VALUES(?,?,?,?)",
                tick,
                parts.size(),
                Engine.fingerprint(dest, body),
                rule);
            s.sql(
                "INSERT INTO send_attempts(msg,ts,parts,token) VALUES(?,?,?,?)",
                msg,
                time,
                parts.size(),
                token);
            long aid = s.id();
            for (int k = 0; k < parts.size(); k++)
              s.sql("INSERT INTO message_parts(attempt,part) VALUES(?,?)", aid, k);
            s.sql("UPDATE outbox SET attempt=attempt+1 WHERE id=?", msg);
            if (attempt == 0) {
              s.sql(
                  "UPDATE rules SET last=?,safetyLast=?,runs=runs+1 WHERE id=?", time, tick, rule);
              s.inc("actions");
              s.put("executed", time);
            }
            s.put("requested", time);
            state(msg, REQUESTED, "", tick + 600000);
          });
      if (!"REQUESTED".equals(s.one("SELECT status FROM outbox WHERE id=?", msg))) return;
      try {
        radio.send(sub, dest, parts, token);
      } catch (RuntimeException e) {
        s.tx(() -> state(msg, UNCERTAIN, "HANDOFF", 0));
      }
    }
  }

  public void callback(String token, int part, boolean delivery, int code) {
    s.tx(
        () -> {
          try (Cursor c =
              s.rows(
                  "SELECT a.id,q.id,q.attempt,q.status,a.parts FROM send_attempts a JOIN outbox q"
                      + " ON q.id=a.msg WHERE a.token=? AND a.id=(SELECT max(id) FROM send_attempts"
                      + " WHERE msg=q.id)",
                  token)) {
            if (!c.moveToFirst() || part < 0 || part >= c.getInt(4)) return;
            long aid = c.getLong(0), msg = c.getLong(1);
            Engine.Status previous = Engine.Status.valueOf(c.getString(3));
            if (previous != REQUESTED
                && previous != UNCERTAIN
                && previous != SENT
                && previous != UNKNOWN) return;
            if (delivery)
              s.sql(
                  "UPDATE message_parts SET delivered=?,sent=CASE WHEN ?=1 THEN 1 ELSE sent END"
                      + " WHERE attempt=? AND part=? AND delivered=0",
                  code,
                  code,
                  aid,
                  part);
            else {
              int result =
                  code == Activity.RESULT_OK
                      ? 1
                      : (code == SmsManager.RESULT_ERROR_NO_SERVICE
                              || code == SmsManager.RESULT_ERROR_RADIO_OFF)
                          ? 2
                          : 3;
              s.sql(
                  "UPDATE message_parts SET sent=?,code=? WHERE attempt=? AND part=? AND sent=0",
                  result,
                  code,
                  aid,
                  part);
            }
            if (s.count("SELECT changes()") == 0) return;
            try (Cursor p =
                s.rows(
                    "SELECT"
                        + " count(*),sum(sent=0),sum(sent=2),sum(sent=3),sum(delivered=1),sum(delivered=2),max(CASE"
                        + " WHEN sent>1 THEN code END) FROM message_parts WHERE attempt=?",
                    aid)) {
              p.moveToFirst();
              Engine.Status status =
                  Engine.combine(
                      p.getInt(0),
                      p.getInt(1),
                      p.getInt(2),
                      p.getInt(3),
                      p.getInt(4),
                      previous == UNCERTAIN);
              long delay = 0;
              String reason = p.isNull(6) ? "" : "SMS " + p.getInt(6);
              if (status == RETRY) {
                delay = options.delay(c.getInt(2));
                if (delay == 0 || !s.enabled() || previous == UNCERTAIN) status = FAILED;
              }
              if (status == SENT) {
                if (previous == UNKNOWN) return;
                delay = 86400000;
                if (p.getInt(5) > 0) {
                  status = UNKNOWN;
                  reason = "DELIVERY";
                }
              }
              state(msg, status, reason, delay == 0 ? 0 : s.checkpoint() + delay);
            }
          }
        });
  }

  public void run(long deadline) {
    run(deadline, () -> true);
  }

  public void run(long deadline, java.util.function.BooleanSupplier active) {
    s.tx(
        () -> {
          if (!radio.allowed() && s.enabled()) s.enable(false);
          s.maintain();
        });
    while (active.getAsBoolean() && SystemClock.elapsedRealtime() < deadline) {
      long msg =
          s.count(
              "SELECT coalesce(min(id),0) FROM outbox WHERE status IN"
                  + " ('QUEUED','RETRY','REQUESTED','SENT') AND due<=?",
              s.tick());
      if (msg > 0) {
        switch (s.one("SELECT status FROM outbox WHERE id=?", msg)) {
          case "REQUESTED" -> s.tx(() -> state(msg, UNCERTAIN, "TIMEOUT", 0));
          case "SENT" -> s.tx(() -> state(msg, UNKNOWN, "", 0));
          default -> attempt(msg);
        }
        continue;
      }
      long event =
          s.count("SELECT coalesce(min(id),0) FROM received_events WHERE body IS NOT NULL");
      if (event == 0 || !s.enabled()) break;
      s.tx(() -> evaluate(event, deadline));
    }
    if (!active.getAsBoolean()) return;
    if (s.count("SELECT count(*) FROM received_events WHERE body IS NOT NULL") > 0) schedule(0);
    else {
      long next =
          s.count(
              "SELECT coalesce(min(due),0) FROM outbox WHERE status IN"
                  + " ('QUEUED','RETRY','REQUESTED','SENT')");
      if (next > 0) schedule(next - s.tick());
    }
  }
}
