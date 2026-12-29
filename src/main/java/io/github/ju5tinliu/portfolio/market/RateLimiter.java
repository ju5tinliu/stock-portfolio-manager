package io.github.ju5tinliu.portfolio.market;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.LongSupplier;

/**
 * Allows at most a set number of calls in any rolling time window, making callers wait when the
 * limit is reached. Finnhub's free plan allows 60 calls a minute.
 */
public class RateLimiter {

  /** Waits for a number of milliseconds. */
  @FunctionalInterface
  public interface Sleeper {
    void sleep(long millis) throws InterruptedException;
  }

  private final int maxCalls;
  private final long windowMillis;
  private final LongSupplier nowMillis;
  private final Sleeper sleeper;
  private final Deque<Long> recentCalls = new ArrayDeque<>();
  private long waits;
  private long waitedMillis;

  /**
   * Creates a limiter that allows {@code maxCalls} calls in any window of {@code windowMillis}
   * milliseconds. A {@code maxCalls} of 0 or less means no limit.
   */
  public RateLimiter(int maxCalls, long windowMillis, LongSupplier nowMillis, Sleeper sleeper) {
    this.maxCalls = maxCalls;
    this.windowMillis = windowMillis;
    this.nowMillis = nowMillis;
    this.sleeper = sleeper;
  }

  /**
   * Creates a limiter of {@code callsPerMinute} (0 or less for no limit) using the system clock.
   * The window is 61 seconds rather than 60 to allow for clock differences with the server.
   */
  public static RateLimiter perMinute(int callsPerMinute) {
    return new RateLimiter(callsPerMinute, 61_000, System::currentTimeMillis, Thread::sleep);
  }

  public static RateLimiter unlimited() {
    return perMinute(0);
  }

  /** Waits until a call is allowed, then records it. */
  public synchronized void acquire() throws InterruptedException {
    if (maxCalls <= 0) {
      return;
    }
    while (true) {
      long now = nowMillis.getAsLong();
      while (!recentCalls.isEmpty() && now - recentCalls.peekFirst() >= windowMillis) {
        recentCalls.removeFirst();
      }
      if (recentCalls.size() < maxCalls) {
        recentCalls.addLast(now);
        return;
      }
      long wait = recentCalls.peekFirst() + windowMillis - now;
      waits++;
      waitedMillis += wait;
      sleeper.sleep(wait);
    }
  }

  /** Returns how many times a caller had to wait. */
  public synchronized long getWaits() {
    return waits;
  }

  public synchronized long getWaitedMillis() {
    return waitedMillis;
  }

  /** Returns the call limit per window; 0 or less means no limit. */
  public int getMaxCalls() {
    return maxCalls;
  }
}
