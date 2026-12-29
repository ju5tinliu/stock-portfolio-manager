package io.github.ju5tinliu.portfolio.controller;

import java.util.List;

import io.github.ju5tinliu.portfolio.model.Stock;

/** Calculations on a single stock's daily price data. Dates use YYYY-MM-DD. */
public interface IStockController {

  /**
   * Returns the percentage change in closing price between two trading days, or 0.0 if either
   * day has no data.
   */
  double calculateGainLoss(List<Stock> stocks, String startDate, String endDate);

  /**
   * Returns the average closing price over the {@code x} most recent trading days on or before
   * the date, or 0.0 if there are fewer than {@code x} days.
   */
  double calculateMovingAverage(List<Stock> stocks, String date, int x);

  /**
   * Returns the trading days in a range where the closing price is above its {@code x}-day
   * moving average.
   */
  List<String> findCrossovers(List<Stock> stocks, String startDate, String endDate, int x);
}
