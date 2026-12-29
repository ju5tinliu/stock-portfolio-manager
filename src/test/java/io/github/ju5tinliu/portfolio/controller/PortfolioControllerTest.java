package io.github.ju5tinliu.portfolio.controller;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.util.Map;

import io.github.ju5tinliu.portfolio.controller.FakeMarketData;
import io.github.ju5tinliu.portfolio.controller.PortfolioControllerImpl;
import io.github.ju5tinliu.portfolio.model.Portfolio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link PortfolioControllerImpl}, using fixed prices and a temporary save folder.
 */
public class PortfolioControllerTest {

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private FakeMarketData prices;
  private File saveDir;
  private PortfolioControllerImpl controller;
  private Portfolio portfolio;

  @Before
  public void setUp() {
    prices = new FakeMarketData()
            .price("AAPL", "2024-01-02", 100.0)
            .price("AAPL", "2024-03-01", 150.0)
            .price("GOOG", "2024-01-02", 100.0)
            .price("GOOG", "2024-03-01", 120.0)
            .price("MSFT", "2024-02-01", 100.0)
            .price("MSFT", "2024-03-01", 200.0);
    saveDir = new File(tmp.getRoot(), "portfolios");
    controller = new PortfolioControllerImpl(prices, saveDir);
    portfolio = new Portfolio("test");
  }

  private void buyThree() {
    controller.addStockToPortfolio(portfolio, "AAPL", 10.0, "2024-01-02");
    controller.addStockToPortfolio(portfolio, "GOOG", 5.0, "2024-01-02");
    controller.addStockToPortfolio(portfolio, "MSFT", 20.0, "2024-02-01");
  }

  @Test(expected = IllegalArgumentException.class)
  public void constructorRequiresPriceSource() {
    new PortfolioControllerImpl(null, saveDir);
  }

  @Test
  public void addAndRemoveAutoSaveAndRegisterPortfolio() throws IOException {
    controller.addStockToPortfolio(portfolio, "AAPL", 10.5, "2024-06-01");
    controller.removeStockFromPortfolio(portfolio, "AAPL", 5.0, "2024-06-02");

    assertEquals(5.5, portfolio.getStocks().get("AAPL"), 0.001);
    assertEquals("2024-06-02", portfolio.getTransactionDate("AAPL"));
    assertEquals(portfolio, controller.getPortfolio("test"));

    File saved = new File(saveDir, "test.xml");
    assertTrue(saved.isFile());
    Portfolio reloaded = new Portfolio("x");
    reloaded.loadFromFile(saved);
    assertEquals(5.5, reloaded.getStocks().get("AAPL"), 0.001);
  }

  @Test(expected = IllegalArgumentException.class)
  public void addRejectsNegativeQuantity() {
    controller.addStockToPortfolio(portfolio, "AAPL", -10.0, "2024-06-01");
  }

  @Test(expected = IllegalArgumentException.class)
  public void addRejectsInvalidDate() {
    controller.addStockToPortfolio(portfolio, "AAPL", 10.0, "invalid-date");
  }

  @Test(expected = IllegalArgumentException.class)
  public void removeRejectsInvalidDate() {
    controller.addStockToPortfolio(portfolio, "AAPL", 10.0, "2024-01-01");
    controller.removeStockFromPortfolio(portfolio, "AAPL", 5.0, "invalid-date");
  }

  @Test(expected = IllegalArgumentException.class)
  public void removeRejectsMoreThanHeld() {
    controller.addStockToPortfolio(portfolio, "AAPL", 10.0, "2024-01-01");
    controller.removeStockFromPortfolio(portfolio, "AAPL", 20.0, "2024-01-02");
  }

  @Test
  public void valueUsesHoldingsAndPricesOnThatDate() {
    buyThree();
    // Jan 2: 10 AAPL @100 + 5 GOOG @100 (MSFT not bought yet)
    assertEquals(1500.0, controller.calculatePortfolioValue(portfolio, "2024-01-02"), 0.001);
    // Mar 1: 10 @150 + 5 @120 + 20 @200
    assertEquals(6100.0, controller.calculatePortfolioValue(portfolio, "2024-03-01"), 0.001);
  }

  @Test
  public void valueOnNonTradingDayUsesLastClose() {
    buyThree();
    // 2024-02-03 is a Saturday: AAPL/GOOG last traded 01-02, MSFT 02-01.
    assertEquals(3500.0, controller.calculatePortfolioValue(portfolio, "2024-02-03"), 0.001);
  }

  @Test
  public void valueIsZeroBeforeAnyPurchase() {
    buyThree();
    assertEquals(0.0, controller.calculatePortfolioValue(portfolio, "2023-12-31"), 0.001);
  }

  @Test(expected = IllegalArgumentException.class)
  public void valueRejectsInvalidDate() {
    buyThree();
    controller.calculatePortfolioValue(portfolio, "invalid-date");
  }

  @Test
  public void distributionSplitsValueByStock() {
    buyThree();
    Map<String, Double> distribution = controller.getPortfolioValueDistribution(portfolio,
            "2024-03-01");
    assertEquals(1500.0, distribution.get("AAPL"), 0.001);
    assertEquals(600.0, distribution.get("GOOG"), 0.001);
    assertEquals(4000.0, distribution.get("MSFT"), 0.001);
  }

  @Test
  public void compositionDelegatesToPortfolio() {
    buyThree();
    Map<String, Double> composition = controller.getPortfolioCompositionOnDate(portfolio,
            "2024-01-15");
    assertEquals(2, composition.size());
    assertEquals(10.0, composition.get("AAPL"), 0.001);
  }

  @Test
  public void clearEmptiesPortfolio() {
    buyThree();
    controller.clearPortfolio(portfolio);
    assertTrue(portfolio.getStocks().isEmpty());
    assertNull(portfolio.getTransactionDate("AAPL"));
  }

  @Test
  public void saveAndLoadSingleFile() throws IOException {
    buyThree();
    File file = new File(tmp.getRoot(), "single.xml");
    controller.savePortfolioToFile(portfolio, file);

    PortfolioControllerImpl other = new PortfolioControllerImpl(prices, saveDir);
    Portfolio loaded = other.loadPortfolioFromFile(file);
    assertEquals(portfolio.getTransactionHistory(), loaded.getTransactionHistory());
    assertEquals(loaded, other.getPortfolio("test"));
  }

  @Test
  public void saveAndLoadAllPortfoliosInOneFile() throws IOException {
    buyThree();
    Portfolio second = new Portfolio("second");
    controller.addStockToPortfolio(second, "GOOG", 3, "2024-01-02");
    File file = new File(tmp.getRoot(), "all.xml");
    controller.saveAllPortfoliosToFile(file);

    PortfolioControllerImpl other = new PortfolioControllerImpl(prices, saveDir);
    other.loadAllPortfoliosFromFile(file);
    assertEquals(2, other.getAllPortfolios().size());
    assertEquals(portfolio.getTransactionHistory(),
            other.getPortfolio("test").getTransactionHistory());
    assertEquals(3.0, other.getPortfolio("second").getStocks().get("GOOG"), 0.001);
  }

  @Test
  public void saveAndLoadDirectory() throws IOException {
    buyThree();
    File dir = new File(tmp.getRoot(), "dir");
    controller.saveAllPortfoliosToDirectory(dir.getPath());

    PortfolioControllerImpl other = new PortfolioControllerImpl(prices, saveDir);
    other.loadAllPortfoliosFromDirectory(dir.getPath());
    assertEquals(35.0, other.getPortfolio("test").getStocks().values().stream()
            .mapToDouble(Double::doubleValue).sum(), 0.001);
  }

  @Test(expected = IOException.class)
  public void loadingMissingDirectoryFails() throws IOException {
    controller.loadAllPortfoliosFromDirectory(new File(tmp.getRoot(), "nope").getPath());
  }

  @Test
  public void addGetAndRemovePortfolio() {
    controller.addPortfolio(portfolio);
    assertEquals(portfolio, controller.getPortfolio("test"));
    controller.removePortfolio("test");
    assertNull(controller.getPortfolio("test"));
  }

  @Test
  public void performanceChartPrintsBars() {
    buyThree();
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    PrintStream original = System.out;
    System.setOut(new PrintStream(out));
    try {
      controller.drawPortfolioPerformanceBarChart(portfolio, "2024-01-02", "2024-01-04");
    } finally {
      System.setOut(original);
    }
    String chart = out.toString();
    assertTrue(chart.contains("Performance of portfolio test"));
    assertTrue(chart.contains("2024-01-02: " + "*".repeat(50)));
    assertTrue(chart.contains("Scale: * = $30"));
  }
}
