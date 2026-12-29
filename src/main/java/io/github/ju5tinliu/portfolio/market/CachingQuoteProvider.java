package io.github.ju5tinliu.portfolio.market;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Wraps a {@link QuoteProvider} and reuses each quote for a short time (the TTL) instead of
 * asking again. It counts requests, cache hits and upstream calls, so the saving in API calls
 * can be measured rather than estimated.
 *
 * <p>Safe to use from several threads. When several threads ask for the same symbol at once,
 * only one upstream call is made and the others wait for its result. Failed lookups are not
 * cached.
 */
public class CachingQuoteProvider implements QuoteProvider {

  /**
   * The result of a lookup.
   *
   * @param fromCache true if no upstream call was needed
   * @param age how long ago the quote was fetched
   */
  public record Lookup(Quote quote, boolean fromCache, Duration age) {
  }

  /**
   * Counts of how the cache has been used.
   *
   * @param requests quote requests received
   * @param hits requests answered from the cache
   * @param upstreamCalls requests passed on to the wrapped provider
   * @param failures upstream calls that failed
   */
  public record Stats(long requests, long hits, long upstreamCalls, long failures) {

    /** Returns the percentage of requests that needed no upstream call, or 0 if there were none. */
    public double callsSavedPercent() {
      return requests == 0 ? 0.0 : 100.0 * hits / requests;
    }
  }

  private record Entry(Quote quote, Instant fetchedAt) {
  }

  private final QuoteProvider delegate;
  private final Duration ttl;
  private final Clock clock;
  private final Map<String, Entry> cache = new ConcurrentHashMap<>();
  private final Map<String, Object> locks = new ConcurrentHashMap<>();
  private final AtomicLong requests = new AtomicLong();
  private final AtomicLong hits = new AtomicLong();
  private final AtomicLong upstreamCalls = new AtomicLong();
  private final AtomicLong failures = new AtomicLong();

  /** Creates a cache that ages quotes by the system clock. */
  public CachingQuoteProvider(QuoteProvider delegate, Duration ttl) {
    this(delegate, ttl, Clock.systemUTC());
  }

  /**
   * Creates a cache. A TTL of zero turns caching off.
   *
   * @throws IllegalArgumentException if the TTL is negative
   */
  public CachingQuoteProvider(QuoteProvider delegate, Duration ttl, Clock clock) {
    if (ttl.isNegative()) {
      throw new IllegalArgumentException("Cache TTL can't be negative");
    }
    this.delegate = delegate;
    this.ttl = ttl;
    this.clock = clock;
  }

  @Override
  public Quote getQuote(String symbol) throws IOException {
    return lookup(symbol).quote();
  }

  /**
   * Returns a quote, saying whether it came from the cache and how old it is.
   *
   * @throws IOException if the quote had to be fetched and that failed
   */
  public Lookup lookup(String symbol) throws IOException {
    String sym = symbol.trim().toUpperCase();
    requests.incrementAndGet();
    Lookup cached = fresh(sym);
    if (cached != null) {
      hits.incrementAndGet();
      return cached;
    }
    synchronized (locks.computeIfAbsent(sym, k -> new Object())) {
      // Another thread may have fetched it while this one waited.
      cached = fresh(sym);
      if (cached != null) {
        hits.incrementAndGet();
        return cached;
      }
      upstreamCalls.incrementAndGet();
      Quote quote;
      try {
        quote = delegate.getQuote(sym);
      } catch (IOException | RuntimeException e) {
        failures.incrementAndGet();
        throw e;
      }
      cache.put(sym, new Entry(quote, clock.instant()));
      return new Lookup(quote, false, Duration.ZERO);
    }
  }

  private Lookup fresh(String sym) {
    Entry entry = cache.get(sym);
    if (entry == null) {
      return null;
    }
    Duration age = Duration.between(entry.fetchedAt(), clock.instant());
    return age.compareTo(ttl) < 0 ? new Lookup(entry.quote(), true, age) : null;
  }

  public Duration getTtl() {
    return ttl;
  }

  public Stats getStats() {
    return new Stats(requests.get(), hits.get(), upstreamCalls.get(), failures.get());
  }

  /** Empties the cache. The counts are kept. */
  public void clear() {
    cache.clear();
  }
}
