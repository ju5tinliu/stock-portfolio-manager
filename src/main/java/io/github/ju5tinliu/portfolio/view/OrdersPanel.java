package io.github.ju5tinliu.portfolio.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.Arrays;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import io.github.ju5tinliu.portfolio.trading.Money;
import io.github.ju5tinliu.portfolio.trading.Order;
import io.github.ju5tinliu.portfolio.trading.OrderStatus;

/**
 * The paper-trading dashboard: account figures, the orders (newest first) and a log of orders
 * the background service filled.
 */
public class OrdersPanel extends JPanel {

  static final String[] COLUMNS = {"#", "Order", "Status", "Fill price"};

  private static final int MAX_LOG_LINES = 100;

  private final JLabel cash = new JLabel("-");
  private final JLabel available = new JLabel("-");
  private final JLabel openOrders = new JLabel("-");
  private final DefaultTableModel model = new DefaultTableModel(COLUMNS, 0) {
    @Override
    public boolean isCellEditable(int row, int column) {
      return false;
    }
  };
  private final JTextArea log = new JTextArea(5, 30);

  /**
   * Builds the panel.
   */
  public OrdersPanel() {
    super(new BorderLayout(0, 16));

    JPanel cards = new JPanel(new GridLayout(1, 3, 12, 0));
    cards.add(card("Cash", cash));
    cards.add(card("Available to trade", available));
    cards.add(card("Open orders", openOrders));
    add(cards, BorderLayout.NORTH);

    JTable table = table();
    JScrollPane tableScroll = new JScrollPane(table);
    tableScroll.setColumnHeaderView(table.getTableHeader());
    add(section("Orders", tableScroll), BorderLayout.CENTER);

    log.setEditable(false);
    log.setLineWrap(true);
    log.setWrapStyleWord(true);
    add(section("Activity", new JScrollPane(log)), BorderLayout.SOUTH);
  }

  private static JPanel card(String caption, JLabel value) {
    JPanel card = new JPanel(new BorderLayout(0, 4));
    Color background = UIManager.getColor("TextField.background");
    if (background != null) {
      card.setBackground(background);
    }
    card.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(borderColor(), 1, true),
        BorderFactory.createEmptyBorder(10, 14, 10, 14)));
    JLabel label = new JLabel(caption);
    label.setForeground(AppPanel.mutedColor());
    value.setFont(value.getFont().deriveFont(Font.BOLD, 20f));
    card.add(label, BorderLayout.NORTH);
    card.add(value, BorderLayout.CENTER);
    return card;
  }

  private static JPanel section(String title, Component body) {
    JPanel panel = new JPanel(new BorderLayout(0, 8));
    JLabel heading = new JLabel(title);
    heading.setFont(heading.getFont().deriveFont(Font.BOLD, 14f));
    panel.add(heading, BorderLayout.NORTH);
    panel.add(body, BorderLayout.CENTER);
    return panel;
  }

  private JTable table() {
    JTable table = new JTable(model);
    table.setFillsViewportHeight(true);
    table.setRowHeight(26);
    table.setShowVerticalLines(false);
    table.getTableHeader().setReorderingAllowed(false);
    table.getColumnModel().getColumn(0).setMaxWidth(50);
    table.getColumnModel().getColumn(2).setMaxWidth(110);
    table.getColumnModel().getColumn(3).setMaxWidth(120);
    table.getColumnModel().getColumn(2).setCellRenderer(new StatusRenderer());
    DefaultTableCellRenderer right = new DefaultTableCellRenderer();
    right.setHorizontalAlignment(SwingConstants.RIGHT);
    table.getColumnModel().getColumn(3).setCellRenderer(right);
    return table;
  }

  /** Colors the status column so fills, rejections and open orders stand out. */
  private static final class StatusRenderer extends DefaultTableCellRenderer {
    @Override
    public Component getTableCellRendererComponent(JTable table, Object value,
        boolean selected, boolean focused, int row, int column) {
      super.getTableCellRendererComponent(table, value, selected, focused, row, column);
      if (!selected) {
        setForeground(statusColor(String.valueOf(value)));
      }
      return this;
    }
  }

  static Color statusColor(String status) {
    switch (OrderStatus.valueOf(status.toUpperCase())) {
      case FILLED:
        return new Color(0x1A7F37);
      case REJECTED:
        return new Color(0xCF222E);
      case PENDING:
        return new Color(0x9A6700);
      default:
        return AppPanel.mutedColor();
    }
  }

  private static Color borderColor() {
    Color color = UIManager.getColor("Component.borderColor");
    return color != null ? color : Color.LIGHT_GRAY;
  }

  /**
   * Shows the account figures.
   *
   * @param cashBalance  cash in the account
   * @param availableNow cash not set aside for open buy orders
   * @param open         the number of open orders
   */
  public void showAccount(double cashBalance, double availableNow, long open) {
    cash.setText(Money.dollars(cashBalance));
    available.setText(Money.dollars(availableNow));
    openOrders.setText(Long.toString(open));
  }

  /**
   * Replaces the order table.
   *
   * @param orders every order, oldest first; shown newest first
   */
  public void showOrders(List<Order> orders) {
    model.setRowCount(0);
    for (int i = orders.size() - 1; i >= 0; i--) {
      Order o = orders.get(i);
      model.addRow(new Object[] {o.id(), o.describe(), o.status().name().toLowerCase(),
          o.fillPrice() > 0 ? Money.dollars(o.fillPrice()) : ""});
    }
  }

  /**
   * Adds a line to the activity log, keeping the most recent lines.
   *
   * @param line the text to add
   */
  public void addLogLine(String line) {
    log.append((log.getText().isEmpty() ? "" : "\n") + line);
    String[] lines = log.getText().split("\n");
    if (lines.length > MAX_LOG_LINES) {
      log.setText(String.join("\n",
          Arrays.copyOfRange(lines, lines.length - MAX_LOG_LINES, lines.length)));
    }
    log.setCaretPosition(log.getDocument().getLength());
  }

  String[] getAccountFigures() {
    return new String[] {cash.getText(), available.getText(), openOrders.getText()};
  }

  DefaultTableModel getModel() {
    return model;
  }

  String getLogText() {
    return log.getText();
  }
}
