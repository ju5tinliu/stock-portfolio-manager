package io.github.ju5tinliu.portfolio.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import io.github.ju5tinliu.portfolio.trading.Money;
import io.github.ju5tinliu.portfolio.trading.OrderType;
import io.github.ju5tinliu.portfolio.trading.Side;

/**
 * The order ticket beside a stock: buy or sell, order type, shares and price, a live estimate,
 * and a two-step review then submit.
 */
public class TradeTicket extends JPanel {

  /** An order as entered on the ticket. */
  public record Request(String symbol, Side side, OrderType type, double shares, double price) {
  }

  private static final String[] TYPE_NAMES = {"Market order", "Limit order", "Stop-loss order"};

  private final TradeTicketModel model = new TradeTicketModel();
  private final JButton buyTab = Theme.linkButton("Buy");
  private final JButton sellTab = Theme.linkButton("Sell");
  private final JComboBox<String> type = new JComboBox<>(TYPE_NAMES);
  private final JTextField shares = new JTextField();
  private final JTextField price = new JTextField();
  private final JLabel priceLabel = Theme.label("Limit price", 13f, Font.PLAIN, Theme.TEXT);
  private final JPanel priceRow = new JPanel(new BorderLayout(12, 0));
  private final JLabel marketPrice = Theme.label("-", 13f, Font.BOLD, Theme.TEXT);
  private final JLabel estimateLabel = Theme.label("Estimated cost", 13f, Font.BOLD, Theme.TEXT);
  private final JLabel estimate = Theme.label("$0.00", 13f, Font.BOLD, Theme.TEXT);
  private final JLabel review = Theme.label(" ", 13f, Font.PLAIN, Theme.TEXT);
  private final JButton action = Theme.pillButton("Review order", Theme.GAIN);
  private final JButton edit = Theme.linkButton("Edit");
  private final JLabel message = Theme.label(" ", 12f, Font.PLAIN, Theme.MUTED);
  private final JLabel footer = Theme.label(" ", 12f, Font.PLAIN, Theme.MUTED);
  private final Consumer<Request> onSubmit;
  private boolean reviewing;

  public TradeTicket(Consumer<Request> onSubmit) {
    this.onSubmit = onSubmit;
    setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
    setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(Theme.BORDER, 1, true),
        BorderFactory.createEmptyBorder(20, 24, 20, 24)));
    setPreferredSize(new Dimension(320, 470));
    setMaximumSize(new Dimension(320, 520));

    JPanel tabs = new JPanel(new GridLayout(1, 2));
    tabs.add(buyTab);
    tabs.add(sellTab);
    buyTab.addActionListener(e -> chooseSide(Side.BUY));
    sellTab.addActionListener(e -> chooseSide(Side.SELL));
    tabs.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER));
    add(fullWidth(tabs));
    add(Box.createVerticalStrut(16));

    type.addActionListener(e -> {
      model.setType(OrderType.values()[type.getSelectedIndex()]);
      refresh();
    });
    add(fullWidth(row("Order type", type)));
    add(Box.createVerticalStrut(12));
    shares.putClientProperty("JTextField.placeholderText", "0");
    shares.setHorizontalAlignment(JTextField.RIGHT);
    onChange(shares, () -> model.setSharesText(shares.getText()));
    add(fullWidth(row("Shares", shares)));
    add(Box.createVerticalStrut(12));
    price.putClientProperty("JTextField.placeholderText", "$0.00");
    price.setHorizontalAlignment(JTextField.RIGHT);
    onChange(price, () -> model.setPriceText(price.getText()));
    priceRow.add(priceLabel, BorderLayout.WEST);
    priceRow.add(sized(price), BorderLayout.EAST);
    add(fullWidth(priceRow));
    add(Box.createVerticalStrut(12));
    add(fullWidth(row("Market price", marketPrice)));
    add(Box.createVerticalStrut(16));

    JPanel total = new JPanel(new BorderLayout());
    total.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.BORDER),
        BorderFactory.createEmptyBorder(16, 0, 0, 0)));
    total.add(estimateLabel, BorderLayout.WEST);
    total.add(estimate, BorderLayout.EAST);
    add(fullWidth(total));
    add(Box.createVerticalStrut(12));
    add(fullWidth(review));
    add(Box.createVerticalStrut(12));

    action.addActionListener(e -> act());
    action.setAlignmentX(Component.CENTER_ALIGNMENT);
    action.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
    add(action);
    edit.addActionListener(e -> setReviewing(false));
    edit.setAlignmentX(Component.CENTER_ALIGNMENT);
    add(edit);
    add(fullWidth(message));
    add(Box.createVerticalGlue());
    footer.setHorizontalAlignment(JLabel.CENTER);
    add(fullWidth(footer));
    chooseSide(Side.BUY);
  }

  private static JComponent fullWidth(JComponent c) {
    c.setAlignmentX(Component.CENTER_ALIGNMENT);
    c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height + 8));
    return c;
  }

  private static JComponent sized(JComponent field) {
    field.setPreferredSize(new Dimension(130, 34));
    return field;
  }

  private JPanel row(String label, JComponent field) {
    JPanel row = new JPanel(new BorderLayout(12, 0));
    row.add(Theme.label(label, 13f, Font.PLAIN, Theme.TEXT), BorderLayout.WEST);
    row.add(field instanceof JLabel ? field : sized(field), BorderLayout.EAST);
    return row;
  }

  private void onChange(JTextField field, Runnable update) {
    field.getDocument().addDocumentListener(new DocumentListener() {
      @Override
      public void insertUpdate(DocumentEvent e) {
        changed();
      }

      @Override
      public void removeUpdate(DocumentEvent e) {
        changed();
      }

      @Override
      public void changedUpdate(DocumentEvent e) {
        changed();
      }

      private void changed() {
        update.run();
        setReviewing(false);
        refresh();
      }
    });
  }

  /** Loads a stock into the ticket, keeping what the user has typed. */
  public void setStock(String symbol, double priceNow, double buyingPower, double sharesNow) {
    model.setStock(symbol, priceNow, buyingPower, sharesNow);
    refresh();
  }

  void chooseSide(Side side) {
    model.setSide(side);
    type.setSelectedIndex(model.getType().ordinal());
    setReviewing(false);
    refresh();
  }

  private void refresh() {
    String symbol = model.getSymbol();
    boolean buy = model.getSide() == Side.BUY;
    Color accent = buy ? Theme.GAIN : Theme.LOSS;
    buyTab.setText("Buy " + symbol);
    sellTab.setText("Sell " + symbol);
    buyTab.setForeground(buy ? accent : Theme.TEXT);
    sellTab.setForeground(buy ? Theme.TEXT : accent);
    action.setBackground(accent);

    OrderType orderType = model.getType();
    priceRow.setVisible(orderType != OrderType.MARKET);
    priceLabel.setText(orderType == OrderType.STOP_LOSS ? "Stop price" : "Limit price");
    marketPrice.setText(model.getMarketPrice() > 0 ? Money.dollars(model.getMarketPrice()) : "-");
    estimateLabel.setText(buy ? "Estimated cost" : "Estimated credit");
    estimate.setText(Money.dollars(model.estimatedTotal()));
    footer.setText(model.footer());
  }

  private void act() {
    if (!reviewing) {
      String problem = model.validate();
      if (!problem.isEmpty()) {
        showMessage(problem, false);
        return;
      }
      setReviewing(true);
      return;
    }
    setReviewing(false);
    action.setEnabled(false);
    onSubmit.accept(new Request(model.getSymbol(), model.getSide(), model.getType(),
        model.shares(), model.triggerPrice()));
  }

  private void setReviewing(boolean on) {
    reviewing = on;
    action.setText(on ? "Submit order" : "Review order");
    review.setText(on ? "<html>" + model.reviewText() + "</html>" : " ");
    edit.setVisible(on);
    if (on) {
      message.setText(" ");
    }
  }

  /** Shows the result of a submitted order and readies the ticket for the next one. */
  public void showResult(String text, boolean ok) {
    action.setEnabled(true);
    if (ok) {
      shares.setText("");
      price.setText("");
    }
    showMessage(text, ok);
  }

  private void showMessage(String text, boolean ok) {
    message.setText("<html>" + text + "</html>");
    message.setForeground(ok ? Theme.GAIN : Theme.LOSS);
  }

  TradeTicketModel getModel() {
    return model;
  }

  JButton getActionButton() {
    return action;
  }

  JTextField getSharesField() {
    return shares;
  }

  JTextField getPriceField() {
    return price;
  }

  JComboBox<String> getTypeBox() {
    return type;
  }

  String getMessage() {
    return message.getText();
  }

  String getReview() {
    return review.getText();
  }

  String getEstimate() {
    return estimate.getText();
  }
}
