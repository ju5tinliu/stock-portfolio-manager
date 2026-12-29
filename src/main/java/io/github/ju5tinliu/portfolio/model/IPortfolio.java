package io.github.ju5tinliu.portfolio.model;

import java.io.File;
import java.io.IOException;
import java.util.Map;

import io.github.ju5tinliu.portfolio.controller.IAlphaVantageController;

/** A collection of stock holdings with a dated buy and sell history. Dates use YYYY-MM-DD. */
public interface IPortfolio {

  /** Buys shares of a stock on a date. */
  void addStock(String symbol, double quantity, String date);

  /** Sells shares of a stock on a date. A holding that drops to zero shares is removed. */
  void removeStock(String symbol, double quantity, String date);

  /** Returns the current number of shares held per symbol. */
  Map<String, Double> getStocks();

  /** Saves the portfolio, with its full transaction history, to an XML file. */
  void saveToFile(File file) throws IOException;

  /** Replaces this portfolio's contents with those read from an XML file. */
  void loadFromFile(File file) throws IOException;

  /** Returns the shares held per symbol at the end of the given date. */
  Map<String, Double> getCompositionOnDate(String date);

  /** Removes all holdings and transaction history. */
  void clearPortfolio();

  /** Returns the date of the latest transaction in a stock, or null if it was never traded. */
  String getTransactionDate(String symbol);

  /**
   * Returns the portfolio's total value on each calendar day in a range, keyed by date. Weekends
   * and holidays use the most recent closing price.
   */
  Map<String, Double> getPortfolioValuesOverTime(String startDate, String endDate,
                                                 IAlphaVantageController marketData);
}
