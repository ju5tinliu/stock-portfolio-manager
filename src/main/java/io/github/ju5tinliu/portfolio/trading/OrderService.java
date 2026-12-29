package io.github.ju5tinliu.portfolio.trading;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Checks pending orders in the background at a fixed interval (one second by default).
 */
public class OrderService implements AutoCloseable {

  /** How often pending orders are checked by default. */
  public static final Duration DEFAULT_INTERVAL = Duration.ofSeconds(1);

  private final OrderEngine engine;
  private final Duration interval;
  private final Consumer<Throwable> errorHandler;
  private ScheduledExecutorService executor;

  /**
   * Creates the service; call {@link #start()} to begin checking.
   *
   * @param engine       the order engine to check
   * @param interval     the time between the end of one check and the start of the next
   * @param errorHandler told about unexpected errors; checking continues after them
   */
  public OrderService(OrderEngine engine, Duration interval, Consumer<Throwable> errorHandler) {
    if (interval.isZero() || interval.isNegative()) {
      throw new IllegalArgumentException("The check interval must be positive.");
    }
    this.engine = engine;
    this.interval = interval;
    this.errorHandler = errorHandler;
  }

  /**
   * Starts checking pending orders on a background thread. Does nothing if already started.
   */
  public synchronized void start() {
    if (executor != null) {
      return;
    }
    executor = Executors.newSingleThreadScheduledExecutor(task -> {
      Thread thread = new Thread(task, "order-service");
      thread.setDaemon(true); // never keeps the app running after the window closes
      return thread;
    });
    long ms = interval.toMillis();
    executor.scheduleWithFixedDelay(this::checkOnce, ms, ms, TimeUnit.MILLISECONDS);
  }

  /**
   * Runs one check, reporting any unexpected error instead of stopping the schedule.
   */
  void checkOnce() {
    try {
      engine.checkPendingOrders();
    } catch (RuntimeException e) {
      errorHandler.accept(e);
    }
  }

  /**
   * Returns whether the service is checking orders.
   *
   * @return true if started and not stopped
   */
  public synchronized boolean isRunning() {
    return executor != null && !executor.isShutdown();
  }

  /**
   * Stops checking and waits briefly for a check in progress to finish.
   */
  @Override
  public synchronized void close() {
    if (executor == null) {
      return;
    }
    executor.shutdown();
    try {
      executor.awaitTermination(5, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
