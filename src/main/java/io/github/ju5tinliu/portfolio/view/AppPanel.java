package io.github.ju5tinliu.portfolio.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.UIManager;

/**
 * The main window's content: a sidebar of actions grouped by area, a header with the data
 * status, the paper-trading dashboard and the list of portfolios. Each action reports its menu
 * number (the same numbers as the console menu) to a listener.
 */
public class AppPanel extends JPanel {

  /** A sidebar button and the menu number it sends. */
  record Action(String label, int choice) {
  }

  /** A titled group of sidebar buttons. */
  record Section(String title, List<Action> actions) {
  }

  static final List<Section> SECTIONS = List.of(
      new Section("Market data", List.of(
          new Action("Live quotes", 14),
          new Action("Search symbols", 15),
          new Action("Gain / loss", 1),
          new Action("Moving average", 2),
          new Action("Crossovers", 3))),
      new Section("Paper trading", List.of(
          new Action("Place order", 17),
          new Action("View orders", 18),
          new Action("Cancel order", 19),
          new Action("Account", 20))),
      new Section("Portfolios", List.of(
          new Action("Create portfolio", 4),
          new Action("Portfolio value", 5),
          new Action("Add stock", 6),
          new Action("Remove stock", 7),
          new Action("Value distribution", 8),
          new Action("Composition on date", 9),
          new Action("Rebalance", 10),
          new Action("Clear portfolio", 11),
          new Action("Reload portfolios", 13))),
      new Section("App", List.of(
          new Action("API and order stats", 16),
          new Action("Exit", 0))));

  private final DefaultListModel<String> portfolioModel = new DefaultListModel<>();
  private final OrdersPanel ordersPanel = new OrdersPanel();
  private final JLabel status = new JLabel(" ");

  /**
   * Builds the panel.
   *
   * @param onChoice called with the menu number when an action is clicked
   */
  public AppPanel(IntConsumer onChoice) {
    super(new BorderLayout());
    add(header(), BorderLayout.NORTH);
    add(sidebar(onChoice), BorderLayout.WEST);

    JPanel content = new JPanel(new BorderLayout(16, 0));
    content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
    content.add(ordersPanel, BorderLayout.CENTER);
    content.add(portfolioList(), BorderLayout.EAST);
    add(content, BorderLayout.CENTER);
  }

  private JPanel header() {
    JPanel header = new JPanel(new BorderLayout());
    header.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(0, 0, 1, 0, separatorColor()),
        BorderFactory.createEmptyBorder(12, 16, 12, 16)));
    JLabel title = new JLabel("Stock Portfolio Manager");
    title.setFont(title.getFont().deriveFont(Font.BOLD, 18f));
    header.add(title, BorderLayout.WEST);
    status.setForeground(mutedColor());
    header.add(status, BorderLayout.EAST);
    return header;
  }

  private JScrollPane sidebar(IntConsumer onChoice) {
    JPanel sidebar = new JPanel();
    sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
    sidebar.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
    for (Section section : SECTIONS) {
      JLabel heading = new JLabel(section.title().toUpperCase());
      heading.setFont(heading.getFont().deriveFont(Font.BOLD, 11f));
      heading.setForeground(mutedColor());
      heading.setBorder(BorderFactory.createEmptyBorder(12, 8, 4, 8));
      heading.setAlignmentX(Component.LEFT_ALIGNMENT);
      sidebar.add(heading);
      for (Action action : section.actions()) {
        JButton button = new JButton(action.label());
        button.putClientProperty("JButton.buttonType", "borderless");
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE,
            button.getPreferredSize().height));
        button.addActionListener(e -> onChoice.accept(action.choice()));
        sidebar.add(button);
      }
    }
    sidebar.add(Box.createVerticalGlue());

    JScrollPane scroll = new JScrollPane(sidebar);
    scroll.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, separatorColor()));
    scroll.setPreferredSize(new Dimension(210, 0));
    scroll.getVerticalScrollBar().setUnitIncrement(16);
    return scroll;
  }

  private JPanel portfolioList() {
    JPanel panel = new JPanel(new BorderLayout(0, 8));
    panel.setPreferredSize(new Dimension(200, 0));
    JLabel heading = new JLabel("Portfolios");
    heading.setFont(heading.getFont().deriveFont(Font.BOLD, 14f));
    panel.add(heading, BorderLayout.NORTH);
    panel.add(new JScrollPane(new JList<>(portfolioModel)), BorderLayout.CENTER);
    return panel;
  }

  static Color mutedColor() {
    Color color = UIManager.getColor("Label.disabledForeground");
    return color != null ? color : Color.GRAY;
  }

  private static Color separatorColor() {
    Color color = UIManager.getColor("Separator.foreground");
    return color != null ? color : Color.LIGHT_GRAY;
  }

  /**
   * Returns the paper-trading dashboard.
   *
   * @return the orders panel
   */
  public OrdersPanel getOrdersPanel() {
    return ordersPanel;
  }

  /**
   * Shows a short status in the header, such as whether live prices are available.
   *
   * @param text the status text
   */
  public void setStatus(String text) {
    status.setText(text);
  }

  String getStatus() {
    return status.getText();
  }

  /**
   * Replaces the portfolio list.
   *
   * @param names portfolio names to show
   */
  public void setPortfolioNames(List<String> names) {
    portfolioModel.clear();
    names.forEach(portfolioModel::addElement);
  }

  /**
   * Returns the portfolio names currently listed, in display order.
   *
   * @return the names
   */
  public List<String> getPortfolioNames() {
    List<String> names = new ArrayList<>();
    for (int i = 0; i < portfolioModel.getSize(); i++) {
      names.add(portfolioModel.getElementAt(i));
    }
    return names;
  }
}
