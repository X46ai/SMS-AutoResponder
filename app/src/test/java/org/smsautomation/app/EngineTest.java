package org.smsautomation.app;

import static org.junit.Assert.*;
import static org.smsautomation.app.engine.Engine.Decision.*;
import static org.smsautomation.app.engine.Engine.Status.*;

import java.util.*;
import org.junit.Test;
import org.smsautomation.app.backup.Codec;
import org.smsautomation.app.engine.*;

public class EngineTest {
  private static Rule rule(String q, int mode, boolean sensitive) {
    return new Rule(
        "Alarm",
        q,
        "+31 (6) 00000001",
        "Alarm ontvangen",
        true,
        mode,
        sensitive,
        2,
        "",
        -1,
        0,
        false);
  }

  private static Rule alarm() {
    return rule("ALARM ACTIEF", 0, false);
  }

  @Test
  public void contains() {
    assertTrue(alarm().matches("Installatie 04 - ALARM ACTIEF - Zone 2"));
    assertTrue(alarm().matches("alarm actief"));
    assertFalse(alarm().matches(""));
  }

  @Test
  public void exact() {
    assertTrue(rule("sms", 1, false).matches("SMS"));
    assertFalse(rule("sms", 1, false).matches(" SMS"));
  }

  @Test
  public void prefix() {
    assertTrue(rule("A", 2, true).matches("Alarm"));
    assertFalse(rule("A", 2, true).matches("alarm"));
  }

  @Test
  public void suffix() {
    assertTrue(rule("é", 3, false).matches("CAFÉ"));
    assertFalse(rule("é", 3, false).matches("Élan"));
  }

  @Test
  public void unicode() {
    Locale original = Locale.getDefault();
    try {
      Locale.setDefault(Locale.forLanguageTag("tr"));
      assertTrue(rule("ÄIالعربية🌍", 0, false).matches("äiالعربية🌍"));
    } finally {
      Locale.setDefault(original);
    }
  }

  @Test
  public void nfa() {
    assertTrue(rule("^(alarm|panic)\\s+[a-z]\\d+$", 4, false).matches("ALARM B12"));
    assertFalse(rule("^(alarm|panic)\\s+[a-z]\\d+$", 4, false).matches("xALARM B12"));
    assertTrue(new SafeRegex("💡.?[^0-9]*$", true).find("123💡ab"));
    assertTrue(new SafeRegex("[A-Z]*\\d?", true).find(""));
  }

  @Test
  public void invalidPatterns() {
    for (String invalid :
        new String[] {"", "[", "(a", "a{2}", "\\1", "(?=a)", "a|", "[z-a]", "*", "x".repeat(513)})
      assertThrows(IllegalArgumentException.class, () -> new SafeRegex(invalid, true));
  }

  @Test(timeout = 3000)
  public void adversarial() {
    assertFalse(new SafeRegex("^(a+)+b$", true).find("a".repeat(30000)));
  }

  @Test
  public void blank() {
    assertThrows(IllegalArgumentException.class, () -> rule("   ", 0, false));
  }

  @Test
  public void arbitrarySender() {
    for (String from : new String[] {"BANK", "+31612345678", "0123456", ""})
      assertEquals(MATCH, new Engine(Options.DEFAULT, from, "alarm actief").check(alarm(), 0));
  }

  @Test
  public void senderCooldown() {
    Rule r = new Rule("x", "x", "0612345678", "ok", true, 0, false, 1, "BANK", -1, 60, false);
    assertEquals(FILTER, new Engine(Options.DEFAULT, "BANK1", "x").check(r, 60000));
    Engine e = new Engine(Options.DEFAULT, "bank", "x");
    assertEquals(COOLDOWN, e.check(r, 59999));
    assertEquals(MATCH, e.check(r, 60000));
  }

  @Test
  public void first() {
    Engine e =
        new Engine(
            new Options(true, 0, false, -1, 0, true, 4, "1,5,15", 5, 30, 100, true, false, 30),
            "",
            "alarm actief");
    assertEquals(OFF, e.check(alarm().changed(false, 0), 0));
    assertEquals(MATCH, e.check(alarm().changed(true, 1), 0));
    assertEquals(LOWER, e.check(alarm().changed(true, 2), 0));
  }

  @Test
  public void all() {
    Engine e = new Engine(Options.DEFAULT, "", "ALARM ACTIEF ALARM ACTIEF");
    assertEquals(MATCH, e.check(alarm(), 0));
    assertEquals(MATCH, e.check(rule("ACTIEF", 0, false), 0));
  }

  @Test
  public void number() {
    assertEquals("+31600000001", alarm().number());
    assertTrue(Rule.risk("090012345"));
    assertTrue(Rule.risk("1234"));
    for (String n : new String[] {"", "5555", "*21#", "+1+2", "A", " ", "+1234567890123456"})
      assertThrows(
          IllegalArgumentException.class,
          () -> new Rule("a", "a", n, "a", true, 0, false, 0, "", -1, 0, false));
  }

  @Test
  public void limits() {
    Options o = Options.DEFAULT;
    assertTrue(o.allows(2, 3, 28, 98));
    assertFalse(o.allows(2, 4, 0, 0));
    assertFalse(o.allows(1, 0, 30, 0));
    assertFalse(o.allows(2, 0, 0, 99));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new Options(
                false, 0, false, -1, 0, true, 4, "1,5,15", 500, 600, 3000, true, false, 30));
  }

  @Test
  public void retries() {
    Options o = Options.DEFAULT;
    assertEquals(60000, o.delay(1));
    assertEquals(300000, o.delay(2));
    assertEquals(900000, o.delay(3));
    assertEquals(0, o.delay(4));
  }

  @Test
  public void fingerprints() {
    assertEquals(Engine.fingerprint("abc", "123"), Engine.fingerprint("abc", "123"));
    assertNotEquals(Engine.fingerprint("abc", "123"), Engine.fingerprint("abc", "124"));
    assertNotEquals(Engine.fingerprint("ab", "c"), Engine.fingerprint("a", "bc"));
  }

  @Test
  public void states() {
    assertEquals(REQUESTED, Engine.combine(2, 1, 0, 0, 0, false));
    assertEquals(UNCERTAIN, Engine.combine(2, 1, 0, 0, 0, true));
    assertEquals(UNCERTAIN, Engine.combine(2, 0, 1, 0, 0, false));
    assertEquals(RETRY, Engine.combine(2, 0, 2, 0, 0, false));
    assertEquals(FAILED, Engine.combine(2, 0, 0, 2, 0, false));
    assertEquals(SENT, Engine.combine(2, 0, 0, 0, 1, false));
    assertEquals(DELIVERED, Engine.combine(2, 0, 0, 0, 2, false));
  }

  @Test
  public void roundtrip() throws Exception {
    String raw =
        "{\"schema\":1,\"settings\":"
            + Codec.encode(Options.DEFAULT)
            + ",\"rules\":["
            + Codec.encode(alarm())
            + "]}";
    assertEquals(Options.DEFAULT, Codec.parse(raw).options());
    assertEquals(31, Options.DEFAULT.retention());
    String legacy =
        raw.substring(0, raw.length() - 1)
            + """
            ,"log":[{"ts":"10","kind":"SENT","name":"Alarm","dest":"123","status":"SENT","error":"","attempt":"1"}]}
            """;
    assertEquals(1, Codec.parse(legacy).select(4).log().size());
    assertThrows(Exception.class, () -> Codec.parse(legacy.replace("SENT", "INVALID")));
    assertEquals(730, Codec.parse(raw.replace("31", "730")).options().retention());
    assertEquals(alarm().changed(false, 2), Codec.parse(raw).rules().get(0));
    assertThrows(Exception.class, () -> Codec.parse(raw.replace("\"schema\":1", "\"schema\":3")));
    assertThrows(
        Exception.class, () -> Codec.parse(raw.replace("\"minute\":5", "\"minute\":\"5\"")));
    assertThrows(Exception.class, () -> Codec.parse(raw.replace("ALARM ACTIEF", "")));
    assertThrows(Exception.class, () -> Codec.parse("{"));
  }
}
