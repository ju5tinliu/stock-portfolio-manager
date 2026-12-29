package io.github.ju5tinliu.portfolio.controller;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import io.github.ju5tinliu.portfolio.model.MarketDates;
import io.github.ju5tinliu.portfolio.model.Portfolio;

/**
 * Keeps portfolios in memory, saves each one to NAME.xml in a folder after every change, and
 * values holdings using daily prices from an {@link IAlphaVantageController}.
 */
public class PortfolioControllerImpl implements IPortfolioController {
  private final IAlphaVantageController marketData;
  private final File portfolioDir;
  private final Map<String, Portfolio> portfolios = new HashMap<>();

  /**
   * Creates a controller that uses live Alpha Vantage data and saves to the "portfolios"
   * folder.
   */
  public PortfolioControllerImpl() {
    this(new AlphaVantageControllerImpl(), new File("portfolios"));
  }

  /**
   * Creates a controller with a specific price source and save folder.
   *
   * @param marketData   source of daily stock prices
   * @param portfolioDir folder where each portfolio is saved as NAME.xml
   */
  public PortfolioControllerImpl(IAlphaVantageController marketData, File portfolioDir) {
    if (marketData == null || portfolioDir == null) {
      throw new IllegalArgumentException("Price source and portfolio folder are required.");
    }
    this.marketData = marketData;
    this.portfolioDir = portfolioDir;
  }

  /** Registers the portfolio and saves it. A failed save is reported, not thrown. */
  private void autoSave(Portfolio portfolio) {
    portfolios.put(portfolio.getName(), portfolio);
    try {
      savePortfolioToFile(portfolio, new File(portfolioDir, portfolio.getName() + ".xml"));
    } catch (IOException e) {
      System.err.println("Could not save portfolio " + portfolio.getName() + ": "
              + e.getMessage());
    }
  }

  private double priceOnOrBefore(String symbol, LocalDate day) {
    return MarketDates.closeOnOrBefore(marketData.fetchStockData(symbol), day).orElse(0.0);
  }

  @Override
  public void addStockToPortfolio(Portfolio portfolio, String symbol,
                                  double quantity, String date) {
    portfolio.addStock(symbol, quantity, date);
    autoSave(portfolio);
  }

  @Override
  public void removeStockFromPortfolio(Portfolio portfolio, String symbol,
                                       double quantity, String date) {
    portfolio.removeStock(symbol, quantity, date);
    autoSave(portfolio);
  }

  @Override
  public double calculatePortfolioValue(Portfolio portfolio, String date) {
    LocalDate day = MarketDates.parse(date);
    double totalValue = 0.0;
    for (Map.Entry<String, Double> entry : portfolio.getCompositionOnDate(date).entrySet()) {
      totalValue += priceOnOrBefore(entry.getKey(), day) * entry.getValue();
    }
    return totalValue;
  }

  @Override
  public Map<String, Double> getPortfolioCompositionOnDate(Portfolio portfolio, String date) {
    return portfolio.getCompositionOnDate(date);
  }

  @Override
  public void savePortfolioToFile(Portfolio portfolio, File file) throws IOException {
    portfolio.saveToFile(file);
  }

  @Override
  public Portfolio loadPortfolioFromFile(File file) throws IOException {
    Portfolio portfolio = new Portfolio(file.getName().replace(".xml", ""));
    portfolio.loadFromFile(file);
    portfolios.put(portfolio.getName(), portfolio);
    return portfolio;
  }

  @Override
  public void clearPortfolio(Portfolio portfolio) {
    portfolio.clearPortfolio();
    autoSave(portfolio);
  }

  @Override
  public void saveAllPortfoliosToFile(File file) throws IOException {
    try {
      DocumentBuilderFactory dbFactory = DocumentBuilderFactory.newInstance();
      DocumentBuilder dBuilder = dbFactory.newDocumentBuilder();
      Document doc = dBuilder.newDocument();

      Element rootElement = doc.createElement("Portfolios");
      doc.appendChild(rootElement);

      for (Portfolio portfolio : portfolios.values()) {
        rootElement.appendChild(portfolio.toXml(doc));
      }
      TransformerFactory transformerFactory = TransformerFactory.newInstance();
      Transformer transformer = transformerFactory.newTransformer();
      transformer.setOutputProperty(OutputKeys.INDENT, "yes");
      DOMSource source = new DOMSource(doc);
      StreamResult result = new StreamResult(file);
      transformer.transform(source, result);

    } catch (ParserConfigurationException | javax.xml.transform.TransformerException e) {
      throw new IOException("Error saving portfolios to file", e);
    }
  }

  @Override
  public void loadAllPortfoliosFromFile(File file) throws IOException {
    try {
      DocumentBuilderFactory dbFactory = DocumentBuilderFactory.newInstance();
      DocumentBuilder dBuilder = dbFactory.newDocumentBuilder();
      Document doc = dBuilder.parse(file);
      doc.getDocumentElement().normalize();

      NodeList portfolioNodes = doc.getElementsByTagName("Portfolio");
      for (int i = 0; i < portfolioNodes.getLength(); i++) {
        Element portfolioElement = (Element) portfolioNodes.item(i);
        String portfolioName = portfolioElement.getAttribute("name");
        Portfolio portfolio = new Portfolio(portfolioName);
        portfolio.loadXml(portfolioElement);
        portfolios.put(portfolioName, portfolio);
      }

    } catch (Exception e) {
      throw new IOException("Error loading portfolios from file", e);
    }
  }

  @Override
  public void addPortfolio(Portfolio portfolio) {
    portfolios.put(portfolio.getName(), portfolio);
  }

  @Override
  public Portfolio getPortfolio(String name) {
    return portfolios.get(name);
  }

  @Override
  public void removePortfolio(String name) {
    portfolios.remove(name);
  }

  @Override
  public Map<String, Portfolio> getAllPortfolios() {
    return portfolios;
  }

  /** Saves each portfolio to NAME.xml in a folder, creating the folder if needed. */
  public void saveAllPortfoliosToDirectory(String directoryPath) throws IOException {
    File dir = new File(directoryPath);
    if (!dir.exists()) {
      dir.mkdirs();
    }
    for (Portfolio portfolio : portfolios.values()) {
      savePortfolioToFile(portfolio, new File(dir, portfolio.getName() + ".xml"));
    }
  }

  @Override
  public void loadAllPortfoliosFromDirectory(String directoryPath) throws IOException {
    File dir = new File(directoryPath);
    if (!dir.exists() || !dir.isDirectory()) {
      throw new IOException("Invalid directory path: " + directoryPath);
    }
    File[] files = dir.listFiles((d, name) -> name.endsWith(".xml"));
    if (files != null) {
      for (File file : files) {
        Portfolio portfolio = loadPortfolioFromFile(file);
        portfolios.put(portfolio.getName(), portfolio);
      }
    }
  }

  @Override
  public Map<String, Double> getPortfolioValueDistribution(Portfolio portfolio, String date) {
    LocalDate day = MarketDates.parse(date);
    Map<String, Double> distribution = new HashMap<>();
    for (Map.Entry<String, Double> entry : portfolio.getCompositionOnDate(date).entrySet()) {
      distribution.put(entry.getKey(), priceOnOrBefore(entry.getKey(), day) * entry.getValue());
    }
    return distribution;
  }

  @Override
  public void drawPortfolioPerformanceBarChart(Portfolio portfolio,
                                               String startDate, String endDate) {
    Map<String, Double> values = portfolio.getPortfolioValuesOverTime(startDate, endDate,
            marketData);
    if (values.isEmpty()) {
      System.out.println("No data available for the specified range.");
      return;
    }

    double maxValue = values.values().stream().mapToDouble(v -> v).max().orElse(1.0);
    // Scale so the longest bar is at most 50 asterisks.
    int scaleFactor = Math.max(1, (int) Math.ceil(maxValue / 50));

    List<String> sortedDates = new ArrayList<>(values.keySet());
    Collections.sort(sortedDates);

    List<String> filteredDates = generateTimestamps(startDate, endDate, sortedDates);

    System.out.println("Performance of portfolio " + portfolio.getName() + " from "
            + startDate + " to " + endDate);
    for (String date : filteredDates) {
      double value = values.get(date);
      int asterisks = (int) (value / scaleFactor);
      System.out.println(date + ": " + "*".repeat(asterisks));
    }
    System.out.println("Scale: * = $" + scaleFactor);
  }

  /**
   * Picks the dates to show in the chart: every day for ranges under five days, otherwise about
   * 30 evenly spaced dates plus the start and end dates.
   */
  private List<String> generateTimestamps(String startDate, String endDate,
                                          List<String> sortedDates) {
    LocalDate start = LocalDate.parse(startDate);
    LocalDate end = LocalDate.parse(endDate);
    long daysBetween = ChronoUnit.DAYS.between(start, end);

    List<String> timestamps = new ArrayList<>();
    DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    if (daysBetween < 5) {
      for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
        if (sortedDates.contains(date.format(formatter))) {
          timestamps.add(date.format(formatter));
        }
      }
    } else {
      int intervals = (int) Math.ceil((double) daysBetween / 30);
      for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(intervals)) {
        if (sortedDates.contains(date.format(formatter))) {
          timestamps.add(date.format(formatter));
        }
      }
      if (!timestamps.contains(start.format(formatter))) {
        timestamps.add(0, start.format(formatter));
      }
      if (!timestamps.contains(end.format(formatter))) {
        timestamps.add(end.format(formatter));
      }
    }

    return timestamps;
  }
}
