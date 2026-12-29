package org.smsautomation.app.engine;

import java.util.Locale;

public record Rule(
    String name,
    String query,
    String number,
    String body,
    boolean active,
    int mode,
    boolean sensitive,
    int priority,
    String sender,
    int sim,
    int cooldown,
    boolean premium) {
  public Rule {
    number = normalize(number);
    if (name.trim().isEmpty()
        || query.trim().isEmpty()
        || body.trim().isEmpty()
        || name.length() > 256
        || query.length() > 8192
        || body.length() > 8192
        || sender.length() > 256
        || !number.matches("\\+?[0-9]{2,15}")
        || mode < 0
        || mode > 4
        || priority < 0
        || (!sender.isEmpty() && normalize(sender).isEmpty())
        || sim < -1
        || cooldown < 0
        || cooldown > 2592000
        || risk(number) && !premium) throw new IllegalArgumentException();
    if (mode == 4) new SafeRegex(query, sensitive);
  }

  public static String normalize(String s) {
    return s.replaceAll("[ ().-]", "");
  }

  public static boolean risk(String n) {
    String digits = normalize(n).replace("+", "");
    return digits.length() <= 6 || digits.matches("(00)?(31|44|1|49|32)?0?(90|87|84|70|118).*");
  }

  public boolean accepts(String from) {
    if (sender.isEmpty()) return true;
    if (sender.matches("[+0-9 ().-]+")) return normalize(sender).equals(normalize(from));
    return sender.equalsIgnoreCase(from);
  }

  public boolean matches(String text) {
    if (mode == 4) return new SafeRegex(query, sensitive).find(text);
    String t = sensitive ? text : text.toLowerCase(Locale.ROOT);
    String q = sensitive ? query : query.toLowerCase(Locale.ROOT);
    return switch (mode) {
      case 0 -> t.contains(q);
      case 1 -> t.equals(q);
      case 2 -> t.startsWith(q);
      case 3 -> t.endsWith(q);
      default -> false;
    };
  }

  public Rule changed(boolean enabled, int order) {
    return new Rule(
        name, query, number, body, enabled, mode, sensitive, order, sender, sim, cooldown, premium);
  }
}
