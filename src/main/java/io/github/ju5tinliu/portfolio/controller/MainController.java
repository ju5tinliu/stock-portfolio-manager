package io.github.ju5tinliu.portfolio.controller;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.TreeMap;
import java.util.TreeSet;

import io.github.ju5tinliu.portfolio.market.CachingQuoteProvider;
import io.github.ju5tinliu.portfolio.market.LiveMarketData;
import io.github.ju5tinliu.portfolio.market.Quote;
import io.github.ju5tinliu.portfolio.market.SymbolDirectory;

import io.github.ju5tinliu.portfolio.model.Portfolio;
import io.github.ju5tinliu.portfolio.model.PortfolioRebalancer;
import io.github.ju5tinliu.portfolio.trading.Money;
import io.github.ju5tinliu.portfolio.trading.Order;
import io.github.ju5tinliu.portfolio.trading.OrderEngine;
import io.github.ju5tinliu.portfolio.trading.OrderService;
import io.github.ju5tinliu.portfolio.trading.OrderType;
import io.github.ju5tinliu.portfolio.trading.PaperAccount;
import io.github.ju5tinliu.portfolio.trading.Position;
import io.github.ju5tinliu.portfolio.trading.Side;
import io.github.ju5tinliu.portfolio.trading.TradingStore;
import io.github.ju5tinliu.portfolio.view.ConsoleView;
import io.github.ju5tinliu.portfolio.view.IConsoleView;

/**
 * Text-based interface: shows the menu, reads the user's choices and inputs, and calls the
 * stock and portfolio controllers.
 */
public class MainController {

  private static final String PORTFOLIOS_DIRECTORY = "portfolios";

  /** Where the paper-trading account is saved. */
  public static final String TRADING_FILE = "trading/paper-account.xml";

  private final IConsoleView view;
  private final IStockController stockController;
  private final IPortfolioController portfolioController;
  private final IAlphaVantageController marketData;
  private final File portfoliosDir;
  private final LiveMarketData live;
  private final OrderEngine trading;

  /** Menu number for exiting. */
  public static final int EXIT = 0;

  /**
   * Creates the console controller.
   *
   * @param view                the console view used for all input and output
   * @param stockController     stock calculations
   * @param portfolioController portfolio management
   * @param marketData          source of daily stock prices
   * @param portfoliosDir       folder where portfolios are saved
   * @param live                live quotes and the symbol list
   * @param trading             the paper-trading account and its orders
   */
  public MainController(IConsoleView view, IStockController stockController,
                        IPortfolioController portfolioController,
                        IAlphaVantageController marketData, File portfoliosDir,
                        LiveMarketData live, OrderEngine trading) {
    this.view = view;
    this.stockController = stockController;
    this.portfolioController = portfolioController;
    this.marketData = marketData;
    this.portfoliosDir = portfoliosDir;
    this.live = live;
    this.trading = trading;
  }

  /**
   * Runs the text-based interface with live market data.
   *
   * @param args the command line arguments
   */
  public static void main(String[] args) {
    File dir = new File(PORTFOLIOS_DIRECTORY);
    IAlphaVantageController marketData = new AlphaVantageControllerImpl();
    LiveMarketData live = LiveMarketData.fromEnvironment();
    OrderEngine trading;
    try {
      trading = OrderEngine.load(new TradingStore(new File(TRADING_FILE)), live.quotes());
    } catch (IOException e) {
      System.out.println("Error: " + e.getMessage());
      return;
    }
    // Fills found by the background check are printed as they happen.
    trading.addListener(order -> System.out.println(System.lineSeparator() + order.summary()));
    try (OrderService service = new OrderService(trading, OrderService.DEFAULT_INTERVAL,
            e -> System.out.println("Order service error: " + e.getMessage()))) {
      service.start();
      new MainController(new ConsoleView(), new StockControllerImpl(),
              new PortfolioControllerImpl(marketData, dir), marketData, dir, live, trading).run();
    }
  }

  /**
   * Shows the menu and handles choices until the user exits or input ends.
   */
  public void run() {
    if (!initialize()) {
      return;
    }
    boolean running = true;
    while (running) {
      try {
        view.displayMenu();
        running = handleChoice(view.getUserChoice());
      } catch (NoSuchElementException e) {
        running = false; // input ended (e.g. piped input ran out)
      } catch (IllegalArgumentException e) {
        // Invalid user input (bad date, symbol, number...): report it and keep running.
        view.displayMessage("Error: " + e.getMessage());
      }
    }
    view.close();
  }

  /**
   * Creates the portfolios folder if needed and loads saved portfolios.
   *
   * @return false if the folder could not be created
   */
  public boolean initialize() {
    if (!portfoliosDir.isDirectory() && !portfoliosDir.mkdirs()) {
      view.displayMessage("Error creating portfolios directory: " + portfoliosDir);
      return false;
    }
    try {
      portfolioController.loadAllPortfoliosFromDirectory(portfoliosDir.getPath());
    } catch (IOException e) {
      view.displayMessage("Error loading portfolios: " + e.getMessage());
    }
    return true;
  }

  /**
   * Handles one menu choice, asking the view for any inputs it needs.
   *
   * @param choice the menu number (1-20, or {@link #EXIT})
   * @return false if the user chose to exit
   * @throws IllegalArgumentException if the user entered invalid input
   */
  public boolean handleChoice(int choice) {
    switch (choice) {
      case 1:
        String symbol = view.getInputSymbol("Enter stock symbol: ");
        double gainLoss = stockController.calculateGainLoss(marketData.fetchStockData(symbol),
                view.getInput("Enter start date (YYYY-MM-DD): "),
                view.getInput("Enter end date (YYYY-MM-DD): "));
        view.displayMessage("Gain/Loss: " + gainLoss);
        break;
      case 2:
        symbol = view.getInputSymbol("Enter stock symbol: ");
        String date = view.getInput("Enter date (YYYY-MM-DD): ");
        int x = Integer.parseInt(view.getInput("Enter value of x: ").trim());
        view.displayMessage("x-Day Moving Average: " + stockController
                .calculateMovingAverage(marketData.fetchStockData(symbol), date, x));
        break;
      case 3:
        symbol = view.getInputSymbol("Enter stock symbol: ");
        String startDate = view.getInput("Enter start date (YYYY-MM-DD): ");
        String endDate = view.getInput("Enter end date (YYYY-MM-DD): ");
        x = Integer.parseInt(view.getInput("Enter value of x: ").trim());
        view.displayMessage("x-Day Crossovers: " + stockController
                .findCrossovers(marketData.fetchStockData(symbol), startDate, endDate, x));
        break;
      case 4:
        createPortfolio();
        break;
      case 5:
        Portfolio portfolio = askForPortfolio();
        if (portfolio != null) {
          double value = portfolioController.calculatePortfolioValue(portfolio,
                  view.getInput("Enter date (YYYY-MM-DD): "));
          view.displayMessage("Portfolio Value: $" + round2(value));
        }
        break;
      case 6:
      case 7:
        portfolio = askForPortfolio();
        if (portfolio != null) {
          symbol = view.getInput("Enter stock symbol: ");
          double quantity = Double.parseDouble(view.getInput("Enter quantity: ").trim());
          date = view.getInput("Enter date (YYYY-MM-DD): ");
          if (choice == 6) {
            portfolioController.addStockToPortfolio(portfolio, symbol, quantity, date);
            view.displayMessage("Stock added to portfolio.");
          } else {
            portfolioController.removeStockFromPortfolio(portfolio, symbol, quantity, date);
            view.displayMessage("Stock removed from portfolio.");
          }
        }
        break;
      case 8:
        portfolio = askForPortfolio();
        if (portfolio != null) {
          date = view.getInput("Enter date (YYYY-MM-DD): ");
          view.displayMessage("Portfolio Value Distribution: " + rounded(
                  portfolioController.getPortfolioValueDistribution(portfolio, date)));
        }
        break;
      case 9:
        portfolio = askForPortfolio();
        if (portfolio != null) {
          date = view.getInput("Enter date (YYYY-MM-DD): ");
          view.displayMessage("Portfolio Composition on " + date + ": " + rounded(
                  portfolioController.getPortfolioCompositionOnDate(portfolio, date)));
        }
        break;
      case 10:
        rebalancePortfolio();
        break;
      case 11:
        portfolio = askForPortfolio();
        if (portfolio != null) {
          portfolioController.clearPortfolio(portfolio);
          view.displayMessage("Portfolio cleared.");
        }
        break;
      case 12:
        portfolio = askForPortfolio();
        if (portfolio != null) {
          portfolioController.drawPortfolioPerformanceBarChart(portfolio,
                  view.getInput("Enter start date (YYYY-MM-DD): "),
                  view.getInput("Enter end date (YYYY-MM-DD): "));
        }
        break;
      case 13:
        try {
          portfolioController.loadAllPortfoliosFromDirectory(portfoliosDir.getPath());
          view.displayMessage("Portfolios reloaded.");
        } catch (IOException e) {
          view.displayMessage("Error reloading portfolios: " + e.getMessage());
        }
        break;
      case 14:
        showQuotes();
        break;
      case 15:
        searchSymbols();
        break;
      case 16:
        view.displayMessage(live.usageReport() + System.lineSeparator() + orderStats());
        break;
      case 17:
        placeOrder();
        break;
      case 18:
        view.displayMessage(ordersReport());
        break;
      case 19:
        cancelOrder();
        break;
      case 20:
        view.displayMessage(accountReport());
        break;
      case EXIT:
        saveAll();
        view.displayMessage("Exiting...");
        return false;
      default:
        view.displayMessage("Invalid choice. Please try again.");
    }
    return true;
  }

  private void showQuotes() {
    String input = view.getInput("Enter one or more stock symbols, separated by commas: ");
    List<String> symbols = new ArrayList<>();
    for (String part : input.split("[,\\s]+")) {
      if (!part.isEmpty()) {
        symbols.add(Portfolio.normalizeSymbol(part));
      }
    }
    if (symbols.isEmpty()) {
      throw new IllegalArgumentException("Enter at least one stock symbol.");
    }
    StringBuilder out = new StringBuilder();
    for (String symbol : symbols) {
      if (out.length() > 0) {
        out.append('\n');
      }
      try {
        CachingQuoteProvider.Lookup lookup = live.quote(symbol);
        out.append(formatQuote(lookup.quote()));
        if (lookup.fromCache()) {
          out.append(" (cached ").append(lookup.age().toSeconds()).append(" s ago)");
        }
      } catch (IOException e) {
        out.append(symbol).append(": ").append(e.getMessage());
      }
    }
    view.displayMessage(out.toString());
  }

  static String formatQuote(Quote q) {
    return String.format("%s  $%.2f  %+.2f (%+.2f%%)  open %.2f  high %.2f  low %.2f"
                    + "  prev close %.2f",
            q.symbol(), q.price(), q.change(), q.percentChange(), q.open(), q.high(), q.low(),
            q.previousClose());
  }

  private void searchSymbols() {
    String query = view.getInput("Search tickers or company names: ").trim();
    if (query.isEmpty()) {
      throw new IllegalArgumentException("Enter part of a ticker or company name.");
    }
    try {
      List<SymbolDirectory.Listing> results = live.searchSymbols(query, 20);
      if (results.isEmpty()) {
        view.displayMessage("No listed symbols match \"" + query + "\".");
        return;
      }
      StringBuilder out = new StringBuilder(String.format("%d matches shown (of %d US symbols):",
              results.size(), live.symbolCount()));
      for (SymbolDirectory.Listing l : results) {
        out.append(String.format("%n%-8s %s%s", l.symbol(), l.description(),
                l.type().isEmpty() ? "" : " [" + l.type() + "]"));
      }
      view.displayMessage(out.toString());
    } catch (IOException e) {
      view.displayMessage("Error loading the symbol list: " + e.getMessage());
    }
  }

  private String orderStats() {
    String n = System.lineSeparator();
    String error = trading.getLastError();
    return "Order execution:" + n
            + "  Market orders, place to fill (includes the price lookup): "
            + trading.marketOrderLatency().describe("order") + n
            + "  Limit/stop orders, price received to fill: "
            + trading.triggeredOrderLatency().describe("order") + n
            + "  Background checks (includes price lookups): "
            + trading.checkDuration().describe("check")
            + (error.isEmpty() ? "" : n + "  Last background error: " + error);
  }

  private void placeOrder() {
    String symbol = view.getInputSymbol("Enter stock symbol: ");
    OrderType type = parseType(view.getInput(
            "Order type (1 = market, 2 = limit, 3 = stop-loss): "));
    Side side = type == OrderType.STOP_LOSS ? Side.SELL
            : parseSide(view.getInput("Buy or sell? (B/S): "));
    double quantity = Double.parseDouble(view.getInput("Enter number of shares: ").trim());
    double price = 0;
    if (type != OrderType.MARKET) {
      price = Double.parseDouble(view.getInput(type == OrderType.LIMIT
              ? "Enter limit price: " : "Enter stop price: ").trim());
    }
    try {
      view.displayMessage(trading.place(symbol, side, type, quantity, price).summary());
    } catch (IOException e) {
      view.displayMessage("Couldn't place the order: " + e.getMessage());
    }
  }

  private static OrderType parseType(String input) {
    switch (input.trim().toLowerCase()) {
      case "1":
      case "market":
        return OrderType.MARKET;
      case "2":
      case "limit":
        return OrderType.LIMIT;
      case "3":
      case "stop":
      case "stop-loss":
        return OrderType.STOP_LOSS;
      default:
        throw new IllegalArgumentException("Enter 1 for market, 2 for limit or 3 for stop-loss.");
    }
  }

  private static Side parseSide(String input) {
    switch (input.trim().toLowerCase()) {
      case "b":
      case "buy":
        return Side.BUY;
      case "s":
      case "sell":
        return Side.SELL;
      default:
        throw new IllegalArgumentException("Enter B to buy or S to sell.");
    }
  }

  private String ordersReport() {
    List<Order> all = trading.getOrders();
    StringBuilder out = new StringBuilder("Open orders:");
    boolean anyOpen = false;
    for (Order o : all) {
      if (o.isOpen()) {
        out.append(System.lineSeparator()).append(orderLine(o));
        anyOpen = true;
      }
    }
    if (!anyOpen) {
      out.append(" none");
    }
    List<Order> closed = new ArrayList<>();
    for (int i = all.size() - 1; i >= 0 && closed.size() < 10; i--) {
      if (!all.get(i).isOpen()) {
        closed.add(all.get(i));
      }
    }
    out.append(System.lineSeparator()).append("Recent orders:");
    if (closed.isEmpty()) {
      out.append(" none");
    }
    closed.forEach(o -> out.append(System.lineSeparator()).append(orderLine(o)));
    return out.toString();
  }

  static String orderLine(Order o) {
    String result;
    switch (o.status()) {
      case FILLED:
        result = "filled at " + Money.dollars(o.fillPrice());
        break;
      case REJECTED:
        result = "rejected: " + o.note();
        break;
      default:
        result = o.status().name().toLowerCase();
    }
    return String.format("  #%-4d %-36s %s", o.id(), o.describe(), result);
  }

  private void cancelOrder() {
    view.displayMessage(ordersReport());
    String input = view.getInput("Enter the order number to cancel: ").trim();
    long id;
    try {
      id = Long.parseLong(input.startsWith("#") ? input.substring(1) : input);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Enter an order number such as 3.");
    }
    view.displayMessage(trading.cancel(id).summary());
  }

  private String accountReport() {
    String n = System.lineSeparator();
    PaperAccount account = trading.getAccount();
    double available = trading.availableCash();
    StringBuilder out = new StringBuilder("Cash: " + Money.dollars(account.getCash()));
    if (available < account.getCash() - 0.005) {
      out.append(" (").append(Money.dollars(available))
              .append(" available; the rest is set aside for open buy orders)");
    }
    double positionsValue = 0;
    boolean allPriced = true;
    out.append(n).append("Positions:");
    if (account.getPositions().isEmpty()) {
      out.append(" none");
    }
    for (Position p : account.getPositions()) {
      out.append(n).append(String.format("  %-6s %s shares, average cost %s", p.symbol(),
              Money.shares(p.quantity()), Money.dollars(p.averageCost())));
      try {
        double price = live.quote(p.symbol()).quote().price();
        double value = price * p.quantity();
        double gain = (price - p.averageCost()) * p.quantity();
        positionsValue += value;
        out.append(String.format(", price %s, value %s, gain %s (%+.2f%%)",
                Money.dollars(price), Money.dollars(value), Money.dollars(gain),
                100 * (price - p.averageCost()) / p.averageCost()));
      } catch (IOException e) {
        allPriced = false;
        out.append(", price unavailable");
      }
    }
    if (allPriced) {
      out.append(n).append("Total value: ").append(
              Money.dollars(account.getCash() + positionsValue)).append(" (started with ")
              .append(Money.dollars(PaperAccount.STARTING_CASH)).append(")");
    }
    out.append(n).append("Realized gain: ").append(Money.dollars(account.getRealizedProfit()));
    return out.toString();
  }

  private void createPortfolio() {
    String name = view.getInput("Enter portfolio name: ").trim();
    if (name.isEmpty() || !name.matches("[A-Za-z0-9 _\\-]+")) {
      view.displayMessage("Portfolio names may only use letters, numbers, spaces, - and _.");
      return;
    }
    if (portfolioController.getPortfolio(name) != null) {
      view.displayMessage("A portfolio named " + name + " already exists.");
      return;
    }
    Portfolio portfolio = new Portfolio(name);
    portfolioController.addPortfolio(portfolio);
    try {
      portfolioController.savePortfolioToFile(portfolio, new File(portfoliosDir,
              name + ".xml"));
      view.displayMessage("Portfolio created and saved: " + name);
    } catch (IOException e) {
      view.displayMessage("Error saving portfolio: " + e.getMessage());
    }
  }

  /** Lists the portfolios and asks for one by name; reports and returns null if not found. */
  private Portfolio askForPortfolio() {
    view.displayMessage("Existing Portfolios: " + portfolioNames());
    Portfolio portfolio = portfolioController.getPortfolio(
            view.getInput("Enter portfolio name: ").trim());
    if (portfolio == null) {
      view.displayMessage("Portfolio not found.");
    }
    return portfolio;
  }

  /**
   * Returns the names of all loaded portfolios in alphabetical order.
   *
   * @return the portfolio names
   */
  public List<String> getPortfolioNames() {
    return new ArrayList<>(new TreeSet<>(portfolioController.getAllPortfolios().keySet()));
  }

  private String portfolioNames() {
    List<String> names = getPortfolioNames();
    return names.isEmpty() ? "None" : String.join(", ", names);
  }

  private void rebalancePortfolio() {
    Portfolio portfolio = askForPortfolio();
    if (portfolio == null) {
      return;
    }
    String date = view.getInput("Enter the date for rebalancing (YYYY-MM-DD): ");
    Map<String, Double> holdings = portfolio.getCompositionOnDate(date);
    if (holdings.isEmpty()) {
      view.displayMessage("The portfolio holds no stocks on " + date + ".");
      return;
    }
    view.displayMessage("Enter target weights for each stock in the portfolio:");
    Map<String, Double> targetWeights = new TreeMap<>();
    for (String stockSymbol : new TreeMap<>(holdings).keySet()) {
      double weight = Double.parseDouble(view.getInput(stockSymbol + " weight (in %): ").trim());
      targetWeights.put(stockSymbol, weight / 100.0);
    }
    new PortfolioRebalancer(portfolioController, marketData)
            .rebalancePortfolio(portfolio, targetWeights, date);
    view.displayMessage("Portfolio rebalanced successfully.");
  }

  private void saveAll() {
    try {
      for (Portfolio portfolio : portfolioController.getAllPortfolios().values()) {
        portfolioController.savePortfolioToFile(portfolio,
                new File(portfoliosDir, portfolio.getName() + ".xml"));
      }
      view.displayMessage("All portfolios saved.");
    } catch (IOException e) {
      view.displayMessage("Error saving portfolios: " + e.getMessage());
    }
  }

  private static double round2(double value) {
    return Math.round(value * 100.0) / 100.0;
  }

  private static Map<String, Double> rounded(Map<String, Double> values) {
    Map<String, Double> result = new TreeMap<>();
    values.forEach((k, v) -> result.put(k, round2(v)));
    return result;
  }
}
