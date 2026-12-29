package io.github.ju5tinliu.portfolio.controller;

import java.io.IOException;
import java.util.List;

import io.github.ju5tinliu.portfolio.model.Stock;

/** Source of daily stock prices, cached locally as CSV files. */
public interface IAlphaVantageController {

  /**
   * Downloads daily price data for a symbol and writes it to a CSV file.
   *
   * @throws IOException if the download fails or no price data was returned
   */
  void fetchAndStoreData(String symbol, String filePath) throws IOException;

  /**
   * Returns daily price data for a symbol, refreshing the cache when it is stale. Returns an
   * empty list if no data is available.
   */
  List<Stock> fetchStockData(String symbol);

  /** Returns true if the cached data at the path exists and is less than a day old. */
  boolean isDataUpToDate(String filePath);

  /** Prints the contents of a CSV file. */
  void readDataFromCSV(String filePath);

  /**
   * Returns a stock's closing price on a date (YYYY-MM-DD).
   *
   * @throws IllegalArgumentException if the date is malformed or has no price data
   */
  double getStockPrice(String stockSymbol, String date);
}
