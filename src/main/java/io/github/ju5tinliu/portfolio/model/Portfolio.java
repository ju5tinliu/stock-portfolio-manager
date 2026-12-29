package io.github.ju5tinliu.portfolio.model;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import io.github.ju5tinliu.portfolio.controller.IAlphaVantageController;

/**
 * A named collection of stock holdings with a dated transaction history.
 *
 * <p>Every buy and sell is recorded against its date, so the portfolio can report what it held
 * on any past date. Several transactions in the same stock on the same day are combined.
 * Saved files keep the full history.
 */
public class Portfolio implements IPortfolio {

  /** Ticker format: a letter followed by up to 9 letters, digits, dots or dashes (BRK.B). */
  private static final Pattern SYMBOL_PATTERN = Pattern.compile("[A-Z][A-Z0-9.\\-]{0,9}");
  private static final double EPSILON = 1e-9;

  private String name;
  /** Current total shares per symbol, across all recorded transactions. */
  private final Map<String, Double> stocks = new HashMap<>();
  /** Per symbol: date (YYYY-MM-DD) to net shares bought (+) or sold (-) that day. */
  private final Map<String, TreeMap<String, Double>> transactionHistory = new HashMap<>();

  /**
   * Constructs a new, empty portfolio.
   *
   * @param name name of the portfolio
   */
  public Portfolio(String name) {
    this.name = name;
  }

  /**
   * Returns the name of the portfolio.
   *
   * @return the portfolio name
   */
  public String getName() {
    return name;
  }

  /**
   * Returns the current number of shares per symbol. The map is read-only.
   *
   * @return symbol to share count
   */
  @Override
  public Map<String, Double> getStocks() {
    return Collections.unmodifiableMap(stocks);
  }

  /**
   * Normalizes a ticker symbol to upper case and checks its format.
   *
   * @param symbol the symbol entered by the user
   * @return the normalized symbol
   * @throws IllegalArgumentException if the symbol is empty or not a valid ticker format
   */
  public static String normalizeSymbol(String symbol) {
    String s = symbol == null ? "" : symbol.trim().toUpperCase();
    if (!SYMBOL_PATTERN.matcher(s).matches()) {
      throw new IllegalArgumentException("Invalid stock symbol: \"" + symbol + "\"");
    }
    return s;
  }

  private static void requirePositiveQuantity(double quantity) {
    if (!(quantity > 0) || Double.isInfinite(quantity)) {
      throw new IllegalArgumentException("Quantity must be a positive number.");
    }
  }

  /**
   * Buys shares of a stock on a date.
   *
   * @throws IllegalArgumentException for an invalid symbol, date or non-positive quantity
   */
  @Override
  public void addStock(String symbol, double quantity, String date) {
    String sym = normalizeSymbol(symbol);
    requirePositiveQuantity(quantity);
    String day = MarketDates.parse(date).toString();
    record(sym, day, quantity);
  }

  /**
   * Sells shares of a stock on a date. The portfolio must hold at least that many shares on
   * that date, and the sale must not leave a negative position on any later date.
   *
   * @throws IllegalArgumentException for invalid input or if not enough shares are held
   */
  @Override
  public void removeStock(String symbol, double quantity, String date) {
    String sym = normalizeSymbol(symbol);
    requirePositiveQuantity(quantity);
    String day = MarketDates.parse(date).toString();

    TreeMap<String, Double> history = transactionHistory.get(sym);
    if (history == null || sharesOn(history, day) + EPSILON < quantity) {
      throw new IllegalArgumentException("Not enough " + sym + " shares held on " + day
              + " to sell " + quantity + ".");
    }
    // Make sure later transactions still never sell more than is held.
    double running = sharesOn(history, day) - quantity;
    for (double change : history.tailMap(day, false).values()) {
      running += change;
      if (running < -EPSILON) {
        throw new IllegalArgumentException("Selling " + quantity + " " + sym + " on " + day
                + " conflicts with later sales.");
      }
    }
    record(sym, day, -quantity);
  }

  private void record(String symbol, String day, double change) {
    TreeMap<String, Double> history = transactionHistory.computeIfAbsent(symbol,
        k -> new TreeMap<>());
    history.merge(day, change, Double::sum);
    double total = stocks.getOrDefault(symbol, 0.0) + change;
    if (Math.abs(total) < EPSILON) {
      stocks.remove(symbol);
    } else {
      stocks.put(symbol, total);
    }
  }

  private static double sharesOn(TreeMap<String, Double> history, String day) {
    double sum = 0.0;
    for (double change : history.headMap(day, true).values()) {
      sum += change;
    }
    return sum;
  }

  /**
   * Returns the shares held in each stock at the end of the given date.
   *
   * @throws IllegalArgumentException if the date is malformed
   */
  @Override
  public Map<String, Double> getCompositionOnDate(String date) {
    String day = MarketDates.parse(date).toString();
    Map<String, Double> composition = new HashMap<>();
    for (Map.Entry<String, TreeMap<String, Double>> entry : transactionHistory.entrySet()) {
      double shares = sharesOn(entry.getValue(), day);
      if (shares > EPSILON) {
        composition.put(entry.getKey(), shares);
      }
    }
    return composition;
  }

  /**
   * Returns the date of the most recent transaction in a stock.
   *
   * @param symbol the stock symbol
   * @return the date, or null if the stock was never traded in this portfolio
   */
  @Override
  public String getTransactionDate(String symbol) {
    TreeMap<String, Double> history = transactionHistory.get(normalizeSymbol(symbol));
    return history == null || history.isEmpty() ? null : history.lastKey();
  }

  /**
   * Returns the full transaction history: symbol to (date to net shares that day).
   *
   * @return a read-only copy of the history
   */
  public Map<String, Map<String, Double>> getTransactionHistory() {
    Map<String, Map<String, Double>> copy = new TreeMap<>();
    transactionHistory.forEach((sym, h) -> copy.put(sym,
            Collections.unmodifiableMap(new TreeMap<>(h))));
    return Collections.unmodifiableMap(copy);
  }

  @Override
  public void clearPortfolio() {
    stocks.clear();
    transactionHistory.clear();
  }

  /**
   * Writes this portfolio, with its full transaction history, as an XML element.
   *
   * @param doc the document to create the element in
   * @return a {@code <Portfolio>} element
   */
  public Element toXml(Document doc) {
    Element root = doc.createElement("Portfolio");
    root.setAttribute("name", name);
    for (Map.Entry<String, TreeMap<String, Double>> entry
            : new TreeMap<>(transactionHistory).entrySet()) {
      for (Map.Entry<String, Double> tx : entry.getValue().entrySet()) {
        Element el = doc.createElement("Transaction");
        el.setAttribute("symbol", entry.getKey());
        el.setAttribute("date", tx.getKey());
        el.setAttribute("quantity", String.valueOf(tx.getValue()));
        root.appendChild(el);
      }
    }
    return root;
  }

  /**
   * Replaces this portfolio's contents with those of a {@code <Portfolio>} element.
   * Files from older versions, which only stored {@code <Stock>} totals, are also read.
   *
   * @param root the portfolio element
   */
  public void loadXml(Element root) {
    clearPortfolio();
    if (root.hasAttribute("name")) {
      name = root.getAttribute("name");
    }
    NodeList txs = root.getElementsByTagName("Transaction");
    String tag = txs.getLength() > 0 ? "Transaction" : "Stock";
    NodeList nodes = root.getElementsByTagName(tag);
    for (int i = 0; i < nodes.getLength(); i++) {
      Element el = (Element) nodes.item(i);
      String sym = normalizeSymbol(el.getAttribute("symbol"));
      String day = MarketDates.parse(el.getAttribute("date")).toString();
      record(sym, day, Double.parseDouble(el.getAttribute("quantity")));
    }
  }

  @Override
  public void saveToFile(File file) throws IOException {
    try {
      Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
      doc.appendChild(toXml(doc));
      writeXml(doc, file);
    } catch (Exception e) {
      throw new IOException("Error saving portfolio to " + file, e);
    }
  }

  @Override
  public void loadFromFile(File file) throws IOException {
    try {
      Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file);
      doc.getDocumentElement().normalize();
      loadXml(doc.getDocumentElement());
    } catch (Exception e) {
      throw new IOException("Error loading portfolio from " + file, e);
    }
  }

  /**
   * Writes an XML document to a file, creating parent folders if needed.
   *
   * @param doc  the document
   * @param file the destination
   * @throws Exception if writing fails
   */
  public static void writeXml(Document doc, File file) throws Exception {
    File parent = file.getAbsoluteFile().getParentFile();
    if (parent != null && !parent.exists() && !parent.mkdirs()) {
      throw new IOException("Could not create folder " + parent);
    }
    Transformer transformer = TransformerFactory.newInstance().newTransformer();
    transformer.setOutputProperty(OutputKeys.INDENT, "yes");
    transformer.transform(new DOMSource(doc), new StreamResult(file));
  }

  /**
   * Calculates the portfolio's value on each calendar day in a range. On weekends and holidays
   * the most recent closing price is used.
   *
   * @param startDate          the first day (YYYY-MM-DD)
   * @param endDate            the last day (YYYY-MM-DD)
   * @param marketData         source of daily stock prices
   * @return date to total value
   * @throws IllegalArgumentException if a date is malformed or the start is after the end
   */
  @Override
  public Map<String, Double> getPortfolioValuesOverTime(String startDate, String endDate,
                                                        IAlphaVantageController marketData) {
    LocalDate start = MarketDates.parse(startDate);
    LocalDate end = MarketDates.parse(endDate);
    if (start.isAfter(end)) {
      throw new IllegalArgumentException("Start date must not be after end date.");
    }
    Map<String, List<Stock>> prices = new HashMap<>();
    for (String symbol : transactionHistory.keySet()) {
      prices.put(symbol, marketData.fetchStockData(symbol));
    }
    Map<String, Double> values = new TreeMap<>();
    for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
      double value = 0.0;
      for (Map.Entry<String, Double> holding : getCompositionOnDate(day.toString()).entrySet()) {
        value += MarketDates.closeOnOrBefore(prices.get(holding.getKey()), day).orElse(0.0)
                * holding.getValue();
      }
      values.put(day.toString(), value);
    }
    return values;
  }
}
