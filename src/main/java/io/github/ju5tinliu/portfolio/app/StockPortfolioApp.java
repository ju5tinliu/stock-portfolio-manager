package io.github.ju5tinliu.portfolio.app;

import java.awt.Dimension;
import java.io.File;
import java.io.IOException;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import com.formdev.flatlaf.FlatLightLaf;

import io.github.ju5tinliu.portfolio.controller.AlphaVantageControllerImpl;
import io.github.ju5tinliu.portfolio.controller.DashboardController;
import io.github.ju5tinliu.portfolio.controller.DashboardController.Range;
import io.github.ju5tinliu.portfolio.controller.GuiController;
import io.github.ju5tinliu.portfolio.controller.IAlphaVantageController;
import io.github.ju5tinliu.portfolio.controller.MainController;
import io.github.ju5tinliu.portfolio.controller.PortfolioControllerImpl;
import io.github.ju5tinliu.portfolio.controller.StockControllerImpl;
import io.github.ju5tinliu.portfolio.market.LiveMarketData;
import io.github.ju5tinliu.portfolio.market.PriceHistory;
import io.github.ju5tinliu.portfolio.market.PricePoint;
import io.github.ju5tinliu.portfolio.trading.AccountValuation;
import io.github.ju5tinliu.portfolio.trading.EquityHistory;
import io.github.ju5tinliu.portfolio.trading.Order;
import io.github.ju5tinliu.portfolio.trading.OrderEngine;
import io.github.ju5tinliu.portfolio.trading.OrderService;
import io.github.ju5tinliu.portfolio.trading.OrderStatus;
import io.github.ju5tinliu.portfolio.trading.TradingStore;
import io.github.ju5tinliu.portfolio.view.DialogView;
import io.github.ju5tinliu.portfolio.view.HomeView;
import io.github.ju5tinliu.portfolio.view.MainWindow;
import io.github.ju5tinliu.portfolio.view.StockView;
import io.github.ju5tinliu.portfolio.view.Theme;
import io.github.ju5tinliu.portfolio.view.TopBar;
import io.github.ju5tinliu.portfolio.view.TradeTicket;

/**
 * Starts the application: the desktop window by default, or the console with {@code -text}.
 *
 * <p>All network and order calls run on a background thread; results are applied to the window
 * on Swing's thread. The window refreshes prices every five seconds.
 */
public final class StockPortfolioApp {

  private static final int REFRESH_MS = 5_000;

  private record AccountData(AccountValuation valuation, List<PricePoint> history,
                             List<Order> orders) {
  }

  private final DashboardController dashboard;
  private final GuiController tools;
  private final PriceHistory prices;
  private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
    Thread thread = new Thread(task, "window-data");
    thread.setDaemon(true);
    return thread;
  });
  private final AtomicBoolean refreshing = new AtomicBoolean();
  private MainWindow window;
  private Range range = Range.ALL;
  private String openSymbol;

  private StockPortfolioApp(DashboardController dashboard, GuiController tools,
                            PriceHistory prices) {
    this.dashboard = dashboard;
    this.tools = tools;
    this.prices = prices;
  }

  public static void main(String[] args) {
    if (args.length > 0 && args[0].equalsIgnoreCase("-text")) {
      MainController.main(new String[0]);
      return;
    }
    FlatLightLaf.setup();
    Theme.install();
    SwingUtilities.invokeLater(StockPortfolioApp::start);
  }

  private static void start() {
    File portfoliosDir = new File("portfolios");
    IAlphaVantageController history = new AlphaVantageControllerImpl();
    LiveMarketData live = LiveMarketData.fromEnvironment();
    OrderEngine trading;
    try {
      trading = OrderEngine.load(new TradingStore(new File(MainController.TRADING_FILE)),
          live.quotes());
    } catch (IOException e) {
      JOptionPane.showMessageDialog(null, "Error: " + e.getMessage());
      System.exit(1);
      return;
    }
    PriceHistory prices = new PriceHistory();
    DashboardController dashboard = new DashboardController(trading, live,
        new EquityHistory(new File("trading/equity-history.csv")), prices, Clock.systemUTC());

    DialogView dialogs = new DialogView();
    MainController menu = new MainController(dialogs, new StockControllerImpl(),
        new PortfolioControllerImpl(history, portfoliosDir), history, portfoliosDir, live,
        trading);
    GuiController tools = new GuiController(menu, dialogs, () -> System.exit(0));

    StockPortfolioApp app = new StockPortfolioApp(dashboard, tools, prices);
    app.openWindow(live.isConfigured());
    tools.start();

    trading.addListener(order -> SwingUtilities.invokeLater(() -> app.notify(order)));
    new OrderService(trading, OrderService.DEFAULT_INTERVAL,
        e -> SwingUtilities.invokeLater(() -> app.status("Order service error: "
            + e.getMessage()))).start();
  }

  private void openWindow(boolean live) {
    ZoneId zone = ZoneId.systemDefault();
    TopBar top = new TopBar(dashboard::search, this::openStock, this::openHome, this::runTool);
    HomeView home = new HomeView(this::chooseRange, this::openStock, this::cancel, zone);
    StockView stock = new StockView(this::submit);
    window = new MainWindow(top, home, stock);
    status(live ? "Live prices" : "Live prices off: set FINNHUB_API_KEY");

    JFrame frame = new JFrame("Stock Portfolio Manager");
    frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
    frame.add(window);
    frame.setSize(1280, 820);
    frame.setMinimumSize(new Dimension(1040, 640));
    frame.setLocationRelativeTo(null);
    frame.setVisible(true);

    refresh();
    new Timer(REFRESH_MS, e -> refresh()).start();
  }

  /** Runs a task on the worker thread and hands its result to Swing's thread. */
  private <T> void async(Callable<T> task, Consumer<T> onDone, Consumer<Exception> onError) {
    worker.submit(() -> {
      try {
        T result = task.call();
        SwingUtilities.invokeLater(() -> onDone.accept(result));
      } catch (Exception e) {
        SwingUtilities.invokeLater(() -> onError.accept(e));
      }
    });
  }

  private void refresh() {
    if (!refreshing.compareAndSet(false, true)) {
      return;
    }
    Range chosen = range;
    async(() -> new AccountData(dashboard.refreshAccount(), dashboard.accountHistory(chosen),
        dashboard.orders()), data -> {
          refreshing.set(false);
          HomeView home = window.getHome();
          home.showAccount(data.valuation(), this::recentPrices);
          home.showHistory(data.history());
          home.showOrders(data.orders());
        }, e -> refreshing.set(false));
    if (openSymbol != null && window.isShowingStock()) {
      loadStock(openSymbol, false);
    }
  }

  private List<Double> recentPrices(String symbol) {
    return prices.series(symbol).stream().map(PricePoint::value).collect(Collectors.toList());
  }

  private void openHome() {
    openSymbol = null;
    window.showHome();
    refresh();
  }

  private void openStock(String symbol) {
    openSymbol = symbol.trim().toUpperCase();
    window.getStock().showLoading(openSymbol);
    window.showStock();
    loadStock(openSymbol, true);
  }

  private void loadStock(String symbol, boolean showErrors) {
    async(() -> dashboard.loadStock(symbol), page -> {
      if (symbol.equals(openSymbol)) {
        window.getStock().showPage(page);
      }
    }, e -> {
      if (showErrors && symbol.equals(openSymbol)) {
        window.getStock().showError(symbol, e.getMessage());
      }
    });
  }

  private void chooseRange(Range chosen) {
    range = chosen;
    refresh();
  }

  private void submit(TradeTicket.Request request) {
    TradeTicket ticket = window.getStock().getTicket();
    async(() -> dashboard.placeOrder(request.symbol(), request.side(), request.type(),
        request.shares(), request.price()), order -> {
          ticket.showResult(order.summary(), order.status() != OrderStatus.REJECTED);
          refresh();
          loadStock(request.symbol(), false);
        }, e -> ticket.showResult(e.getMessage(), false));
  }

  private void cancel(long id) {
    async(() -> dashboard.cancelOrder(id), order -> {
      status(order.summary());
      refresh();
    }, e -> status(e.getMessage()));
  }

  private void runTool(int choice) {
    tools.onChoice(choice);
    refresh();
  }

  private void notify(Order order) {
    status(order.summary());
    refresh();
  }

  private void status(String text) {
    window.getTopBar().setStatus(text);
  }
}
