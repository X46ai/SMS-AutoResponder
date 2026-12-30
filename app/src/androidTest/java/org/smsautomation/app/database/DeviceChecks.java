package org.smsautomation.app.database;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.provider.Telephony;
import android.telephony.SmsManager;
import java.io.*;
import java.util.*;
import org.smsautomation.app.backup.*;
import org.smsautomation.app.engine.*;
import org.smsautomation.app.queue.Dispatch;
import org.smsautomation.app.receiver.SmsReceiver;
import org.smsautomation.app.sms.Radio;

public final class DeviceChecks {
  static final class Fake extends Radio {
    int calls;
    String token;
    boolean granted = true;

    Fake(Context c) {
      super(c);
    }

    @Override
    public boolean allowed() {
      return granted;
    }

    @Override
    public int resolve(int n) {
      return 1;
    }

    @Override
    public ArrayList<String> split(int id, String text) {
      return new ArrayList<>(Arrays.asList("A", "B"));
    }

    @Override
    public void send(int sub, String dest, ArrayList<String> parts, String key) {
      calls++;
      token = key;
      expect(dest.equals("+31600000001"));
      expect(parts.size() == 2);
    }
  }

  static void expect(boolean b) {
    if (!b) throw new AssertionError();
  }

  static void run(Dispatch d) {
    d.run(SystemClock.elapsedRealtime() + 15000);
  }

  // SMS-DELIVER with a fictitious address and UCS-2 data, passed directly to the parser.
  static byte[] pdu(String body) throws Exception {
    byte[] raw = body.getBytes("UTF-16BE");
    ByteArrayOutputStream data = new ByteArrayOutputStream();
    data.write(
        new byte[] {
          0, 4, 4, (byte) 0x91, 0x21, 0x43, 0, 8, 0x42, 0x10, 0x10, 0, 0, 0, 0, (byte) raw.length
        });
    data.write(raw);
    return data.toByteArray();
  }

  public static void check(Context c, String name) throws Exception {
    if (name.equals("storage")) {
      // Only exercise the real cross-context move on a pristine, disposable installation.
      expect(!c.getDatabasePath("automation.db").exists());
      expect(!c.createDeviceProtectedStorageContext().getDatabasePath("automation.db").exists());
      Store fresh = Store.get(c);
      expect(!fresh.enabled());
      fresh.put("marker", 123);
      fresh.enable(true);
      fresh.log("SENT", "", "", "SENT", "", 1);
      expect(fresh.logged("SENT", 0) == 1);
      fresh.sql("DELETE FROM " + fresh.history());
      expect(fresh.logged("SENT", 0) == 0);
      Rule inactive =
          new Rule(
              "private", "disabled", "0612345678", "private", false, 0, false, 2, "", -1, 0, false);
      fresh.save(0, inactive);
      fresh.log("match", "private", "0612345678", "", "", 0);
      fresh.sql(
          "INSERT INTO outbox(rule,name,dest,body,status,created)"
              + " VALUES(1,'private','0612345678','private','FAILED',?)",
          System.currentTimeMillis());
      Store.move(c, true);
      Store protectedDb = Store.get(c);
      expect(protectedDb.enabled());
      expect(protectedDb.one("SELECT data FROM rules WHERE id=1").isEmpty());
      expect(
          protectedDb
              .one("SELECT data FROM " + protectedDb.ruleList() + " WHERE id=1")
              .contains("private"));
      expect(protectedDb.count("SELECT count(*) FROM event_log") == 0);
      expect(protectedDb.count("SELECT count(*) FROM " + protectedDb.history()) == 1);
      expect(protectedDb.one("SELECT dest FROM outbox").isEmpty());
      expect(protectedDb.one("SELECT body FROM " + protectedDb.messageList()).equals("private"));
      protectedDb.tx(() -> protectedDb.save(1, inactive.changed(true, 0)));
      expect(protectedDb.one("SELECT data FROM rules WHERE id=1").contains("private"));
      protectedDb.tx(() -> protectedDb.save(1, inactive));
      expect(Store.direct(c) && Store.get(c).stat("marker") == 123);
      Store.move(c, false);
      expect(!Store.direct(c) && Store.get(c).stat("marker") == 123);
      Store normal = Store.get(c);
      expect(normal.one("SELECT title FROM " + normal.ruleList()).equals("private"));
      expect(normal.enabled());
      normal.enable(false);
      normal.sql("DELETE FROM rules");
      normal.sql("DELETE FROM outbox");
      expect(normal.count("SELECT count(*) FROM vault.inactive") == 0);
      expect(normal.count("SELECT count(*) FROM vault.completed") == 0);
      return;
    }
    String db = "isolated-" + UUID.randomUUID() + ".db";
    Fake fake = new Fake(c);
    try (Store s = new Store(c, db)) {
      expect(!s.enabled());
      s.enable(true);
      Rule rule =
          new Rule(
              "Alarm", "alarm actief", "+31600000001", "AB", true, 0, false, 2, "", -1, 0, false);
      s.save(0, rule);
      Dispatch d = new Dispatch(s, fake, ms -> {});
      if (name.equals("receiver")) {
        Intent intent = new Intent(Telephony.Sms.Intents.SMS_RECEIVED_ACTION);
        intent.putExtra("format", "3gpp");
        intent.putExtra("pdus", new Object[] {pdu("Ö ALARM AC"), pdu("TIEF 終")});
        SmsReceiver.Incoming incoming = SmsReceiver.parse(intent);
        expect(incoming.text().equals("Ö ALARM ACTIEF 終"));
        d.receive(incoming.key(), incoming.from(), incoming.text());
        run(d);
        expect(fake.calls == 1);
        return;
      }
      if (name.equals("cooldown")) {
        s.save(
            1,
            new Rule(
                "Alarm",
                "alarm actief",
                "+31600000001",
                "AB",
                true,
                0,
                false,
                2,
                "",
                -1,
                600,
                false));
        d.receive("one", "x", "alarm actief");
        d.receive("two", "x", "alarm actief");
        run(d);
        expect(fake.calls == 1 && s.logged("BLOCKED", 0) == 1);
        return;
      }
      if (name.equals("retry")) {
        d.receive("one", "x", "alarm actief");
        run(d);
        String previous = fake.token;
        d.callback(previous, 0, false, SmsManager.RESULT_ERROR_NO_SERVICE);
        d.callback(previous, 1, false, SmsManager.RESULT_ERROR_NO_SERVICE);
        run(d);
        expect(fake.calls == 1 && s.count("SELECT due FROM outbox") > s.tick());
        s.sql("UPDATE outbox SET due=0");
        run(d);
        expect(fake.calls == 2 && !previous.equals(fake.token));
        d.callback(previous, 0, false, Activity.RESULT_OK);
        expect(s.logged("SENT", 0) == 0 && s.count("SELECT sum(segments) FROM rate_events") == 4);
        return;
      }
      if (name.equals("priority")) {
        s.save(0, rule.changed(true, 0));
        s.set(new Options(true, 0, false, -1, 0, true, 4, "1,5,15", 5, 30, 100, true, false, 30));
        Dispatch first = new Dispatch(s, fake, ms -> {});
        first.receive("one", "x", "alarm actief");
        run(first);
        expect(fake.calls == 1 && s.count("SELECT rule FROM outbox") == 2);
        return;
      }
      if (name.equals("permissions")) {
        fake.granted = false;
        d.receive("key", "sender", "ALARM ACTIEF");
        run(d);
        expect(!s.enabled() && fake.calls == 0);
        return;
      }
      if (name.equals("rollback")) {
        try {
          s.tx(
              () -> {
                s.save(0, rule);
                throw new IllegalArgumentException();
              });
        } catch (IllegalArgumentException expected) {
          expect(s.count("SELECT count(*) FROM rules") == 1);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Backup.write(s, out, 3);
        Codec.Import data = Backup.read(new ByteArrayInputStream(out.toByteArray()));
        expect(Backup.apply(s, data, false) == 0);
        expect(Backup.apply(s, data, true) == 1);
        expect(!s.enabled() && s.count("SELECT sum(active) FROM rules") == 0);
        s.log("SENT", "Alarm", "+31600000001", "SENT", "", 1);
        for (int mask = 1; mask <= 7; mask++) {
          out.reset();
          Backup.write(s, out, mask);
          Codec.Import copy = Backup.read(new ByteArrayInputStream(out.toByteArray()));
          expect(copy.mask() == mask);
          if ((mask & 4) != 0) {
            expect(!copy.log().isEmpty());
            Backup.apply(s, copy.select(4), true);
            expect(s.count("SELECT count(*) FROM " + s.history()) == copy.log().size());
            expect(s.count("SELECT count(*) FROM rules") == 1);
          }
        }
        s.sql("DROP TABLE statistics");
        s.db.setVersion(1);
        return;
      }
      expect(d.preview("BANK", "ALARM ACTIEF").get(0).result() == Engine.Decision.MATCH);
      expect(s.count("SELECT count(*) FROM outbox") == 0);
      d.receive("key", "BANK", "ALARM ACTIEF ALARM ACTIEF");
      run(d);
      expect(fake.calls == 1);
      expect(s.logged("REQUESTED", 0) == 1);
      if (name.equals("partial")) {
        d.callback(fake.token, 0, false, Activity.RESULT_OK);
        d.callback(fake.token, 1, false, SmsManager.RESULT_ERROR_NO_SERVICE);
        expect(s.one("SELECT status FROM outbox").equals("UNCERTAIN"));
        run(d);
        expect(fake.calls == 1);
        return;
      }
      if (name.equals("resume")) {
        d.receive("another", "BANK", "alarm actief");
        try (Store restored = new Store(c, db)) {
          run(new Dispatch(restored, fake, ms -> {}));
          expect(fake.calls == 2 && restored.logged("REQUESTED", 0) == 2);
        }
        return;
      }
      if (name.equals("echo")) {
        s.save(0, new Rule("Echo", "AB", "0612345678", "echo", true, 1, true, 1, "", -1, 0, false));
        d.receive("echo", "+31600000001", "AB");
        run(d);
        expect(fake.calls == 1 && s.logged("BLOCKED", 0) == 1);
        return;
      }
      if (name.equals("queue")) {
        d.receive("key", "BANK", "ALARM ACTIEF");
        run(d);
        expect(fake.calls == 1);
        d.callback(fake.token, 1, false, Activity.RESULT_OK);
        d.callback(fake.token, 1, false, Activity.RESULT_OK);
        expect(s.logged("RECEIVED", 0) == 1);
        expect(s.logged("SENT", 0) == 0);
        d.callback(fake.token, 0, false, Activity.RESULT_OK);
        expect(s.logged("SENT", 0) == 1);
        d.callback(fake.token, 0, true, 1);
        d.callback(fake.token, 1, true, 1);
        expect(s.one("SELECT status FROM outbox").equals("DELIVERED"));
        expect(s.logged("SENT", 0) == 1);
      } else if (name.equals("limits")) {
        d.receive("key2", "BANK", "ALARM ACTIEF");
        run(d);
        d.receive("key3", "BANK", "ALARM ACTIEF");
        run(d);
        expect(fake.calls == 2 && s.logged("BLOCKED", 0) == 1);
      } else if (name.equals("timeouts")) {
        s.sql("UPDATE outbox SET due=0");
        run(d);
        expect(s.one("SELECT status FROM outbox").equals("UNCERTAIN"));
        expect(fake.calls == 1);
      } else if (name.equals("callbacks")) {
        expect(
            !Radio.callback(c, fake.token, 0, false)
                .equals(Radio.callback(c, fake.token, 1, false)));
        expect(
            !Radio.callback(c, fake.token, 0, false)
                .equals(Radio.callback(c, fake.token, 0, true)));
        d.callback(fake.token, 0, false, SmsManager.RESULT_ERROR_NO_SERVICE);
        d.callback(fake.token, 1, false, SmsManager.RESULT_ERROR_RADIO_OFF);
        expect(s.one("SELECT status FROM outbox").equals("RETRY"));
        s.enable(false);
        expect(s.one("SELECT status FROM outbox").equals("CANCELLED"));
      }
    } finally {
      try (Store reopened = new Store(c, db)) {
        expect(reopened.db.getVersion() == 2);
        reopened.logged("REQUESTED", 0);
      } finally {
        c.deleteDatabase(db);
      }
    }
  }
}
