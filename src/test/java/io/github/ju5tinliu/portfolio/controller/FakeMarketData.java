package io.github.ju5tinliu.portfolio.controller;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.ju5tinliu.portfolio.model.Stock;

/**
 * In-memory price source for tests: returns closing prices that the test sets up, and counts
 * how many times each symbol was requested. Never touches the network or disk.
 */
public class FakeMarketData implements IAlphaVantageController {

  private final Map<String, List<Stock>> data = new HashMap<>();
  private final Map<String, Integer> requests = new HashMap<>();

  /**
   * Adds a day of price data. Open, high and low are set equal to the close.
   *
   * @param symbol the stock symbol
   * @param date   the trading day (YYYY-MM-DD)
   * @param close  the closing price
   * @return this fake, for chaining
   */
  public FakeMarketData price(String symbol, String date, double close) {
    Stock stock = new Stock();
    stock.setSymbol(symbol);
    stock.setTimestamp(date);
    stock.setOpen(close);
    stock.setHigh(close);
    stock.setLow(close);
    stock.setClose(close);
    stock.setVolume(1000);
    data.computeIfAbsent(symbol, k -> new ArrayList<>()).add(stock);
    return this;
  }

  /**
   * Returns how many times data for a symbol was requested.
   *
   * @param symbol the stock symbol
   * @return the request count
   */
  public int requestCount(String symbol) {
    return requests.getOrDefault(symbol, 0);
  }

  @Override
  public List<Stock> fetchStockData(String symbol) {
    requests.merge(symbol, 1, Integer::sum);
    return new ArrayList<>(data.getOrDefault(symbol, new ArrayList<>()));
  }

  @Override
  public double getStockPrice(String stockSymbol, String date) {
    return fetchStockData(stockSymbol).stream()
            .filter(s -> s.getTimestamp().equals(date))
            .findFirst()
            .map(Stock::getClose)
            .orElseThrow(() -> new IllegalArgumentException("No price"));
  }

  @Override
  public void fetchAndStoreData(String symbol, String filePath) {
    // nothing to download
  }

  @Override
  public boolean isDataUpToDate(String filePath) {
    return true;
  }

  @Override
  public void readDataFromCSV(String filePath) {
    // nothing to read
  }
}
