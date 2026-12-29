package io.github.ju5tinliu.portfolio.model;

/**
 * This class represents a stock with various attributes.
 */
public class Stock implements IStock {
  private String symbol;
  private String timestamp;
  private double open;
  private double high;
  private double low;
  private double close;
  private long volume;

  /**
   * Gets the stock symbol.
   */
  @Override
  public String getSymbol() {
    return symbol;
  }

  /**
   * Sets the symbol.
   */
  @Override
  public void setSymbol(String symbol) {
    this.symbol = symbol;
  }

  /**
   * Gets the timestamp of the stock data.
   */
  @Override
  public String getTimestamp() {
    return timestamp;
  }

  /**
   * Sets the timestamp of the stock data.
   */
  @Override
  public void setTimestamp(String timestamp) {
    this.timestamp = MarketDates.parse(timestamp).toString();
  }

  /**
   * Gets the opening price of the stock.
   */
  @Override
  public double getOpen() {
    return open;
  }

  /**
   * Sets the opening price of the stock.
   */
  @Override
  public void setOpen(double open) {
    if (open < 0) {
      throw new IllegalArgumentException("Open price cannot be negative");
    }
    this.open = open;
  }

  /**
   * Gets the highest price of the stock.
   */
  @Override
  public double getHigh() {
    return high;
  }

  /**
   * Sets the highest price of the stock.
   */
  @Override
  public void setHigh(double high) {
    if (high < 0) {
      throw new IllegalArgumentException("High price cannot be negative");
    }
    this.high = high;
  }

  /**
   * Gets the lowest price of the stock.
   */
  @Override
  public double getLow() {
    return low;
  }

  /**
   * Sets the lowest price of the stock.
   */
  @Override
  public void setLow(double low) {
    if (low < 0) {
      throw new IllegalArgumentException("Low price cannot be negative");
    }
    this.low = low;
  }

  /**
   * Gets the closing price of the stock.
   *
   * @return
   */
  @Override
  public double getClose() {
    return close;
  }

  /**
   * Sets the closing price of the stock.
   */
  @Override
  public void setClose(double close) {
    if (close < 0) {
      throw new IllegalArgumentException("Close price cannot be negative");
    }
    this.close = close;
  }

  /**
   * Gets the trading volume of the stock.
   */
  @Override
  public long getVolume() {
    return volume;
  }

  /**
   * Sets the trading volume of the stock.
   */
  @Override
  public void setVolume(long volume) {
    if (volume < 0) {
      throw new IllegalArgumentException("Volume cannot be negative");
    }
    this.volume = volume;
  }
}
