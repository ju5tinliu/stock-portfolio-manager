package io.github.ju5tinliu.portfolio.view;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Image;
import java.net.URL;
import java.util.List;
import java.util.function.IntConsumer;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/**
 * The main window's content: a column of action buttons, a picture, and a list of portfolios.
 * Each button reports its menu number (the same numbers as the console menu) to a listener.
 */
public class AppPanel extends JPanel {

  /** Button labels, paired with {@link #CHOICES}. */
  static final String[] LABELS = {
    "View Stock Gain/Loss",
    "View x-Day Moving Average",
    "View x-Day Crossovers",
    "Create Portfolio",
    "View Portfolio Value",
    "Add Stock",
    "Remove Stock",
    "View Portfolio Value Distribution",
    "Determine Portfolio Composition on Date",
    "Rebalance Portfolio",
    "Clear Portfolio",
    "Reload Portfolios",
    "Get Live Quotes",
    "Search Symbols",
    "View API and Order Stats",
    "Place Order",
    "View Orders",
    "Cancel Order",
    "View Paper Account",
    "Exit"
  };

  /** Menu number for each button. */
  static final int[] CHOICES = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 14, 15, 16, 17, 18, 19, 20, 0};

  private final DefaultComboBoxModel<String> portfolioModel = new DefaultComboBoxModel<>();
  private final OrdersPanel ordersPanel = new OrdersPanel();

  /**
   * Builds the panel.
   *
   * @param onChoice called with the menu number when a button is clicked
   */
  public AppPanel(IntConsumer onChoice) {
    super(new BorderLayout(10, 10));

    JLabel titleLabel = new JLabel("Stock Simulation", SwingConstants.CENTER);
    titleLabel.setFont(new Font("Serif", Font.BOLD, 24));
    add(titleLabel, BorderLayout.NORTH);

    JPanel buttonPanel = new JPanel(new GridLayout(LABELS.length, 1, 10, 10));
    for (int i = 0; i < LABELS.length; i++) {
      JButton button = new JButton(LABELS[i]);
      int choice = CHOICES[i];
      button.addActionListener(e -> onChoice.accept(choice));
      buttonPanel.add(button);
    }
    add(buttonPanel, BorderLayout.WEST);

    JPanel rightPanel = new JPanel();
    rightPanel.setLayout(new BoxLayout(rightPanel, BoxLayout.Y_AXIS));
    rightPanel.add(imagePanel());

    JPanel portfolioPanel = new JPanel();
    portfolioPanel.setBorder(BorderFactory.createTitledBorder("Portfolios"));
    portfolioPanel.setLayout(new BoxLayout(portfolioPanel, BoxLayout.X_AXIS));
    portfolioPanel.add(new JComboBox<>(portfolioModel));
    rightPanel.add(portfolioPanel);
    rightPanel.add(ordersPanel);

    add(rightPanel, BorderLayout.CENTER);
  }

  private static JPanel imagePanel() {
    JPanel imagePanel = new JPanel(new BorderLayout());
    imagePanel.setBorder(BorderFactory.createTitledBorder(""));
    URL imageUrl = AppPanel.class.getResource("/stocks.jpg");
    if (imageUrl != null) {
      Image scaled = new ImageIcon(imageUrl).getImage().getScaledInstance(260, 260,
              Image.SCALE_SMOOTH);
      imagePanel.add(new JLabel(new ImageIcon(scaled)), BorderLayout.CENTER);
    }
    return imagePanel;
  }

  /**
   * Returns the paper-trading panel.
   *
   * @return the orders panel
   */
  public OrdersPanel getOrdersPanel() {
    return ordersPanel;
  }

  /**
   * Replaces the portfolio list.
   *
   * @param names portfolio names to show
   */
  public void setPortfolioNames(List<String> names) {
    portfolioModel.removeAllElements();
    names.forEach(portfolioModel::addElement);
  }

  /**
   * Returns the portfolio names currently listed.
   *
   * @return the names, in display order
   */
  public List<String> getPortfolioNames() {
    List<String> names = new java.util.ArrayList<>();
    for (int i = 0; i < portfolioModel.getSize(); i++) {
      names.add(portfolioModel.getElementAt(i));
    }
    return names;
  }
}
