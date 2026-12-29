package io.github.ju5tinliu.portfolio.view;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongConsumer;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

import io.github.ju5tinliu.portfolio.controller.DashboardController.Range;
import io.github.ju5tinliu.portfolio.market.PricePoint;
import io.github.ju5tinliu.portfolio.trading.AccountValuation;
import io.github.ju5tinliu.portfolio.trading.Money;
import io.github.ju5tinliu.portfolio.trading.Order;

/**
 * The account page: total value with today's change, a chart of the account's value, buying
 * power, recent orders, and the list of stocks held.
 */
public class HomeView extends JPanel {

  private static final DateTimeFormatter WHEN =
      DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US);

  private final JLabel value = Theme.label("$0.00", 36f, Font.BOLD, Theme.TEXT);
  private final JLabel change = Theme.label(" ", 14f, Font.BOLD, Theme.GAIN);
  private final LineChart chart = new LineChart();
  private final List<JButton> rangeButtons = new ArrayList<>();
  private final JLabel buyingPower = Theme.label("$0.00", 16f, Font.BOLD, Theme.TEXT);
  private final ActivityList activity;
  private final StocksPanel stocks;
  private final ZoneId zone;
  private AccountValuation valuation;
  private List<PricePoint> history = List.of();

  /**
   * Builds the page.
   *
   * @param onRange     called when a chart range is chosen
   * @param onOpenStock opens a stock page
   * @param onCancel    cancels an open order by its number
   * @param zone        the time zone for dates
   */
  public HomeView(Consumer<Range> onRange, Consumer<String> onOpenStock, LongConsumer onCancel,
                  ZoneId zone) {
    super(new BorderLayout(32, 0));
    this.zone = zone;
    this.activity = new ActivityList(onCancel, zone);
    this.stocks = new StocksPanel(onOpenStock);
    setBorder(BorderFactory.createEmptyBorder(28, 40, 28, 40));

    JPanel main = new JPanel();
    main.setLayout(new BoxLayout(main, BoxLayout.Y_AXIS));
    main.add(left(Theme.label("Investing", 14f, Font.PLAIN, Theme.MUTED)));
    main.add(left(value));
    main.add(left(change));
    chart.setEmptyText("Your account value will be charted here.");
    chart.setScrubListener(this::scrub);
    main.add(left(chart));
    main.add(left(rangeBar(onRange)));
    main.add(left(buyingPowerRow()));
    JLabel recent = Theme.label("Recent activity", 20f, Font.BOLD, Theme.TEXT);
    recent.setBorder(BorderFactory.createEmptyBorder(28, 0, 8, 0));
    main.add(left(recent));
    main.add(left(activity));

    JScrollPane scroll = new JScrollPane(main);
    scroll.getVerticalScrollBar().setUnitIncrement(16);
    add(scroll, BorderLayout.CENTER);
    add(stocks, BorderLayout.EAST);
    selectRange(Range.ALL);
  }

  private static Component left(JComponent c) {
    c.setAlignmentX(Component.LEFT_ALIGNMENT);
    return c;
  }

  private JPanel rangeBar(Consumer<Range> onRange) {
    JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    bar.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
        BorderFactory.createEmptyBorder(8, 0, 8, 0)));
    for (Range range : Range.values()) {
      JButton button = Theme.linkButton(range.label());
      button.putClientProperty("range", range);
      button.addActionListener(e -> {
        selectRange(range);
        onRange.accept(range);
      });
      rangeButtons.add(button);
      bar.add(button);
    }
    bar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 52));
    return bar;
  }

  void selectRange(Range selected) {
    for (JButton button : rangeButtons) {
      boolean on = button.getClientProperty("range") == selected;
      button.setForeground(on ? Theme.GAIN : Theme.TEXT);
    }
  }

  private JPanel buyingPowerRow() {
    JPanel row = new JPanel(new BorderLayout());
    row.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
        BorderFactory.createEmptyBorder(16, 0, 16, 0)));
    row.add(Theme.label("Buying power", 16f, Font.PLAIN, Theme.TEXT), BorderLayout.WEST);
    row.add(buyingPower, BorderLayout.EAST);
    row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 60));
    return row;
  }

  /** Shows the account figures and the stocks held. */
  public void showAccount(AccountValuation account, Function<String, List<Double>> prices) {
    this.valuation = account;
    showValue();
    buyingPower.setText(Money.dollars(account.buyingPower()));
    stocks.showHoldings(account.holdings(), prices);
  }

  private void showValue() {
    value.setText(Money.dollars(valuation.totalValue()));
    change.setText(Theme.change(valuation.dayChange(), valuation.dayChangePercent()) + " Today");
    change.setForeground(Theme.trend(valuation.dayChange()));
  }

  /** Shows the account value over the chosen range. */
  public void showHistory(List<PricePoint> points) {
    this.history = points;
    List<Double> values = new ArrayList<>();
    points.forEach(p -> values.add(p.value()));
    double first = values.isEmpty() ? 0 : values.get(0);
    double last = values.isEmpty() ? 0 : values.get(values.size() - 1);
    chart.setData(values, Double.NaN, Theme.trend(last - first));
  }

  /** While the mouse is over the chart, the headline shows the value at that point. */
  private void scrub(int index) {
    if (index < 0 || index >= history.size()) {
      if (valuation != null) {
        showValue();
      }
      return;
    }
    PricePoint point = history.get(index);
    double first = history.get(0).value();
    value.setText(Money.dollars(point.value()));
    change.setText(Theme.change(point.value() - first,
        first > 0 ? 100 * (point.value() - first) / first : 0) + "  " + WHEN.format(
        point.time().atZone(zone)));
    change.setForeground(Theme.trend(point.value() - first));
  }

  /** Shows the orders, newest first. */
  public void showOrders(List<Order> orders) {
    activity.showOrders(orders);
  }

  String getValueText() {
    return value.getText();
  }

  String getChangeText() {
    return change.getText();
  }

  String getBuyingPowerText() {
    return buyingPower.getText();
  }

  LineChart getChart() {
    return chart;
  }

  StocksPanel getStocks() {
    return stocks;
  }

  ActivityList getActivity() {
    return activity;
  }

  List<JButton> getRangeButtons() {
    return rangeButtons;
  }
}
