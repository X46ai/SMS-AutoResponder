package org.smsautomation.app.engine;

public record Options(
    boolean first,
    int mode,
    boolean sensitive,
    int sim,
    int cooldown,
    boolean retry,
    int attempts,
    String delays,
    int minute,
    int hour,
    int day,
    boolean logging,
    boolean content,
    int retention,
    int records) {
  public static final Options DEFAULT =
      new Options(false, 0, false, -1, 0, true, 4, "1,5,15", 5, 30, 100, true, false, 30, 10000);

  public Options {
    if (mode < 0
        || mode > 4
        || sim < -1
        || cooldown < 0
        || cooldown > 2592000
        || attempts < 1
        || attempts > 10
        || minute < 1
        || minute > 60
        || hour < minute
        || hour > 500
        || day < hour
        || day > 2000
        || retention < 1
        || retention > 365
        || records < 1
        || records > 100000
        || delays.length() > 64) throw new IllegalArgumentException();
    String[] parts = delays.split(",", -1);
    if (parts.length < attempts - 1 || parts.length > 9) throw new IllegalArgumentException();
    for (String p : parts)
      if (Integer.parseInt(p.trim()) < 1 || Integer.parseInt(p.trim()) > 1440)
        throw new IllegalArgumentException();
  }

  public long delay(int attempt) {
    return retry && attempt < attempts
        ? 60000L * Integer.parseInt(delays.split(",")[attempt - 1].trim())
        : 0;
  }

  public boolean allows(int count, long m, long h, long d) {
    return count > 0 && m + count <= minute && h + count <= hour && d + count <= day;
  }
}
