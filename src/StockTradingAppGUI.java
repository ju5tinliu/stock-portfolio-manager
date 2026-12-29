import java.io.File;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import controller.commands.AlphaVantageControllerImpl;
import controller.commands.GuiController;
import controller.commands.IAlphaVantageController;
import controller.commands.MainController;
import controller.commands.PortfolioControllerImpl;
import controller.commands.StockControllerImpl;
import market.LiveMarketData;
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
    DialogView view = new DialogView();
    MainController controller = new MainController(view, new StockControllerImpl(),
            new PortfolioControllerImpl(marketData, portfoliosDir), marketData, portfoliosDir,
            LiveMarketData.fromEnvironment());

    JFrame frame = new JFrame("Stock Trading Application");
    GuiController gui = new GuiController(controller, view, () -> System.exit(0));
    AppPanel[] panel = new AppPanel[1];
    panel[0] = new AppPanel(choice -> {
      gui.onChoice(choice);
      panel[0].setPortfolioNames(gui.getPortfolioNames());
    });

    frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
    frame.setSize(820, 820);
    frame.setLocationRelativeTo(null);
    frame.add(panel[0]);
    frame.setVisible(true);

    gui.start();
    panel[0].setPortfolioNames(gui.getPortfolioNames());
  }
}
