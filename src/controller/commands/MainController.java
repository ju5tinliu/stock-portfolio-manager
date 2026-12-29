package controller.commands;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.TreeMap;
import java.util.TreeSet;

import model.Portfolio;
import model.PortfolioRebalancer;
import view.ConsoleView;
import view.IConsoleView;

/**
 * Text-based interface: shows the menu, reads the user's choices and inputs, and calls the
 * stock and portfolio controllers.
 */
public class MainController {

  private static final String PORTFOLIOS_DIRECTORY = "portfolios";

  private final IConsoleView view;
  private final IStockController stockController;
  private final IPortfolioController portfolioController;
  private final IAlphaVantageController marketData;
  private final File portfoliosDir;

  /**
   * Creates the console controller.
   *
   * @param view                the console view used for all input and output
   * @param stockController     stock calculations
   * @param portfolioController portfolio management
   * @param marketData          source of daily stock prices
   * @param portfoliosDir       folder where portfolios are saved
   */
  public MainController(IConsoleView view, IStockController stockController,
                        IPortfolioController portfolioController,
                        IAlphaVantageController marketData, File portfoliosDir) {
    this.view = view;
    this.stockController = stockController;
    this.portfolioController = portfolioController;
    this.marketData = marketData;
    this.portfoliosDir = portfoliosDir;
  }

  /**
   * Runs the text-based interface with live market data.
   *
   * @param args the command line arguments
   */
  public static void main(String[] args) {
    File dir = new File(PORTFOLIOS_DIRECTORY);
    IAlphaVantageController marketData = new AlphaVantageControllerImpl();
    new MainController(new ConsoleView(), new StockControllerImpl(),
            new PortfolioControllerImpl(marketData, dir), marketData, dir).run();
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
   * @param choice the menu number (1-14)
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
        saveAll();
        view.displayMessage("Exiting...");
        return false;
      default:
        view.displayMessage("Invalid choice. Please try again.");
    }
    return true;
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
