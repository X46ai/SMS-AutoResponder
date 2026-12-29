import java.util.Arrays;
import org.smsautomation.app.engine.*;

public final class RuleBenchmark {
  private static volatile int sink;

  private static int match(Rule[] rules) {
    Engine e = new Engine(Options.DEFAULT, "BANK", "Installatie 04 - ALARM ACTIEF - Zone 2");
    int hits = 0;
    for (Rule r : rules) if (e.check(r, Long.MAX_VALUE) == Engine.Decision.MATCH) hits++;
    return hits;
  }

  public static void main(String[] args) {
    for (int count : new int[] {1, 10, 100, 1000}) {
      Rule[] rules = new Rule[count];
      for (int i = 0; i < count; i++)
        rules[i] =
            new Rule(
                "R" + i,
                i == count - 1 ? "ALARM ACTIEF" : "miss-" + i,
                "0612345678",
                "ok",
                true,
                0,
                false,
                i,
                "",
                -1,
                0,
                false);
      int batch = 10000 / count;
      long[] times = new long[101];
      for (int i = -25; i < times.length; i++) {
        long start = System.nanoTime();
        int hits = 0;
        for (int n = 0; n < batch; n++) hits += match(rules);
        sink = hits;
        long end = System.nanoTime();
        if (hits != batch) throw new AssertionError();
        if (i >= 0) times[i] = (end - start) / batch;
      }
      Arrays.sort(times);
      System.out.printf(
          "%d rules, batch %d, median %d ns, p95 %d ns%n", count, batch, times[50], times[95]);
    }
  }
}
