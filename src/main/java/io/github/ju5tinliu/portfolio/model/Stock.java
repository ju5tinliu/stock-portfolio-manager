package io.github.ju5tinliu.portfolio.model;

/** One day of price data for a stock. Setters reject negative prices and volumes. */
public class Stock implements IStock {
  private String symbol;
  private String timestamp;
  private double open;
  private double high;
  private double low;
  private double close;
  private long volume;

  @Override
  public String getSymbol() {
    return symbol;
  }

  @Override
  public void setSymbol(String symbol) {
    this.symbol = symbol;
  }

  @Override
  public String getTimestamp() {
    return timestamp;
  }

  @Override
  public void setTimestamp(String timestamp) {
    this.timestamp = MarketDates.parse(timestamp).toString();
  }

  @Override
  public double getOpen() {
    return open;
  }

  @Override
  public void setOpen(double open) {
    if (open < 0) {
      throw new IllegalArgumentException("Open price cannot be negative");
    }
    this.open = open;
  }

  @Override
  public double getHigh() {
    return high;
  }

  @Override
  public void setHigh(double high) {
    if (high < 0) {
      throw new IllegalArgumentException("High price cannot be negative");
    }
    this.high = high;
  }

  @Override
  public double getLow() {
    return low;
  }

  @Override
  public void setLow(double low) {
    if (low < 0) {
      throw new IllegalArgumentException("Low price cannot be negative");
    }
    this.low = low;
  }

  @Override
  public double getClose() {
    return close;
  }

  @Override
  public void setClose(double close) {
    if (close < 0) {
      throw new IllegalArgumentException("Close price cannot be negative");
    }
    this.close = close;
  }

  @Override
  public long getVolume() {
    return volume;
  }

  @Override
  public void setVolume(long volume) {
    if (volume < 0) {
      throw new IllegalArgumentException("Volume cannot be negative");
    }
    this.volume = volume;
  }
}
