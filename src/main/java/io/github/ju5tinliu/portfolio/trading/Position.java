package io.github.ju5tinliu.portfolio.trading;

/**
 * Shares held in one stock.
 *
 * @param symbol      the ticker
 * @param quantity    the number of shares
 * @param averageCost the average price paid per share
 */
public record Position(String symbol, double quantity, double averageCost) {
}
