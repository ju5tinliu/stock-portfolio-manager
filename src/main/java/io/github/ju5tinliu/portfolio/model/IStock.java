package io.github.ju5tinliu.portfolio.model;

/** One day of price data for a stock: open, high, low, close and volume. */
public interface IStock {

  String getSymbol();

  void setSymbol(String symbol);

  /** Returns the trading day in YYYY-MM-DD format. */
  String getTimestamp();

  /** Sets the trading day, which must be a valid YYYY-MM-DD date. */
  void setTimestamp(String timestamp);

  double getOpen();

  void setOpen(double open);

  double getHigh();

  void setHigh(double high);

  double getLow();

  void setLow(double low);

  double getClose();

  void setClose(double close);

  /** Returns the number of shares traded that day. */
  long getVolume();

  void setVolume(long volume);
}
