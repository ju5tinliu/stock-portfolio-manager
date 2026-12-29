import java.io.File;
import java.io.IOException;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import controller.commands.AlphaVantageControllerImpl;
import controller.commands.GuiController;
import controller.commands.IAlphaVantageController;
import controller.commands.MainController;
import controller.commands.PortfolioControllerImpl;
import controller.commands.StockControllerImpl;
import market.LiveMarketData;
import trading.Money;
import trading.OrderEngine;
import trading.OrderService;
import trading.TradingStore;
import view.AppPanel;
import view.DialogView;

/**
 * Entry point of the Stock Trading Application. Opens the graphical interface, or the
 * text-based interface when run with {@code -text}.
 */
public final class StockTradingAppGUI {

  private StockTradingAppGUI() {
  }

  /**
   * Starts the application.
   *
   * @param args {@code -text} for the console interface; otherwise the GUI opens
   */
  public static void main(String[] args) {
    if (args.length > 0 && args[0].equalsIgnoreCase("-text")) {
      MainController.main(new String[0]);
      return;
    }
    SwingUtilities.invokeLater(StockTradingAppGUI::openWindow);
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

    JFrame frame = new JFrame("Stock Trading Application");
    GuiController gui = new GuiController(controller, view, () -> System.exit(0));
    AppPanel[] panel = new AppPanel[1];
    Runnable refresh = () -> {
      panel[0].setPortfolioNames(gui.getPortfolioNames());
      showTrading(panel[0], trading);
    };
    panel[0] = new AppPanel(choice -> {
      gui.onChoice(choice);
      refresh.run();
    });

    // The background service fills orders on its own thread; update the window on Swing's.
    trading.addListener(order -> SwingUtilities.invokeLater(() -> {
      panel[0].getOrdersPanel().addLogLine(order.summary());
      refresh.run();
    }));
    new OrderService(trading, OrderService.DEFAULT_INTERVAL,
        e -> SwingUtilities.invokeLater(() -> panel[0].getOrdersPanel()
                .addLogLine("Order service error: " + e.getMessage()))).start();

    frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
    frame.setSize(1000, 900);
    frame.setLocationRelativeTo(null);
    frame.add(panel[0]);
    frame.setVisible(true);

    gui.start();
    refresh.run();
  }

  private static void showTrading(AppPanel panel, OrderEngine trading) {
    long open = trading.getOrders().stream().filter(o -> o.isOpen()).count();
    panel.getOrdersPanel().showSummary("Cash " + Money.dollars(trading.getAccount().getCash())
            + "   Available " + Money.dollars(trading.availableCash()) + "   Open orders "
            + open);
    panel.getOrdersPanel().showOrders(trading.getOrders());
  }
}
