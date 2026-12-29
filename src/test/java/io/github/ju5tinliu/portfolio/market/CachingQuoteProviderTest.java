package io.github.ju5tinliu.portfolio.market;

import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class CachingQuoteProviderTest {

  private TestClock clock;
  private QuoteProvider upstream;
  private CachingQuoteProvider cache;

  private static Quote quote(String symbol, double price) {
    return new Quote(symbol, price, 0, 0, price, price, price, price, Instant.EPOCH);
  }

  @Before
  public void setUp() throws IOException {
    clock = new TestClock(Instant.parse("2026-01-05T15:00:00Z"));
    upstream = mock(QuoteProvider.class);
    when(upstream.getQuote("AAPL")).thenReturn(quote("AAPL", 1), quote("AAPL", 2));
    cache = new CachingQuoteProvider(upstream, Duration.ofSeconds(5), clock);
  }

  @Test
  public void reusesQuoteUntilTtlExpires() throws IOException {
    CachingQuoteProvider.Lookup first = cache.lookup("aapl");
    assertFalse(first.fromCache());
    assertEquals(Duration.ZERO, first.age());

    clock.advanceMillis(4999);
    CachingQuoteProvider.Lookup second = cache.lookup("AAPL");
    assertTrue(second.fromCache());
    assertEquals(Duration.ofMillis(4999), second.age());
    assertSame(first.quote(), second.quote());

    clock.advanceMillis(1);
    assertEquals(2.0, cache.getQuote("AAPL").price(), 0);
    verify(upstream, times(2)).getQuote("AAPL");
    assertEquals(new CachingQuoteProvider.Stats(3, 1, 2, 0), cache.getStats());
  }

  @Test
  public void failuresAreCountedAndNotCached() throws IOException {
    when(upstream.getQuote("BAD")).thenThrow(new IOException("no data"));
    for (int i = 0; i < 2; i++) {
      try {
        cache.getQuote("BAD");
        fail();
      } catch (IOException e) {
        assertEquals("no data", e.getMessage());
      }
    }
    verify(upstream, times(2)).getQuote("BAD");
    assertEquals(new CachingQuoteProvider.Stats(2, 0, 2, 2), cache.getStats());
  }

  @Test
  public void zeroTtlDisablesCaching() throws IOException {
    CachingQuoteProvider none = new CachingQuoteProvider(upstream, Duration.ZERO, clock);
    none.getQuote("AAPL");
    none.getQuote("AAPL");
    verify(upstream, times(2)).getQuote("AAPL");
    assertEquals(0.0, none.getStats().callsSavedPercent(), 0);
  }

  @Test(expected = IllegalArgumentException.class)
  public void negativeTtlIsRejected() {
    new CachingQuoteProvider(upstream, Duration.ofSeconds(-1));
  }

  @Test
  public void clearForcesRefetchButKeepsCounts() throws IOException {
    cache.getQuote("AAPL");
    cache.clear();
    assertEquals(2.0, cache.getQuote("AAPL").price(), 0);
    assertEquals(2, cache.getStats().upstreamCalls());
    assertEquals(Duration.ofSeconds(5), cache.getTtl());
  }

  @Test
  public void noRequestsMeansNothingSaved() {
    assertEquals(0.0, cache.getStats().callsSavedPercent(), 0);
  }

  /**
   * Concurrent requests for the same symbol make one upstream call; the rest wait for it.
   */
  @Test
  public void concurrentRequestsShareOneUpstreamCall() throws Exception {
    int threads = 8;
    CountDownLatch release = new CountDownLatch(1);
    AtomicInteger calls = new AtomicInteger();
    CachingQuoteProvider shared = new CachingQuoteProvider(symbol -> {
      calls.incrementAndGet();
      try {
        release.await(5, TimeUnit.SECONDS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      return quote(symbol, 42);
    }, Duration.ofSeconds(5), clock);

    ExecutorService pool = Executors.newFixedThreadPool(threads);
    try {
      List<Future<Quote>> results = new ArrayList<>();
      for (int i = 0; i < threads; i++) {
        results.add(pool.submit(() -> shared.getQuote("MSFT")));
      }
      // Let every thread reach the cache before the one upstream call returns.
      long deadline = System.currentTimeMillis() + 5000;
      while (shared.getStats().requests() < threads && System.currentTimeMillis() < deadline) {
        Thread.sleep(5);
      }
      release.countDown();
      for (Future<Quote> f : results) {
        assertEquals(42.0, f.get(5, TimeUnit.SECONDS).price(), 0);
      }
    } finally {
      pool.shutdownNow();
    }
    assertEquals(1, calls.get());
    assertEquals(new CachingQuoteProvider.Stats(threads, threads - 1, 1, 0),
            shared.getStats());
  }

  /**
   * A watchlist of 20 symbols checked once a second for a minute, as a background order
   * service would: with a 5-second cache, 1 call in 5 reaches the API.
   */
  @Test
  public void pollingWorkloadSavesEightyPercentWithFiveSecondTtl() throws IOException {
    AtomicInteger calls = new AtomicInteger();
    CachingQuoteProvider polled = new CachingQuoteProvider(symbol -> {
      calls.incrementAndGet();
      return quote(symbol, 1);
    }, Duration.ofSeconds(5), clock);
    for (int second = 0; second < 60; second++) {
      for (int s = 0; s < 20; s++) {
        polled.getQuote("SYM" + s);
      }
      clock.advanceSeconds(1);
    }
    assertEquals(240, calls.get());
    assertEquals(1200, polled.getStats().requests());
    assertEquals(80.0, polled.getStats().callsSavedPercent(), 1e-9);
  }
}
