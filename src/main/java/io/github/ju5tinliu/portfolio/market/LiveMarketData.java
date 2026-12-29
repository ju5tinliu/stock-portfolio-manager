package io.github.ju5tinliu.portfolio.market;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Everything the app needs for live market data: cached quotes, the symbol list, and counts of
 * the API calls made.
 */
public class LiveMarketData {

  /** Environment variable that sets the quote cache time in seconds. */
  public static final String CACHE_TTL_ENV = "QUOTE_CACHE_TTL_SECONDS";

  /** Quote cache time used when {@value #CACHE_TTL_ENV} is not set. */
  public static final Duration DEFAULT_CACHE_TTL = Duration.ofSeconds(5);

  private final FinnhubClient client;
  private final CachingQuoteProvider quotes;
  private final SymbolDirectory symbols;

  public LiveMarketData(FinnhubClient client, CachingQuoteProvider quotes,
                        SymbolDirectory symbols) {
    this.client = client;
    this.quotes = quotes;
    this.symbols = symbols;
  }

  /**
   * Creates the live data service using {@value FinnhubClient#API_KEY_ENV} and
   * {@value #CACHE_TTL_ENV} from the environment.
   */
  public static LiveMarketData fromEnvironment() {
    FinnhubClient client = new FinnhubClient();
    Duration ttl = parseTtl(System.getenv(CACHE_TTL_ENV));
    return new LiveMarketData(client,
            new CachingQuoteProvider(new FinnhubQuoteProvider(client), ttl),
            new SymbolDirectory(client));
  }

  static Duration parseTtl(String value) {
    if (value == null || value.isBlank()) {
      return DEFAULT_CACHE_TTL;
    }
    try {
      long seconds = Long.parseLong(value.trim());
      return seconds >= 0 ? Duration.ofSeconds(seconds) : DEFAULT_CACHE_TTL;
    } catch (NumberFormatException e) {
      return DEFAULT_CACHE_TTL;
    }
  }

  /** Returns whether a Finnhub API key is set, so live data can be requested. */
  public boolean isConfigured() {
    return client.hasApiKey();
  }

  /** Returns a quote, from the cache when it is recent enough. */
  public CachingQuoteProvider.Lookup quote(String symbol) throws IOException {
    return quotes.lookup(symbol);
  }

  /** Returns the cached quote source, for code that only needs prices. */
  public CachingQuoteProvider quotes() {
    return quotes;
  }

  /** Searches listed symbols by part of a ticker or company name. */
  public List<SymbolDirectory.Listing> searchSymbols(String query, int limit)
          throws IOException {
    return symbols.search(query, limit);
  }

  /** Looks up a listed symbol's company name and type. */
  public Optional<SymbolDirectory.Listing> findSymbol(String symbol)
      throws IOException {
    return symbols.find(symbol);
  }

  public int symbolCount() throws IOException {
    return symbols.size();
  }

  /** Describes API usage since the app started. */
  public String usageReport() {
    CachingQuoteProvider.Stats s = quotes.getStats();
    return String.format("Quote requests: %d%n"
                    + "Answered from cache: %d%n"
                    + "Not in cache (fetched): %d (%d failed)%n"
                    + "Calls saved by cache: %.1f%%%n"
                    + "Total Finnhub API calls: %d%n"
                    + "Waited for the rate limit: %d times (%.1f s)%n"
                    + "Cache time: %d s",
            s.requests(), s.hits(), s.upstreamCalls(), s.failures(), s.callsSavedPercent(),
            client.getRequestCount(), client.getLimiter().getWaits(),
            client.getLimiter().getWaitedMillis() / 1000.0, quotes.getTtl().toSeconds());
  }
}
