package io.github.ju5tinliu.portfolio.controller;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.ju5tinliu.portfolio.model.MarketDates;
import io.github.ju5tinliu.portfolio.model.Stock;

/**
 * Calculations on a single stock's daily price data: gain/loss, moving averages and
 * crossovers. Dates must be in YYYY-MM-DD format; malformed dates throw
 * {@link IllegalArgumentException} so the user sees an error instead of a misleading 0.
 */
public class StockControllerImpl implements IStockController {

  /**
   * Calculates the percentage gain or loss between the closing prices on two trading days.
   *
   * @param stocks    the daily stock data
   * @param startDate the start date (YYYY-MM-DD)
   * @param endDate   the end date (YYYY-MM-DD)
   * @return the percentage change rounded to two decimals, or 0.0 if either date has no data
   * @throws IllegalArgumentException if a date is malformed or the start is after the end
   */
  @Override
  public double calculateGainLoss(List<Stock> stocks, String startDate, String endDate) {
    LocalDate start = MarketDates.parse(startDate);
    LocalDate end = MarketDates.parse(endDate);
    if (start.isAfter(end)) {
      throw new IllegalArgumentException("Start date must not be after end date.");
    }
    Optional<Stock> startStock = MarketDates.onDate(stocks, start);
    Optional<Stock> endStock = MarketDates.onDate(stocks, end);
    if (startStock.isEmpty() || endStock.isEmpty() || startStock.get().getClose() == 0.0) {
      return 0.0;
    }
    double startPrice = startStock.get().getClose();
    double endPrice = endStock.get().getClose();
    return round2((endPrice - startPrice) / startPrice * 100);
  }

  /**
   * Calculates the average closing price over the x most recent trading days on or before
   * the given date.
   *
   * @param stocks the daily stock data
   * @param date   the target date (YYYY-MM-DD)
   * @param x      the number of trading days to average
   * @return the moving average rounded to two decimals, or 0.0 if there are fewer than x days
   * @throws IllegalArgumentException if the date is malformed or x is not positive
   */
  @Override
  public double calculateMovingAverage(List<Stock> stocks, String date, int x) {
    LocalDate target = MarketDates.parse(date);
    requirePositiveWindow(x);
    String key = target.toString();
    List<Stock> window = stocks.stream()
            .filter(s -> s.getTimestamp().compareTo(key) <= 0)
            .sorted(Comparator.comparing(Stock::getTimestamp).reversed())
            .limit(x)
            .collect(Collectors.toList());
    if (window.size() < x) {
      return 0.0;
    }
    return round2(window.stream().mapToDouble(Stock::getClose).sum() / x);
  }

  /**
   * Finds the trading days in a date range where the closing price is above its x-day moving
   * average. Days without x days of history are skipped.
   *
   * @param stocks    the daily stock data
   * @param startDate the start of the range (YYYY-MM-DD), inclusive
   * @param endDate   the end of the range (YYYY-MM-DD), inclusive
   * @param x         the number of trading days in the moving average
   * @return the matching dates in ascending order
   * @throws IllegalArgumentException if a date is malformed, the start is after the end,
   *                                  or x is not positive
   */
  @Override
  public List<String> findCrossovers(List<Stock> stocks, String startDate, String endDate, int x) {
    LocalDate start = MarketDates.parse(startDate);
    LocalDate end = MarketDates.parse(endDate);
    if (start.isAfter(end)) {
      throw new IllegalArgumentException("Start date must not be after end date.");
    }
    requirePositiveWindow(x);

    List<Stock> sorted = new ArrayList<>(stocks);
    sorted.sort(Comparator.comparing(Stock::getTimestamp));
    String from = start.toString();
    String to = end.toString();

    List<String> crossovers = new ArrayList<>();
    double windowSum = 0.0;
    for (int i = 0; i < sorted.size(); i++) {
      windowSum += sorted.get(i).getClose();
      if (i >= x) {
        windowSum -= sorted.get(i - x).getClose();
      }
      String day = sorted.get(i).getTimestamp();
      boolean inRange = day.compareTo(from) >= 0 && day.compareTo(to) <= 0;
      if (inRange && i + 1 >= x && sorted.get(i).getClose() > windowSum / x) {
        crossovers.add(day);
      }
    }
    return crossovers;
  }

  private static void requirePositiveWindow(int x) {
    if (x <= 0) {
      throw new IllegalArgumentException("Number of days must be positive.");
    }
  }

  private static double round2(double value) {
    return Math.round(value * 100.0) / 100.0;
  }
}
