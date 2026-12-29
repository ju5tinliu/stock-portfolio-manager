package io.github.ju5tinliu.portfolio.view;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.table.DefaultTableModel;

import io.github.ju5tinliu.portfolio.trading.Money;
import io.github.ju5tinliu.portfolio.trading.Order;

/**
 * Shows the paper-trading account: a cash summary, the orders (newest first), and a log of
 * orders the background service filled.
 */
public class OrdersPanel extends JPanel {

  /** Table column headings. */
  static final String[] COLUMNS = {"#", "Order", "Status", "Fill price"};

  private static final int MAX_LOG_LINES = 100;

  private final JLabel summary = new JLabel(" ");
  private final DefaultTableModel model = new DefaultTableModel(COLUMNS, 0) {
    @Override
    public boolean isCellEditable(int row, int column) {
      return false;
    }
  };
  private final JTextArea log = new JTextArea(4, 30);

  /**
   * Builds the panel.
   */
  public OrdersPanel() {
    super(new BorderLayout(5, 5));
    setBorder(BorderFactory.createTitledBorder("Paper trading"));
    add(summary, BorderLayout.NORTH);

    JTable table = new JTable(model);
    table.setFillsViewportHeight(true);
    table.getColumnModel().getColumn(0).setMaxWidth(40);
    JScrollPane tableScroll = new JScrollPane(table);
    tableScroll.setPreferredSize(new Dimension(420, 180));
    add(tableScroll, BorderLayout.CENTER);

    log.setEditable(false);
    log.setLineWrap(true);
    log.setWrapStyleWord(true);
    add(new JScrollPane(log), BorderLayout.SOUTH);
  }

  /**
   * Shows the account summary line.
   *
   * @param text the summary, e.g. cash and open order count
   */
  public void showSummary(String text) {
    summary.setText(text);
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
              java.util.Arrays.copyOfRange(lines, lines.length - MAX_LOG_LINES, lines.length)));
    }
    log.setCaretPosition(log.getDocument().getLength());
  }

  String getSummaryText() {
    return summary.getText();
  }

  DefaultTableModel getModel() {
    return model;
  }

  String getLogText() {
    return log.getText();
  }
}
