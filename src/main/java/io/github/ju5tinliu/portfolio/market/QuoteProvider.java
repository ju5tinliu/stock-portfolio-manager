package io.github.ju5tinliu.portfolio.market;

import java.io.IOException;

/**
 * A source of live stock quotes.
 */
@FunctionalInterface
public interface QuoteProvider {

  /**
   * Returns the latest quote for a stock.
   *
   * @param symbol the ticker, e.g. AAPL
   * @return the quote
   * @throws IOException if the quote can't be fetched or the symbol has no data
   */
  Quote getQuote(String symbol) throws IOException;
}
