package org.smsautomation.app.engine;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

public final class Engine {
  public enum Decision {
    MATCH,
    OFF,
    MISS,
    FILTER,
    LOWER,
    COOLDOWN,
    LIMIT,
    LOOP,
    INVALID,
    DISABLED,
    SIM,
    PERMISSION
  }

  private boolean found;
  private final String sender, text;
  private final Options options;

  public Engine(Options options, String sender, String text) {
    this.options = options;
    this.sender = sender;
    this.text = text;
  }

  public Decision check(Rule r, long elapsed) {
    if (!r.active()) return Decision.OFF;
    if (!r.accepts(sender)) return Decision.FILTER;
    try {
      if (!r.matches(text)) return Decision.MISS;
    } catch (IllegalArgumentException ex) {
      return Decision.INVALID;
    }
    if (found && options.first()) return Decision.LOWER;
    found = true;
    return elapsed < 1000L * r.cooldown() ? Decision.COOLDOWN : Decision.MATCH;
  }

  public static String fingerprint(String... fields) {
    try {
      MessageDigest d = MessageDigest.getInstance("SHA-256");
      for (String s : fields) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        for (int shift = 24; shift >= 0; shift -= 8) d.update((byte) (b.length >>> shift));
        d.update(b);
      }
      return Base64.getEncoder().encodeToString(d.digest());
    } catch (NoSuchAlgorithmException e) {
      throw new AssertionError(e);
    }
  }

  public enum Status {
    QUEUED,
    REQUESTED,
    SENT,
    DELIVERED,
    FAILED,
    UNKNOWN,
    CANCELLED,
    BLOCKED,
    UNCERTAIN,
    RETRY
  }

  // Per part: 0 pending, 1 sent, 2 transient failure, 3 permanent failure.
  public static Status combine(
      int total, int pending, int transientErrors, int permanent, int delivered, boolean timeout) {
    if (delivered == total) return Status.DELIVERED;
    if (pending > 0) return timeout ? Status.UNCERTAIN : Status.REQUESTED;
    if (transientErrors == total) return Status.RETRY;
    if (permanent + transientErrors == total) return Status.FAILED;
    if (permanent + transientErrors > 0) return Status.UNCERTAIN;
    return Status.SENT;
  }
}
