package io.github.ju5tinliu.portfolio.trading;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/**
 * Records how long something took and summarizes the most recent samples.
 */
public class LatencyTracker {

  /**
   * A summary of recorded times, in milliseconds.
   *
   * @param count    how many samples
   * @param medianMs the median
   * @param p95Ms    the 95th percentile
   * @param maxMs    the slowest
   */
  public record Summary(int count, double medianMs, double p95Ms, double maxMs) {

    /**
     * Describes the summary, e.g. "12 orders: median 0.40 ms, 95th percentile 1.20 ms, max
     * 3.00 ms".
     *
     * @param what what was counted, in the singular, e.g. "order"
     * @return the description
     */
    public String describe(String what) {
      if (count == 0) {
        return "no " + what + "s yet";
      }
      return String.format("%d %s%s: median %s, 95th percentile %s, max %s", count, what,
              count == 1 ? "" : "s", ms(medianMs), ms(p95Ms), ms(maxMs));
    }

    private static String ms(double value) {
      return value < 10 ? String.format("%.2f ms", value) : String.format("%.0f ms", value);
    }
  }

  private static final int MAX_SAMPLES = 10_000;

  private final Deque<Long> samples = new ArrayDeque<>();

  /**
   * Records one duration.
   *
   * @param nanos the duration in nanoseconds
   */
  public synchronized void record(long nanos) {
    if (samples.size() == MAX_SAMPLES) {
      samples.removeFirst();
    }
    samples.addLast(Math.max(0, nanos));
  }

  /**
   * Summarizes the recorded durations.
   *
   * @return the summary
   */
  public synchronized Summary summary() {
    if (samples.isEmpty()) {
      return new Summary(0, 0, 0, 0);
    }
    List<Long> sorted = new ArrayList<>(samples);
    Collections.sort(sorted);
    return new Summary(sorted.size(), toMs(percentile(sorted, 50)),
            toMs(percentile(sorted, 95)), toMs(sorted.get(sorted.size() - 1)));
  }

  /** Nearest-rank percentile. */
  private static long percentile(List<Long> sorted, int p) {
    int rank = (int) Math.ceil(p / 100.0 * sorted.size());
    return sorted.get(Math.max(0, rank - 1));
  }

  private static double toMs(long nanos) {
    return nanos / 1_000_000.0;
  }
}
