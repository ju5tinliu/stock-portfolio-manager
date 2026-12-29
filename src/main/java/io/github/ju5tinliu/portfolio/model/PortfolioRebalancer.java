package io.github.ju5tinliu.portfolio.model;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import io.github.ju5tinliu.portfolio.controller.IAlphaVantageController;
import io.github.ju5tinliu.portfolio.controller.IPortfolioController;

/**
 * The PortfolioRebalancer class is responsible for rebalancing a portfolio
 * based on the target weights for each stock.
 * It interacts with the portfolio controller and AlphaVantage controller
 * to fetch stock data and perform the necessary operations to achieve the desired balance.
 */
public class PortfolioRebalancer {

  private final IPortfolioController portfolioController;
  private final IAlphaVantageController alphaVantageController;

  /**
   * Constructs a PortfolioRebalancer with the specified portfolio and AlphaVantage controllers.
   *
   * @param portfolioController the portfolio controller to manage portfolio operations
   * @param alphaVantageController the AlphaVantage controller to fetch stock data
   * @throws IllegalArgumentException if any of the controllers are null
   */
  public PortfolioRebalancer(IPortfolioController portfolioController,
                             IAlphaVantageController alphaVantageController) {
    if (portfolioController == null || alphaVantageController == null) {
      throw new IllegalArgumentException("Controllers cannot be null");
    }
    this.portfolioController = portfolioController;
    this.alphaVantageController = alphaVantageController;
  }

  /**
   * Rebalances a portfolio so each stock's share of the total value matches its target weight,
   * using closing prices on the given date (or the last trading day before it). Sells are
   * made before buys.
   *
   * @param portfolio     the portfolio to rebalance
   * @param targetWeights symbol to target weight; weights are fractions that must add up to 1
   *                      and must include every stock the portfolio holds on that date
   * @param date          the rebalancing date (YYYY-MM-DD)
   * @throws IllegalArgumentException if the weights are invalid or a price is unavailable
   */
  public void rebalancePortfolio(Portfolio portfolio, Map<String, Double> targetWeights,
                                 String date) {
    LocalDate day = MarketDates.parse(date);
    Map<String, Double> holdings = portfolio.getCompositionOnDate(date);

    Map<String, Double> weights = new HashMap<>();
    double weightSum = 0.0;
    for (Map.Entry<String, Double> entry : targetWeights.entrySet()) {
      double w = entry.getValue() == null ? Double.NaN : entry.getValue();
      if (!(w >= 0)) {
        throw new IllegalArgumentException("Weight for " + entry.getKey()
                + " must be zero or positive.");
      }
      weights.put(Portfolio.normalizeSymbol(entry.getKey()), w);
      weightSum += w;
    }
    if (Math.abs(weightSum - 1.0) > 0.01) {
      throw new IllegalArgumentException("Target weights must add up to 100%.");
    }
    for (String held : holdings.keySet()) {
      if (!weights.containsKey(held)) {
        throw new IllegalArgumentException("Missing target weight for " + held + ".");
      }
    }

    Map<String, Double> prices = new HashMap<>();
    double totalValue = 0.0;
    for (String symbol : weights.keySet()) {
      double price = MarketDates.closeOnOrBefore(
              alphaVantageController.fetchStockData(symbol), day).orElse(0.0);
      if (price <= 0) {
        throw new IllegalArgumentException("No price data for " + symbol + " on " + date + ".");
      }
      prices.put(symbol, price);
      totalValue += price * holdings.getOrDefault(symbol, 0.0);
    }
    if (totalValue <= 0) {
      throw new IllegalArgumentException("The portfolio has no value on " + date
              + " to rebalance.");
    }

    Map<String, Double> shareChanges = new LinkedHashMap<>();
    for (Map.Entry<String, Double> entry : weights.entrySet()) {
      String symbol = entry.getKey();
      double targetShares = totalValue * entry.getValue() / prices.get(symbol);
      double change = Math.round((targetShares - holdings.getOrDefault(symbol, 0.0)) * 10000.0)
              / 10000.0;
      if (change != 0) {
        shareChanges.put(symbol, change);
      }
    }
    shareChanges.forEach((symbol, change) -> {
      if (change < 0) {
        portfolioController.removeStockFromPortfolio(portfolio, symbol, -change, date);
      }
    });
    shareChanges.forEach((symbol, change) -> {
      if (change > 0) {
        portfolioController.addStockToPortfolio(portfolio, symbol, change, date);
      }
    });
  }
}
