package io.github.ju5tinliu.portfolio.controller;

import java.io.File;
import java.io.IOException;
import java.util.Map;

import io.github.ju5tinliu.portfolio.model.Portfolio;

/**
 * Manages named portfolios: trading, valuation, charts, and saving to and loading from XML.
 * Dates use YYYY-MM-DD.
 */
public interface IPortfolioController {

  /** Buys shares in a portfolio on a date, then saves the portfolio. */
  void addStockToPortfolio(Portfolio portfolio, String symbol, double quantity, String date);

  /** Sells shares from a portfolio on a date, then saves the portfolio. */
  void removeStockFromPortfolio(Portfolio portfolio, String symbol, double quantity, String date);

  /**
   * Returns the portfolio's total value on a date, using each stock's most recent closing price
   * on or before that date.
   */
  double calculatePortfolioValue(Portfolio portfolio, String date);

  /** Returns the shares held per symbol at the end of a date. */
  Map<String, Double> getPortfolioCompositionOnDate(Portfolio portfolio, String date);

  /** Saves one portfolio to an XML file. */
  void savePortfolioToFile(Portfolio portfolio, File file) throws IOException;

  /** Loads a portfolio from an XML file, names it after the file and adds it to the controller. */
  Portfolio loadPortfolioFromFile(File file) throws IOException;

  /** Removes all holdings and history from a portfolio, then saves it. */
  void clearPortfolio(Portfolio portfolio);

  /** Saves every portfolio to a single XML file. */
  void saveAllPortfoliosToFile(File file) throws IOException;

  /** Loads every portfolio from a single XML file. */
  void loadAllPortfoliosFromFile(File file) throws IOException;

  /** Adds a portfolio, replacing any existing one with the same name. */
  void addPortfolio(Portfolio portfolio);

  /** Returns the portfolio with the given name, or null if there is none. */
  Portfolio getPortfolio(String name);

  /** Removes a portfolio from the controller. Its saved file is left in place. */
  void removePortfolio(String name);

  /** Returns all portfolios, keyed by name. */
  Map<String, Portfolio> getAllPortfolios();

  /** Returns the value of each holding on a date, keyed by symbol. */
  Map<String, Double> getPortfolioValueDistribution(Portfolio portfolio, String date);

  /** Prints the portfolio's value over a date range as a bar chart of asterisks. */
  void drawPortfolioPerformanceBarChart(Portfolio portfolio, String startDate, String endDate);

  /**
   * Loads every {@code .xml} portfolio file in a folder.
   *
   * @throws IOException if the folder does not exist or a file cannot be read
   */
  void loadAllPortfoliosFromDirectory(String portfolios) throws IOException;
}
