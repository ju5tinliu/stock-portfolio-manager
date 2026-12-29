package io.github.ju5tinliu.portfolio.controller;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import io.github.ju5tinliu.portfolio.controller.IStockController;
import io.github.ju5tinliu.portfolio.controller.StockControllerImpl;
import io.github.ju5tinliu.portfolio.model.Stock;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link StockControllerImpl}: gain/loss, moving averages and crossovers.
 */
public class StockPortfolioControllerTest {

  private IStockController stockController;
  private List<Stock> stocks;

  @Before
  public void setUp() {
    stockController = new StockControllerImpl();
    stocks = new ArrayList<>();
    // Closing prices 105, 110, 115, 120 on four consecutive days.
    stocks.add(stock("2024-01-01", 105.0));
    stocks.add(stock("2024-01-02", 110.0));
    stocks.add(stock("2024-01-03", 115.0));
    stocks.add(stock("2024-01-04", 120.0));
  }

  private static Stock stock(String date, double close) {
    Stock s = new Stock();
    s.setSymbol("AAPL");
    s.setTimestamp(date);
    s.setOpen(close);
    s.setHigh(close);
    s.setLow(close);
    s.setClose(close);
    s.setVolume(1000);
    return s;
  }

  // ---- gain / loss ----

  @Test
  public void gainLossIsPercentChangeBetweenCloses() {
    assertEquals(14.29, stockController.calculateGainLoss(stocks, "2024-01-01", "2024-01-04"),
            0.001);
  }

  @Test
  public void gainLossCanBeNegative() {
    stocks.add(stock("2024-01-05", 60.0));
    assertEquals(-50.0, stockController.calculateGainLoss(stocks, "2024-01-04", "2024-01-05"),
            0.001);
  }

  @Test
  public void gainLossOnSameDayIsZero() {
    assertEquals(0.0, stockController.calculateGainLoss(stocks, "2024-01-01", "2024-01-01"),
            0.001);
  }

  @Test
  public void gainLossIsZeroWhenADateHasNoData() {
    assertEquals(0.0, stockController.calculateGainLoss(stocks, "2024-01-01", "2024-01-05"),
            0.001);
    assertEquals(0.0, stockController.calculateGainLoss(stocks, "2024-01-05", "2024-01-06"),
            0.001);
  }

  @Test
  public void gainLossIgnoresInputOrder() {
    Collections.reverse(stocks);
    assertEquals(14.29, stockController.calculateGainLoss(stocks, "2024-01-01", "2024-01-04"),
            0.001);
  }

  @Test(expected = IllegalArgumentException.class)
  public void gainLossRejectsMalformedEndDate() {
    stockController.calculateGainLoss(stocks, "2024-01-01", "invalid-date");
  }

  @Test(expected = IllegalArgumentException.class)
  public void gainLossRejectsMalformedStartDate() {
    stockController.calculateGainLoss(stocks, "invalid-date", "2024-01-04");
  }

  @Test(expected = IllegalArgumentException.class)
  public void gainLossRejectsImpossibleDate() {
    stockController.calculateGainLoss(stocks, "2024-01-01", "2024-02-30");
  }

  @Test(expected = IllegalArgumentException.class)
  public void gainLossRejectsStartAfterEnd() {
    stockController.calculateGainLoss(stocks, "2024-01-04", "2024-01-01");
  }

  // ---- moving average ----

  @Test
  public void movingAverageUsesLastXTradingDays() {
    assertEquals(115.0, stockController.calculateMovingAverage(stocks, "2024-01-04", 3),
            0.001);
    assertEquals(107.5, stockController.calculateMovingAverage(stocks, "2024-01-02", 2),
            0.001);
  }

  @Test
  public void movingAverageOnNonTradingDayUsesPreviousDays() {
    // 2024-01-06 has no data, so the last 3 trading days (01-02..01-04) are used.
    assertEquals(115.0, stockController.calculateMovingAverage(stocks, "2024-01-06", 3),
            0.001);
  }

  @Test
  public void movingAverageIsZeroWithoutEnoughHistory() {
    assertEquals(0.0, stockController.calculateMovingAverage(stocks, "2024-01-04", 5), 0.001);
    assertEquals(0.0, stockController.calculateMovingAverage(stocks, "2023-12-31", 1), 0.001);
  }

  @Test(expected = IllegalArgumentException.class)
  public void movingAverageRejectsMalformedDate() {
    stockController.calculateMovingAverage(stocks, "invalid-date", 3);
  }

  @Test(expected = IllegalArgumentException.class)
  public void movingAverageRejectsNonPositiveWindow() {
    stockController.calculateMovingAverage(stocks, "2024-01-04", 0);
  }

  // ---- crossovers ----

  @Test
  public void crossoversAreDaysClosingAboveMovingAverage() {
    // 2024-01-01 has no 2-day history, so it is skipped; every later day closes above its MA.
    assertEquals(Arrays.asList("2024-01-02", "2024-01-03", "2024-01-04"),
            stockController.findCrossovers(stocks, "2024-01-01", "2024-01-04", 2));
  }

  @Test
  public void crossoversOnlyIncludeDaysInRange() {
    assertEquals(Collections.singletonList("2024-01-02"),
            stockController.findCrossovers(stocks, "2024-01-01", "2024-01-02", 2));
  }

  @Test
  public void crossoversExcludeDaysAtOrBelowAverage() {
    stocks.add(stock("2024-01-05", 100.0)); // drops below the 2-day average
    stocks.add(stock("2024-01-08", 130.0)); // back above it
    List<String> result = stockController.findCrossovers(stocks, "2024-01-05", "2024-01-08", 2);
    assertEquals(Collections.singletonList("2024-01-08"), result);
  }

  @Test
  public void noCrossoversWithoutEnoughHistory() {
    assertTrue(stockController.findCrossovers(stocks, "2024-01-01", "2024-01-04", 10)
            .isEmpty());
  }

  @Test
  public void noCrossoversWhenRangeHasNoData() {
    assertTrue(stockController.findCrossovers(stocks, "2024-01-05", "2024-01-06", 2).isEmpty());
  }

  @Test
  public void crossoversReturnedInDateOrder() {
    Collections.reverse(stocks);
    assertEquals(Arrays.asList("2024-01-02", "2024-01-03", "2024-01-04"),
            stockController.findCrossovers(stocks, "2024-01-01", "2024-01-04", 2));
  }

  @Test(expected = IllegalArgumentException.class)
  public void crossoversRejectMalformedDate() {
    stockController.findCrossovers(stocks, "2024-01-01", "invalid-date", 2);
  }

  @Test(expected = IllegalArgumentException.class)
  public void crossoversRejectNonPositiveWindow() {
    stockController.findCrossovers(stocks, "2024-01-01", "2024-01-04", -1);
  }

  // ---- empty data ----

  @Test
  public void emptyDataGivesZeroAndNoCrossovers() {
    List<Stock> empty = new ArrayList<>();
    assertEquals(0.0, stockController.calculateGainLoss(empty, "2024-01-01", "2024-01-04"),
            0.001);
    assertEquals(0.0, stockController.calculateMovingAverage(empty, "2024-01-04", 3), 0.001);
    assertTrue(stockController.findCrossovers(empty, "2024-01-01", "2024-01-04", 2).isEmpty());
  }
}
