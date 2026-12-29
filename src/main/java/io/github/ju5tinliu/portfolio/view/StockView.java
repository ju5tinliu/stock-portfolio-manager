package io.github.ju5tinliu.portfolio.view;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

import io.github.ju5tinliu.portfolio.controller.DashboardController.StockPage;
import io.github.ju5tinliu.portfolio.market.PricePoint;
import io.github.ju5tinliu.portfolio.market.Quote;
import io.github.ju5tinliu.portfolio.trading.AccountValuation.Holding;
import io.github.ju5tinliu.portfolio.trading.Money;

/**
 * A stock's page: name, live price and today's change, an intraday chart against the previous
 * close, key figures, the user's position, and the order ticket.
 */
public class StockView extends JPanel {

  private final JLabel name = Theme.label(" ", 14f, Font.PLAIN, Theme.MUTED);
  private final JLabel price = Theme.label(" ", 36f, Font.BOLD, Theme.TEXT);
  private final JLabel change = Theme.label(" ", 14f, Font.BOLD, Theme.GAIN);
  private final LineChart chart = new LineChart();
  private final JLabel chartNote = Theme.label("Today, from the open. Dotted line: previous"
      + " close.", 12f, Font.PLAIN, Theme.MUTED);
  private final JPanel stats = new JPanel(new GridLayout(0, 4, 24, 12));
  private final JPanel position = new JPanel(new GridLayout(0, 4, 24, 12));
  private final JLabel positionTitle = Theme.label("Your position", 20f, Font.BOLD, Theme.TEXT);
  private final TradeTicket ticket;
  private Quote quote;
  private List<PricePoint> prices = List.of();

  public StockView(Consumer<TradeTicket.Request> onSubmit) {
    super(new BorderLayout(32, 0));
    ticket = new TradeTicket(onSubmit);
    setBorder(BorderFactory.createEmptyBorder(28, 40, 28, 40));

    JPanel main = new JPanel();
    main.setLayout(new BoxLayout(main, BoxLayout.Y_AXIS));
    main.add(left(name));
    main.add(left(price));
    main.add(left(change));
    chart.setScrubListener(this::scrub);
    chart.setMaximumSize(new Dimension(Integer.MAX_VALUE, 280));
    main.add(left(chart));
    main.add(left(chartNote));
    main.add(Box.createVerticalStrut(24));
    main.add(left(section("Key statistics")));
    main.add(left(capped(stats)));
    main.add(Box.createVerticalStrut(24));
    main.add(left(section("Your position", positionTitle)));
    main.add(left(capped(position)));
    main.add(Box.createVerticalGlue());

    JScrollPane scroll = new JScrollPane(main);
    scroll.getVerticalScrollBar().setUnitIncrement(16);
    add(scroll, BorderLayout.CENTER);

    JPanel side = new JPanel();
    side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
    side.add(ticket);
    side.add(Box.createVerticalGlue());
    add(side, BorderLayout.EAST);
  }

  private static JComponent left(JComponent c) {
    c.setAlignmentX(Component.LEFT_ALIGNMENT);
    return c;
  }

  private static JComponent capped(JComponent c) {
    c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height + 40));
    return c;
  }

  private static JLabel section(String title) {
    return section(title, Theme.label(title, 20f, Font.BOLD, Theme.TEXT));
  }

  private static JLabel section(String title, JLabel label) {
    label.setText(title);
    label.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createEmptyBorder(0, 0, 10, 0),
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
            BorderFactory.createEmptyBorder(0, 0, 8, 0))));
    label.setMaximumSize(new Dimension(Integer.MAX_VALUE, label.getPreferredSize().height));
    return label;
  }

  private static JPanel stat(String caption, String value) {
    JPanel cell = new JPanel(new BorderLayout(0, 2));
    cell.add(Theme.label(caption, 12f, Font.PLAIN, Theme.MUTED), BorderLayout.NORTH);
    cell.add(Theme.label(value, 15f, Font.BOLD, Theme.TEXT), BorderLayout.CENTER);
    return cell;
  }

  /** Shows a placeholder while a stock loads. */
  public void showLoading(String symbol) {
    name.setText(symbol);
    price.setText(" ");
    change.setText("Loading...");
    change.setForeground(Theme.MUTED);
    chart.setData(List.of(), Double.NaN, Theme.GAIN);
  }

  /** Shows why a stock couldn't be loaded. */
  public void showError(String symbol, String text) {
    name.setText(symbol);
    price.setText(" ");
    change.setText(text);
    change.setForeground(Theme.LOSS);
  }

  /** Fills the page from freshly loaded data. */
  public void showPage(StockPage page) {
    quote = page.quote();
    prices = page.prices();
    name.setText(page.symbol() + "  " + Theme.companyName(page.name()));
    showPrice();

    List<Double> values = new ArrayList<>();
    prices.forEach(p -> values.add(p.value()));
    chart.setData(values, quote.previousClose(), Theme.trend(quote.change()));

    stats.removeAll();
    stats.add(stat("Open", Money.dollars(quote.open())));
    stats.add(stat("High", Money.dollars(quote.high())));
    stats.add(stat("Low", Money.dollars(quote.low())));
    stats.add(stat("Previous close", Money.dollars(quote.previousClose())));
    stats.add(stat("Price", Money.dollars(quote.price())));
    stats.add(stat("Change", Theme.change(quote.change(), quote.percentChange())));
    stats.add(stat("Day range", Money.dollars(quote.low()) + " - " + Money.dollars(quote.high())));
    stats.add(stat("Symbol", page.symbol()));

    Holding h = page.holding();
    position.removeAll();
    positionTitle.setVisible(h != null);
    position.setVisible(h != null);
    if (h != null) {
      position.add(stat("Shares", Money.shares(h.shares())));
      position.add(stat("Average cost", Money.dollars(h.averageCost())));
      position.add(stat("Market value", Money.dollars(h.marketValue())));
      position.add(stat("Total return", Theme.change(h.totalReturn(),
          h.averageCost() > 0 ? 100 * (h.price() - h.averageCost()) / h.averageCost() : 0)));
      position.add(stat("Today's return", Theme.change(h.dayChange(), h.dayChangePercent())));
    }
    ticket.setStock(page.symbol(), quote.price(), page.buyingPower(), page.sharesAvailable());
    revalidate();
    repaint();
  }

  private void showPrice() {
    price.setText(Money.dollars(quote.price()));
    change.setText(Theme.change(quote.change(), quote.percentChange()) + " Today");
    change.setForeground(Theme.trend(quote.change()));
  }

  private void scrub(int index) {
    if (quote == null) {
      return;
    }
    if (index < 0 || index >= prices.size()) {
      showPrice();
      return;
    }
    double value = prices.get(index).value();
    double diff = value - quote.previousClose();
    price.setText(Money.dollars(value));
    change.setText(Theme.change(diff, quote.previousClose() > 0
        ? 100 * diff / quote.previousClose() : 0));
    change.setForeground(Theme.trend(diff));
  }

  public TradeTicket getTicket() {
    return ticket;
  }

  String getPriceText() {
    return price.getText();
  }

  String getChangeText() {
    return change.getText();
  }

  String getNameText() {
    return name.getText();
  }

  LineChart getChart() {
    return chart;
  }

  boolean isPositionShown() {
    return position.isVisible();
  }
}
