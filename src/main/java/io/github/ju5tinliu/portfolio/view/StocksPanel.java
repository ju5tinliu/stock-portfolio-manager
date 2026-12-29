package io.github.ju5tinliu.portfolio.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

import io.github.ju5tinliu.portfolio.trading.AccountValuation.Holding;
import io.github.ju5tinliu.portfolio.trading.Money;

/**
 * The card listing the stocks held: each row has the ticker, share count, a sparkline of recent
 * prices and the price on a colored pill. Clicking a row opens the stock.
 */
public class StocksPanel extends JPanel {

  private final JPanel rows = new JPanel();
  private final Consumer<String> onOpenStock;

  public StocksPanel(Consumer<String> onOpenStock) {
    super(new BorderLayout());
    this.onOpenStock = onOpenStock;
    setBorder(BorderFactory.createLineBorder(Theme.BORDER, 1, true));
    setPreferredSize(new Dimension(320, 0));

    JLabel title = Theme.label("Stocks", 16f, Font.BOLD, Theme.TEXT);
    title.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
        BorderFactory.createEmptyBorder(16, 20, 16, 20)));
    add(title, BorderLayout.NORTH);

    rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
    rows.setOpaque(false);
    JPanel holder = new JPanel(new BorderLayout());
    holder.add(rows, BorderLayout.NORTH);
    add(holder, BorderLayout.CENTER);
  }

  /**
   * Replaces the rows.
   *
   * @param holdings the stocks held
   * @param history  recent prices for a symbol, oldest first, for its sparkline
   */
  public void showHoldings(List<Holding> holdings, Function<String, List<Double>> history) {
    rows.removeAll();
    if (holdings.isEmpty()) {
      JLabel empty = Theme.label("<html>No stocks yet. Search for a stock to place your first"
          + " order.</html>", 13f, Font.PLAIN, Theme.MUTED);
      empty.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
      rows.add(empty);
    }
    for (Holding h : holdings) {
      rows.add(row(h, history.apply(h.symbol())));
    }
    rows.add(Box.createVerticalGlue());
    revalidate();
    repaint();
  }

  int getRowCount() {
    return (int) java.util.Arrays.stream(rows.getComponents())
        .filter(c -> c instanceof JPanel).count();
  }

  private JPanel row(Holding h, List<Double> prices) {
    JPanel row = new JPanel(new BorderLayout(12, 0));
    row.setOpaque(false);
    row.setBorder(BorderFactory.createEmptyBorder(12, 20, 12, 20));
    row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 64));
    row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

    JPanel name = new JPanel(new BorderLayout());
    name.setOpaque(false);
    name.add(Theme.label(h.symbol(), 14f, Font.BOLD, Theme.TEXT), BorderLayout.NORTH);
    name.add(Theme.label(Money.shares(h.shares()) + (h.shares() == 1 ? " share" : " shares"),
        12f, Font.PLAIN, Theme.MUTED), BorderLayout.SOUTH);
    row.add(name, BorderLayout.WEST);

    Color trend = Theme.trend(h.dayChange());
    LineChart spark = LineChart.sparkline();
    spark.setOpaque(false);
    spark.setData(prices, Double.NaN, trend);
    row.add(spark, BorderLayout.CENTER);

    row.add(new Pill(h.priced() ? Money.dollars(h.price()) : "No price",
        h.priced() ? trend : Theme.MUTED), BorderLayout.EAST);

    row.addMouseListener(new MouseAdapter() {
      @Override
      public void mouseClicked(MouseEvent e) {
        onOpenStock.accept(h.symbol());
      }
    });
    return row;
  }

  /** A price on a rounded, colored background. */
  static final class Pill extends JLabel {
    private final Color color;

    Pill(String text, Color color) {
      super(text, SwingConstants.CENTER);
      this.color = color;
      setForeground(Color.WHITE);
      setFont(Theme.baseFont().deriveFont(Font.BOLD, 12f));
      setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
    }

    Color getColor() {
      return color;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      Graphics2D g = (Graphics2D) graphics.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setColor(color);
      int h = Math.min(getHeight(), 28);
      g.fillRoundRect(0, (getHeight() - h) / 2, getWidth(), h, 8, 8);
      g.dispose();
      super.paintComponent(graphics);
    }
  }
}
