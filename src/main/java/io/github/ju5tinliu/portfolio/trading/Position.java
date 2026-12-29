package io.github.ju5tinliu.portfolio.trading;

/**
 * Shares held in one stock.
 *
 * @param averageCost the average price paid per share
 */
public record Position(String symbol, double quantity, double averageCost) {
}
