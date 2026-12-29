package io.github.ju5tinliu.portfolio.market;

import java.time.Instant;

/**
 * A live price quote for one stock.
 *
 * @param change change since the previous close
 * @param percentChange percent change since the previous close
 * @param time when the price was last updated
 */
public record Quote(String symbol, double price, double change, double percentChange,
                    double high, double low, double open, double previousClose, Instant time) {
}
