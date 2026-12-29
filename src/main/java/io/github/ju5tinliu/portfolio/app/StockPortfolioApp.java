package io.github.ju5tinliu.portfolio.app;

import java.awt.Dimension;
import java.io.File;
import java.io.IOException;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import com.formdev.flatlaf.FlatLightLaf;

import io.github.ju5tinliu.portfolio.controller.AlphaVantageControllerImpl;
import io.github.ju5tinliu.portfolio.controller.GuiController;
import io.github.ju5tinliu.portfolio.controller.IAlphaVantageController;
import io.github.ju5tinliu.portfolio.controller.MainController;
import io.github.ju5tinliu.portfolio.controller.PortfolioControllerImpl;
import io.github.ju5tinliu.portfolio.controller.StockControllerImpl;
import io.github.ju5tinliu.portfolio.market.LiveMarketData;
import io.github.ju5tinliu.portfolio.trading.OrderEngine;
import io.github.ju5tinliu.portfolio.trading.OrderService;
import io.github.ju5tinliu.portfolio.trading.TradingStore;
import io.github.ju5tinliu.portfolio.view.AppPanel;
import io.github.ju5tinliu.portfolio.view.DialogView;

/**
 * Starts the application: the desktop window by default, or the console with {@code -text}.
 */
public final class StockPortfolioApp {

  private StockPortfolioApp() {
  }

  /**
   * Starts the application.
   *
   * @param args {@code -text} for the console interface
   */
  public static void main(String[] args) {
    if (args.length > 0 && args[0].equalsIgnoreCase("-text")) {
      MainController.main(new String[0]);
      return;
    }
    FlatLightLaf.setup();
    SwingUtilities.invokeLater(StockPortfolioApp::openWindow);
  }

  private static void openWindow() {
    File portfoliosDir = new File("portfolios");
    IAlphaVantageController marketData = new AlphaVantageControllerImpl();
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
    DialogView view = new DialogView();
    MainController controller = new MainController(view, new StockControllerImpl(),
        new PortfolioControllerImpl(marketData, portfoliosDir), marketData, portfoliosDir,
        live, trading);
    GuiController gui = new GuiController(controller, view, () -> System.exit(0));

    AppPanel[] panel = new AppPanel[1];
    Runnable refresh = () -> {
      panel[0].setPortfolioNames(gui.getPortfolioNames());
      panel[0].getOrdersPanel().showAccount(trading.getAccount().getCash(),
          trading.availableCash(),
          trading.getOrders().stream().filter(o -> o.isOpen()).count());
      panel[0].getOrdersPanel().showOrders(trading.getOrders());
    };
    panel[0] = new AppPanel(choice -> {
      gui.onChoice(choice);
      refresh.run();
    });
    panel[0].setStatus(live.isConfigured() ? "Live prices from Finnhub"
        : "Live prices off: set FINNHUB_API_KEY");

    // The order service fills orders on its own thread; update the window on Swing's.
    trading.addListener(order -> SwingUtilities.invokeLater(() -> {
      panel[0].getOrdersPanel().addLogLine(order.summary());
      refresh.run();
    }));
    new OrderService(trading, OrderService.DEFAULT_INTERVAL,
        e -> SwingUtilities.invokeLater(() -> panel[0].getOrdersPanel()
            .addLogLine("Order service error: " + e.getMessage()))).start();

    JFrame frame = new JFrame("Stock Portfolio Manager");
    frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
    frame.add(panel[0]);
    frame.setSize(1120, 760);
    frame.setMinimumSize(new Dimension(900, 600));
    frame.setLocationRelativeTo(null);
    frame.setVisible(true);

    gui.start();
    refresh.run();
  }
}
