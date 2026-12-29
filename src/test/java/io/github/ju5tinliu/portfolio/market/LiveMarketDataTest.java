package io.github.ju5tinliu.portfolio.market;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class LiveMarketDataTest {

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  @Test
  public void cacheTimeComesFromEnvironmentValue() {
    assertEquals(LiveMarketData.DEFAULT_CACHE_TTL, LiveMarketData.parseTtl(null));
    assertEquals(LiveMarketData.DEFAULT_CACHE_TTL, LiveMarketData.parseTtl(" "));
    assertEquals(LiveMarketData.DEFAULT_CACHE_TTL, LiveMarketData.parseTtl("abc"));
    assertEquals(LiveMarketData.DEFAULT_CACHE_TTL, LiveMarketData.parseTtl("-3"));
    assertEquals(Duration.ZERO, LiveMarketData.parseTtl("0"));
    assertEquals(Duration.ofSeconds(30), LiveMarketData.parseTtl(" 30 "));
  }

  @Test
  public void fromEnvironmentBuildsService() {
    LiveMarketData live = LiveMarketData.fromEnvironment();
    assertNotNull(live.quotes());
    String key = System.getenv(FinnhubClient.API_KEY_ENV);
    assertEquals(key != null && !key.isBlank(), live.isConfigured());
  }

  @Test
  public void reportsUsageAcrossQuotesAndSymbols() throws IOException {
    TestClock clock = new TestClock(Instant.now());
    FinnhubClient client = new FinnhubClient("k", uri -> new FinnhubClient.Response(200,
            uri.getPath().endsWith("/quote") ? "{\"c\":10,\"t\":1}"
                    : "[{\"symbol\":\"AAPL\",\"description\":\"APPLE INC\",\"type\":\"\"}]"));
    LiveMarketData live = new LiveMarketData(client,
            new CachingQuoteProvider(new FinnhubQuoteProvider(client), Duration.ofSeconds(5),
                    clock),
            new SymbolDirectory(client, new File(tmp.getRoot(), "s.tsv"), Duration.ofDays(7),
                    clock));
    assertTrue(live.isConfigured());
    for (int i = 0; i < 4; i++) {
      live.quote("AAPL");
    }
    assertEquals(1, live.symbolCount());
    assertEquals("AAPL", live.searchSymbols("apple", 5).get(0).symbol());
    String report = live.usageReport();
    assertTrue(report, report.contains("Quote requests: 4"));
    assertTrue(report, report.contains("Answered from cache: 3"));
    assertTrue(report, report.contains("Not in cache (fetched): 1 (0 failed)"));
    assertTrue(report, report.contains("Calls saved by cache: 75.0%"));
    assertTrue(report, report.contains("Total Finnhub API calls: 2"));
    assertTrue(report, report.contains("Cache time: 5 s"));
    assertFalse(report.contains("null"));
  }
}
