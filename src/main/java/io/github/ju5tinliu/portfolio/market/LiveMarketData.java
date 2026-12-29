package io.github.ju5tinliu.portfolio.market;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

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

  /**
   * Creates the live data service from its parts.
   *
   * @param client  the Finnhub client (used for its request count)
   * @param quotes  the quote cache
   * @param symbols the symbol list
   */
  public LiveMarketData(FinnhubClient client, CachingQuoteProvider quotes,
                        SymbolDirectory symbols) {
    this.client = client;
    this.quotes = quotes;
    this.symbols = symbols;
  }

  /**
   * Creates the live data service using {@value FinnhubClient#API_KEY_ENV} and
   * {@value #CACHE_TTL_ENV} from the environment.
   *
   * @return the service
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

  /**
   * Returns whether a Finnhub key is configured.
   *
   * @return true if live data can be requested
   */
  public boolean isConfigured() {
    return client.hasApiKey();
  }

  /**
   * Returns a quote, from the cache when it is recent enough.
   *
   * @param symbol the ticker
   * @return the lookup result
   * @throws IOException if the quote can't be fetched
   */
  public CachingQuoteProvider.Lookup quote(String symbol) throws IOException {
    return quotes.lookup(symbol);
  }

  /**
   * Returns the cached quote source, for code that only needs prices.
   *
   * @return the quote provider
   */
  public CachingQuoteProvider quotes() {
    return quotes;
  }

  /**
   * Searches listed symbols by ticker or name.
   *
   * @param query part of a ticker or company name
   * @param limit the most results to return
   * @return matching listings
   * @throws IOException if the symbol list can't be loaded
   */
  public List<SymbolDirectory.Listing> searchSymbols(String query, int limit)
          throws IOException {
    return symbols.search(query, limit);
  }

  /**
   * Returns the number of listed symbols.
   *
   * @return the count
   * @throws IOException if the symbol list can't be loaded
   */
  public int symbolCount() throws IOException {
    return symbols.size();
  }

  /**
   * Describes API usage since the app started.
   *
   * @return a short report
   */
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
