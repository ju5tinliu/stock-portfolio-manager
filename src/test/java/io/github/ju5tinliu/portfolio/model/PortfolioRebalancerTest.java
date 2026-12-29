package io.github.ju5tinliu.portfolio.model;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.util.HashMap;
import java.util.Map;

import org.mockito.InOrder;

import io.github.ju5tinliu.portfolio.controller.FakeMarketData;
import io.github.ju5tinliu.portfolio.controller.IPortfolioController;
import io.github.ju5tinliu.portfolio.controller.PortfolioControllerImpl;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Tests for {@link PortfolioRebalancer}.
 */
public class PortfolioRebalancerTest {

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private FakeMarketData prices;
  private PortfolioControllerImpl controller;
  private PortfolioRebalancer rebalancer;
  private Portfolio portfolio;

  @Before
  public void setUp() {
    prices = new FakeMarketData()
            .price("AAPL", "2024-03-01", 100.0)
            .price("GOOG", "2024-03-01", 50.0);
    controller = new PortfolioControllerImpl(prices, tmp.getRoot());
    rebalancer = new PortfolioRebalancer(controller, prices);
    portfolio = new Portfolio("p");
    // 30 AAPL @100 = 3000, 20 GOOG @50 = 1000, total 4000
    controller.addStockToPortfolio(portfolio, "AAPL", 30, "2024-01-01");
    controller.addStockToPortfolio(portfolio, "GOOG", 20, "2024-01-01");
  }

  private static Map<String, Double> weights(double aapl, double goog) {
    Map<String, Double> w = new HashMap<>();
    w.put("AAPL", aapl);
    w.put("GOOG", goog);
    return w;
  }

  @Test
  public void rebalancesToTargetWeights() {
    rebalancer.rebalancePortfolio(portfolio, weights(0.5, 0.5), "2024-03-01");
    // 2000 each: 20 AAPL, 40 GOOG
    assertEquals(20.0, portfolio.getStocks().get("AAPL"), 0.0001);
    assertEquals(40.0, portfolio.getStocks().get("GOOG"), 0.0001);
    assertEquals(4000.0, controller.calculatePortfolioValue(portfolio, "2024-03-01"), 0.01);
  }

  @Test
  public void rebalanceOnWeekendUsesLastClose() {
    // 2024-03-02 is a Saturday; Friday's prices are used.
    rebalancer.rebalancePortfolio(portfolio, weights(0.25, 0.75), "2024-03-02");
    assertEquals(10.0, portfolio.getStocks().get("AAPL"), 0.0001);
    assertEquals(60.0, portfolio.getStocks().get("GOOG"), 0.0001);
  }

  @Test
  public void zeroWeightSellsEverything() {
    rebalancer.rebalancePortfolio(portfolio, weights(0.0, 1.0), "2024-03-01");
    assertEquals(null, portfolio.getStocks().get("AAPL"));
    assertEquals(80.0, portfolio.getStocks().get("GOOG"), 0.0001);
  }

  @Test(expected = IllegalArgumentException.class)
  public void weightsMustAddUpToOne() {
    rebalancer.rebalancePortfolio(portfolio, weights(0.5, 0.4), "2024-03-01");
  }

  @Test(expected = IllegalArgumentException.class)
  public void negativeWeightRejected() {
    rebalancer.rebalancePortfolio(portfolio, weights(1.5, -0.5), "2024-03-01");
  }

  @Test(expected = IllegalArgumentException.class)
  public void everyHeldStockNeedsAWeight() {
    Map<String, Double> w = new HashMap<>();
    w.put("AAPL", 1.0);
    rebalancer.rebalancePortfolio(portfolio, w, "2024-03-01");
  }

  @Test(expected = IllegalArgumentException.class)
  public void missingPriceRejected() {
    rebalancer.rebalancePortfolio(portfolio, weights(0.5, 0.5), "2023-12-01");
  }

  @Test
  public void sellsBeforeBuying() {
    IPortfolioController mockController = mock(IPortfolioController.class);
    new PortfolioRebalancer(mockController, prices)
            .rebalancePortfolio(portfolio, weights(0.25, 0.75), "2024-03-01");
    InOrder order = inOrder(mockController);
    order.verify(mockController).removeStockFromPortfolio(portfolio, "AAPL", 20.0, "2024-03-01");
    order.verify(mockController).addStockToPortfolio(portfolio, "GOOG", 40.0, "2024-03-01");
  }

  @Test
  public void alreadyBalancedMakesNoTrades() {
    IPortfolioController mockController = mock(IPortfolioController.class);
    new PortfolioRebalancer(mockController, prices)
            .rebalancePortfolio(portfolio, weights(0.75, 0.25), "2024-03-01");
    verifyNoInteractions(mockController);
  }

  @Test(expected = IllegalArgumentException.class)
  public void controllersRequired() {
    new PortfolioRebalancer(null, prices);
  }
}
