package io.github.ju5tinliu.portfolio.market;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;

/**
 * Gets live quotes from Finnhub's {@code /quote} endpoint. Every call is one API request; wrap
 * it in a {@link CachingQuoteProvider} to reuse recent quotes.
 */
public class FinnhubQuoteProvider implements QuoteProvider {

  private final FinnhubClient client;

  /**
   * Creates a provider that uses the given client.
   *
   * @param client the Finnhub client
   */
  public FinnhubQuoteProvider(FinnhubClient client) {
    this.client = client;
  }

  @Override
  public Quote getQuote(String symbol) throws IOException {
    String sym = symbol.trim().toUpperCase();
    Object json = client.getJson("/quote", Map.of("symbol", sym));
    if (!(json instanceof Map)) {
      throw new IOException("Unexpected quote response for " + sym + ".");
    }
    Map<?, ?> fields = (Map<?, ?>) json;
    double price = number(fields, "c");
    long time = (long) number(fields, "t");
    // Finnhub answers unknown symbols with zeros rather than an error.
    if (price == 0 && time == 0) {
      throw new IOException("No quote available for " + sym + ". Check the ticker.");
    }
    return new Quote(sym, price, number(fields, "d"), number(fields, "dp"),
            number(fields, "h"), number(fields, "l"), number(fields, "o"),
            number(fields, "pc"), Instant.ofEpochSecond(time));
  }

  private static double number(Map<?, ?> fields, String key) {
    Object value = fields.get(key);
    return value instanceof Number ? ((Number) value).doubleValue() : 0.0;
  }
}
