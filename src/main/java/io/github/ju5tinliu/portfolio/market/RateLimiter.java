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
    /**
     * Waits.
     *
     * @param millis how long to wait
     * @throws InterruptedException if interrupted while waiting
     */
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
   * Creates a limiter.
   *
   * @param maxCalls     the most calls allowed in any window; 0 or less means no limit
   * @param windowMillis the window length in milliseconds
   * @param nowMillis    gives the current time in milliseconds
   * @param sleeper      waits
   */
  public RateLimiter(int maxCalls, long windowMillis, LongSupplier nowMillis, Sleeper sleeper) {
    this.maxCalls = maxCalls;
    this.windowMillis = windowMillis;
    this.nowMillis = nowMillis;
    this.sleeper = sleeper;
  }

  /**
   * Creates a limiter of {@code callsPerMinute} using the system clock. The window is 61
   * seconds rather than 60 to allow for clock differences with the server.
   *
   * @param callsPerMinute the limit; 0 or less means no limit
   * @return the limiter
   */
  public static RateLimiter perMinute(int callsPerMinute) {
    return new RateLimiter(callsPerMinute, 61_000, System::currentTimeMillis, Thread::sleep);
  }

  /**
   * Creates a limiter that never waits.
   *
   * @return the limiter
   */
  public static RateLimiter unlimited() {
    return perMinute(0);
  }

  /**
   * Waits until a call is allowed, then records it.
   *
   * @throws InterruptedException if interrupted while waiting
   */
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

  /**
   * Returns how many times a caller had to wait.
   *
   * @return the number of waits
   */
  public synchronized long getWaits() {
    return waits;
  }

  /**
   * Returns the total time callers waited.
   *
   * @return the time in milliseconds
   */
  public synchronized long getWaitedMillis() {
    return waitedMillis;
  }

  /**
   * Returns the call limit per window.
   *
   * @return the limit, or 0 or less for no limit
   */
  public int getMaxCalls() {
    return maxCalls;
  }
}
