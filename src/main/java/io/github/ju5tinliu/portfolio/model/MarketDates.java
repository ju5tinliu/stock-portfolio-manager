package io.github.ju5tinliu.portfolio.model;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;

/**
 * Shared helpers for parsing dates and looking up prices in a list of daily stock data.
 * All dates in the application use the ISO format YYYY-MM-DD.
 */
public final class MarketDates {

  private MarketDates() {
  }

  /**
   * Parses a date in YYYY-MM-DD format. Impossible dates such as 2024-02-30 are rejected.
   *
   * @param date the date text
   * @return the parsed date
   * @throws IllegalArgumentException if the text is null or not a valid YYYY-MM-DD date
   */
  public static LocalDate parse(String date) {
    if (date == null) {
      throw new IllegalArgumentException("Date is required (use YYYY-MM-DD).");
    }
    try {
      return LocalDate.parse(date.trim());
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException("Invalid date: \"" + date + "\" (use YYYY-MM-DD).");
    }
  }

  /**
   * Checks whether the text is a valid YYYY-MM-DD date.
   *
   * @param date the date text
   * @return true if it parses as a real calendar date
   */
  public static boolean isValid(String date) {
    try {
      parse(date);
      return true;
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  /**
   * Finds the stock entry for exactly the given date.
   *
   * @param stocks daily stock data, in any order
   * @param date   the trading day
   * @return the entry for that day, if present
   */
  public static Optional<Stock> onDate(List<Stock> stocks, LocalDate date) {
    String key = date.toString();
    return stocks.stream().filter(s -> key.equals(s.getTimestamp())).findFirst();
  }

  /**
   * Finds the most recent closing price on or before the given date. This is the price a
   * holding is worth on weekends and market holidays.
   *
   * @param stocks daily stock data, in any order
   * @param date   the date to value at
   * @return the closing price, or empty if there is no data on or before the date
   */
  public static Optional<Double> closeOnOrBefore(List<Stock> stocks, LocalDate date) {
    String key = date.toString();
    Stock best = null;
    for (Stock s : stocks) {
      String ts = s.getTimestamp();
      if (ts != null && ts.compareTo(key) <= 0
              && (best == null || ts.compareTo(best.getTimestamp()) > 0)) {
        best = s;
      }
    }
    return best == null ? Optional.empty() : Optional.of(best.getClose());
  }
}
