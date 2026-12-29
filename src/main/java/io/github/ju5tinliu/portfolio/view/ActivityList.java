package io.github.ju5tinliu.portfolio.view;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.LongConsumer;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

import io.github.ju5tinliu.portfolio.trading.Money;
import io.github.ju5tinliu.portfolio.trading.Order;
import io.github.ju5tinliu.portfolio.trading.OrderStatus;
import io.github.ju5tinliu.portfolio.trading.OrderType;
import io.github.ju5tinliu.portfolio.trading.Side;

/** Orders, newest first, with a cancel link on each open one. */
public class ActivityList extends JPanel {

  static final int MAX_ROWS = 25;
  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);

  private final LongConsumer onCancel;
  private final ZoneId zone;

  public ActivityList(LongConsumer onCancel, ZoneId zone) {
    this.onCancel = onCancel;
    this.zone = zone;
    setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
  }

  /** Replaces the rows; {@code orders} is oldest first. */
  public void showOrders(List<Order> orders) {
    removeAll();
    if (orders.isEmpty()) {
      add(Theme.label("No orders yet.", 13f, Font.PLAIN, Theme.MUTED));
    }
    for (int i = orders.size() - 1, shown = 0; i >= 0 && shown < MAX_ROWS; i--, shown++) {
      add(row(orders.get(i)));
    }
    revalidate();
    repaint();
  }

  static String title(Order o) {
    String type = o.type() == OrderType.STOP_LOSS ? "Stop-loss" : o.type() == OrderType.LIMIT
        ? "Limit" : "Market";
    return o.symbol() + " " + type + (o.side() == Side.BUY ? " Buy" : " Sell");
  }

  static String amount(Order o) {
    switch (o.status()) {
      case FILLED:
        return Money.dollars(o.quantity() * o.fillPrice());
      case PENDING:
        return "Pending";
      case CANCELLED:
        return "Cancelled";
      default:
        return "Rejected";
    }
  }

  static String detail(Order o) {
    String shares = Money.shares(o.quantity()) + (o.quantity() == 1 ? " share" : " shares");
    switch (o.status()) {
      case FILLED:
        return shares + " at " + Money.dollars(o.fillPrice());
      case REJECTED:
        return o.note();
      default:
        return o.type() == OrderType.MARKET ? shares
            : shares + " at " + Money.dollars(o.triggerPrice());
    }
  }

  private JPanel row(Order o) {
    JPanel row = new JPanel(new BorderLayout(16, 0));
    row.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
        BorderFactory.createEmptyBorder(12, 0, 12, 0)));
    row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 70));

    JPanel left = new JPanel(new BorderLayout(0, 2));
    left.add(Theme.label(title(o), 14f, Font.BOLD, Theme.TEXT), BorderLayout.NORTH);
    left.add(Theme.label(DATE.format(o.createdAt().atZone(zone)), 12f, Font.PLAIN,
        Theme.MUTED), BorderLayout.SOUTH);
    row.add(left, BorderLayout.WEST);

    JPanel right = new JPanel(new BorderLayout(0, 2));
    JLabel amount = Theme.label(amount(o), 14f, Font.BOLD,
        o.status() == OrderStatus.REJECTED ? Theme.LOSS : Theme.TEXT);
    amount.setHorizontalAlignment(JLabel.RIGHT);
    right.add(amount, BorderLayout.NORTH);
    JLabel detail = Theme.label(detail(o), 12f, Font.PLAIN, Theme.MUTED);
    detail.setHorizontalAlignment(JLabel.RIGHT);
    right.add(detail, BorderLayout.SOUTH);
    if (o.isOpen()) {
      JButton cancel = Theme.linkButton("Cancel");
      cancel.setForeground(Theme.LOSS);
      cancel.addActionListener(e -> onCancel.accept(o.id()));
      JPanel middle = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
      middle.add(cancel);
      row.add(middle, BorderLayout.CENTER);
    }
    right.setPreferredSize(new Dimension(150, right.getPreferredSize().height));
    row.add(right, BorderLayout.EAST);
    return row;
  }
}
