package io.github.ju5tinliu.portfolio.model;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.Map;

import io.github.ju5tinliu.portfolio.controller.FakeMarketData;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Tests for {@link Portfolio}: buying, selling, history by date, and saving/loading.
 */
public class PortfolioTest {

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private Portfolio portfolio;

  @Before
  public void setUp() {
    portfolio = new Portfolio("TestPortfolio");
  }

  // ---- buying and selling ----

  @Test
  public void addAndRemoveUpdatesHoldings() {
    portfolio.addStock("AAPL", 10.5, "2024-06-01");
    portfolio.addStock("GOOG", 15.75, "2024-06-01");
    assertEquals(10.5, portfolio.getStocks().get("AAPL"), 0.001);
    assertEquals(15.75, portfolio.getStocks().get("GOOG"), 0.001);

    portfolio.removeStock("AAPL", 5.0, "2024-06-02");
    assertEquals(5.5, portfolio.getStocks().get("AAPL"), 0.001);

    portfolio.removeStock("AAPL", 5.5, "2024-06-03");
    assertFalse(portfolio.getStocks().containsKey("AAPL"));
  }

  @Test
  public void anySymbolInTickerFormatIsAccepted() {
    portfolio.addStock("NVDA", 1, "2024-06-01");
    portfolio.addStock("brk.b", 1, "2024-06-01");
    assertTrue(portfolio.getStocks().containsKey("NVDA"));
    assertTrue(portfolio.getStocks().containsKey("BRK.B"));
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsBadSymbol() {
    portfolio.addStock("not a symbol", 1, "2024-06-01");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsEmptySymbol() {
    portfolio.addStock("", 1, "2024-06-01");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsNegativeQuantity() {
    portfolio.addStock("AAPL", -10.0, "2024-06-01");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsZeroQuantity() {
    portfolio.addStock("AAPL", 0.0, "2024-06-01");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsNegativeSellQuantity() {
    portfolio.addStock("AAPL", 10.0, "2024-06-01");
    portfolio.removeStock("AAPL", -10.0, "2024-06-01");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsMalformedDate() {
    portfolio.addStock("AAPL", 10.0, "invalid-date");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsSellingMoreThanHeld() {
    portfolio.addStock("AAPL", 10.0, "2024-06-01");
    portfolio.removeStock("AAPL", 20.0, "2024-06-02");
  }

  @Test
  public void rejectsSellingStockNotHeld() {
    portfolio.addStock("AAPL", 10.0, "2024-06-01");
    try {
      portfolio.removeStock("GOOG", 5.0, "2024-06-02");
      fail("Expected IllegalArgumentException");
    } catch (IllegalArgumentException expected) {
      // holdings are unchanged
    }
    assertEquals(10.0, portfolio.getStocks().get("AAPL"), 0.001);
    assertFalse(portfolio.getStocks().containsKey("GOOG"));
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsSellingBeforePurchaseDate() {
    portfolio.addStock("AAPL", 10.0, "2024-06-01");
    portfolio.removeStock("AAPL", 5.0, "2024-05-01");
  }

  @Test
  public void rejectsBackdatedSaleThatBreaksLaterSales() {
    portfolio.addStock("AAPL", 10.0, "2024-01-01");
    portfolio.removeStock("AAPL", 8.0, "2024-03-01");
    try {
      // On 02-01 there are 10 shares, but selling 5 then would make the 03-01 sale impossible.
      portfolio.removeStock("AAPL", 5.0, "2024-02-01");
      fail("Expected IllegalArgumentException");
    } catch (IllegalArgumentException expected) {
      // ok
    }
    assertEquals(2.0, portfolio.getStocks().get("AAPL"), 0.001);
  }

  @Test
  public void sameDayTransactionsAreCombined() {
    portfolio.addStock("AAPL", 10.0, "2024-06-01");
    portfolio.addStock("AAPL", 5.0, "2024-06-01");
    portfolio.removeStock("AAPL", 3.0, "2024-06-01");
    assertEquals(12.0, portfolio.getStocks().get("AAPL"), 0.001);
    assertEquals(12.0, portfolio.getCompositionOnDate("2024-06-01").get("AAPL"), 0.001);
  }

  @Test
  public void getStocksIsReadOnly() {
    portfolio.addStock("AAPL", 1, "2024-06-01");
    try {
      portfolio.getStocks().put("AAPL", 100.0);
      fail("Expected UnsupportedOperationException");
    } catch (UnsupportedOperationException expected) {
      // ok
    }
  }

  // ---- history ----

  @Test
  public void compositionReflectsHistoryOnEachDate() {
    portfolio.addStock("AAPL", 10.0, "2024-01-01");
    portfolio.addStock("GOOG", 15.0, "2024-01-01");
    portfolio.addStock("MSFT", 5.0, "2024-02-01");
    portfolio.removeStock("AAPL", 5.0, "2024-03-01");
    portfolio.addStock("GOOG", 10.0, "2024-03-01");

    Map<String, Double> jan = portfolio.getCompositionOnDate("2024-01-15");
    assertEquals(10.0, jan.get("AAPL"), 0.001);
    assertEquals(15.0, jan.get("GOOG"), 0.001);
    assertFalse(jan.containsKey("MSFT"));

    Map<String, Double> feb = portfolio.getCompositionOnDate("2024-02-01");
    assertEquals(5.0, feb.get("MSFT"), 0.001);

    Map<String, Double> mar = portfolio.getCompositionOnDate("2024-03-15");
    assertEquals(5.0, mar.get("AAPL"), 0.001);
    assertEquals(25.0, mar.get("GOOG"), 0.001);
    assertEquals(5.0, mar.get("MSFT"), 0.001);

    assertTrue(portfolio.getCompositionOnDate("2023-12-31").isEmpty());
  }

  @Test
  public void fullySoldStockLeavesComposition() {
    portfolio.addStock("AAPL", 10.0, "2024-01-01");
    portfolio.removeStock("AAPL", 10.0, "2024-02-01");
    assertTrue(portfolio.getCompositionOnDate("2024-02-01").isEmpty());
    assertEquals(10.0, portfolio.getCompositionOnDate("2024-01-31").get("AAPL"), 0.001);
  }

  @Test
  public void transactionDateIsMostRecentTrade() {
    portfolio.addStock("AAPL", 10.0, "2024-01-01");
    portfolio.removeStock("AAPL", 1.0, "2024-02-01");
    assertEquals("2024-02-01", portfolio.getTransactionDate("AAPL"));
    assertNull(portfolio.getTransactionDate("GOOG"));
  }

  @Test
  public void clearRemovesHoldingsAndHistory() {
    portfolio.addStock("AAPL", 10.0, "2024-06-01");
    portfolio.addStock("GOOG", 15.0, "2024-06-01");
    portfolio.clearPortfolio();
    assertTrue(portfolio.getStocks().isEmpty());
    assertNull(portfolio.getTransactionDate("AAPL"));
    assertTrue(portfolio.getTransactionHistory().isEmpty());
  }

  // ---- saving and loading ----

  @Test
  public void saveAndLoadKeepsFullHistory() throws IOException {
    portfolio.addStock("AAPL", 10.0, "2024-01-01");
    portfolio.removeStock("AAPL", 4.0, "2024-02-01");
    portfolio.addStock("GOOG", 15.0, "2024-01-15");
    File file = new File(tmp.getRoot(), "nested/TestPortfolio.xml");
    portfolio.saveToFile(file);

    Portfolio loaded = new Portfolio("other");
    loaded.addStock("MSFT", 1, "2024-01-01"); // replaced by the load
    loaded.loadFromFile(file);

    assertEquals("TestPortfolio", loaded.getName());
    assertEquals(portfolio.getStocks(), loaded.getStocks());
    assertEquals(portfolio.getTransactionHistory(), loaded.getTransactionHistory());
    assertEquals(10.0, loaded.getCompositionOnDate("2024-01-20").get("AAPL"), 0.001);
  }

  @Test
  public void loadsOlderFileFormat() throws IOException {
    File file = tmp.newFile("old.xml");
    try (PrintWriter out = new PrintWriter(file)) {
      out.println("<Portfolio name=\"Old\">"
              + "<Stock symbol=\"AAPL\" quantity=\"10.0\" date=\"2024-01-01\"/>"
              + "<Stock symbol=\"GOOG\" quantity=\"5.0\" date=\"2024-02-01\"/>"
              + "</Portfolio>");
    }
    portfolio.loadFromFile(file);
    assertEquals("Old", portfolio.getName());
    assertEquals(10.0, portfolio.getStocks().get("AAPL"), 0.001);
    assertFalse(portfolio.getCompositionOnDate("2024-01-15").containsKey("GOOG"));
  }

  @Test(expected = IOException.class)
  public void loadingBrokenFileFails() throws IOException {
    File file = tmp.newFile("broken.xml");
    try (PrintWriter out = new PrintWriter(file)) {
      out.println("<Portfolio name=\"x\"><Stock symbol=");
    }
    portfolio.loadFromFile(file);
  }

  // ---- value over time ----

  @Test
  public void valuesOverTimeUseLastCloseOnNonTradingDays() {
    FakeMarketData prices = new FakeMarketData()
            .price("AAPL", "2024-01-05", 100.0)   // Friday
            .price("AAPL", "2024-01-08", 110.0);  // Monday
    portfolio.addStock("AAPL", 2, "2024-01-05");

    Map<String, Double> values = portfolio.getPortfolioValuesOverTime("2024-01-04",
            "2024-01-08", prices);
    assertEquals(5, values.size());
    assertEquals(0.0, values.get("2024-01-04"), 0.001);   // not bought yet
    assertEquals(200.0, values.get("2024-01-05"), 0.001);
    assertEquals(200.0, values.get("2024-01-06"), 0.001); // weekend keeps Friday's price
    assertEquals(220.0, values.get("2024-01-08"), 0.001);
    assertEquals("price data fetched once per symbol", 1, prices.requestCount("AAPL"));
  }

  @Test(expected = IllegalArgumentException.class)
  public void valuesOverTimeRejectReversedRange() {
    portfolio.getPortfolioValuesOverTime("2024-02-01", "2024-01-01", new FakeMarketData());
  }
}
