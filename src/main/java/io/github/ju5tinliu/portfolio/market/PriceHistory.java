package io.github.ju5tinliu.portfolio.market;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Prices seen while the app runs, per symbol, for intraday charts. The free Finnhub plan has no
 * intraday history, so the chart builds up from the quotes the app fetches.
 */
public class PriceHistory {

  static final int MAX_POINTS = 5_000;

  private final Map<String, Deque<PricePoint>> series = new ConcurrentHashMap<>();

  /** Records a price; a repeat of the latest point's time is ignored. */
  public void record(String symbol, Instant time, double price) {
    Deque<PricePoint> points = series.computeIfAbsent(key(symbol), k -> new ArrayDeque<>());
    synchronized (points) {
      PricePoint last = points.peekLast();
      if (last != null && !time.isAfter(last.time())) {
        return;
      }
      points.addLast(new PricePoint(time, price));
      if (points.size() > MAX_POINTS) {
        points.removeFirst();
      }
    }
  }

  /** Returns the recorded prices for a symbol, oldest first. */
  public List<PricePoint> series(String symbol) {
    Deque<PricePoint> points = series.get(key(symbol));
    if (points == null) {
      return List.of();
    }
    synchronized (points) {
      return new ArrayList<>(points);
    }
  }

  private static String key(String symbol) {
    return symbol.trim().toUpperCase(Locale.ROOT);
  }
}
