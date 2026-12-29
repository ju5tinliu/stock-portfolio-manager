package io.github.ju5tinliu.portfolio.view;

import java.awt.BorderLayout;
import java.awt.CardLayout;

import javax.swing.JPanel;

/** The window's content: the top bar above either the account page or a stock page. */
public class MainWindow extends JPanel {

  static final String HOME = "home";
  static final String STOCK = "stock";

  private final CardLayout pages = new CardLayout();
  private final JPanel body = new JPanel(pages);
  private final TopBar topBar;
  private final HomeView home;
  private final StockView stock;
  private String current = HOME;

  public MainWindow(TopBar topBar, HomeView home, StockView stock) {
    super(new BorderLayout());
    this.topBar = topBar;
    this.home = home;
    this.stock = stock;
    add(topBar, BorderLayout.NORTH);
    body.add(home, HOME);
    body.add(stock, STOCK);
    add(body, BorderLayout.CENTER);
  }

  public void showHome() {
    current = HOME;
    pages.show(body, HOME);
  }

  public void showStock() {
    current = STOCK;
    pages.show(body, STOCK);
  }

  public boolean isShowingStock() {
    return STOCK.equals(current);
  }

  public TopBar getTopBar() {
    return topBar;
  }

  public HomeView getHome() {
    return home;
  }

  public StockView getStock() {
    return stock;
  }
}
