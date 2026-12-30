package io.github.ju5tinliu.portfolio.view;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import com.formdev.flatlaf.icons.FlatSearchIcon;

import io.github.ju5tinliu.portfolio.market.SymbolDirectory.Listing;

/**
 * The bar across the top of the window: the app name, a symbol search with suggestions, links to
 * the account page and the tools menu, and a short status message.
 */
public class TopBar extends JPanel {

  /** Finds listed symbols for the search box; may wait on the network. */
  @FunctionalInterface
  public interface SearchSource {
    List<Listing> search(String query) throws Exception;
  }

  /** The older menu actions, run through the shared console menu logic. */
  static final String[][] TOOLS = {
      {"Stock gain / loss", "1"},
      {"Moving average", "2"},
      {"Moving-average crossovers", "3"},
      {"Create portfolio", "4"},
      {"Portfolio value", "5"},
      {"Add stock to portfolio", "6"},
      {"Remove stock from portfolio", "7"},
      {"Portfolio value distribution", "8"},
      {"Portfolio composition on date", "9"},
      {"Rebalance portfolio", "10"},
      {"Clear portfolio", "11"},
      {"Reload portfolios", "13"},
      {"API and order stats", "16"},
      {"Exit", "0"}};

  private final JTextField search = new JTextField(28);
  private final JPopupMenu suggestions = new JPopupMenu();
  private final JPopupMenu toolsMenu = new JPopupMenu();
  private final JLabel status = Theme.label(" ", 12f, Font.PLAIN, Theme.MUTED);
  private final SearchSource source;
  private final Consumer<String> onOpenStock;
  private final Timer debounce;
  private final List<JMenuItem> resultItems = new ArrayList<>();
  private List<Listing> shown = List.of();
  private String shownQuery = "";
  private int selected = -1;

  /**
   * Builds the bar.
   *
   * @param source      finds symbols as the user types
   * @param onOpenStock opens a stock page for a symbol
   * @param onHome      shows the account page
   * @param onTool      runs an older menu action by its menu number
   */
  public TopBar(SearchSource source, Consumer<String> onOpenStock, Runnable onHome,
                IntConsumer onTool) {
    super(new BorderLayout(24, 0));
    this.source = source;
    this.onOpenStock = onOpenStock;
    setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
        BorderFactory.createEmptyBorder(10, 24, 10, 24)));

    JLabel brand = Theme.label("Portfolio", 20f, Font.BOLD, Theme.GAIN);
    add(brand, BorderLayout.WEST);

    search.putClientProperty("JTextField.placeholderText", "Search");
    search.putClientProperty("JTextField.leadingIcon",
        new FlatSearchIcon());
    search.putClientProperty("JTextField.showClearButton", true);
    search.setPreferredSize(new Dimension(360, 36));
    search.addActionListener(e -> openTyped());
    bindKey("DOWN", () -> moveSelection(1));
    bindKey("UP", () -> moveSelection(-1));
    bindKey("ESCAPE", () -> suggestions.setVisible(false));
    debounce = new Timer(200, e -> runSearch(search.getText().trim()));
    debounce.setRepeats(false);
    search.getDocument().addDocumentListener(new DocumentListener() {
      @Override
      public void insertUpdate(DocumentEvent e) {
        debounce.restart();
      }

      @Override
      public void removeUpdate(DocumentEvent e) {
        debounce.restart();
      }

      @Override
      public void changedUpdate(DocumentEvent e) {
        debounce.restart();
      }
    });
    suggestions.setFocusable(false);
    JPanel center = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    center.add(search);
    add(center, BorderLayout.CENTER);

    for (String[] tool : TOOLS) {
      JMenuItem item = new JMenuItem(tool[0]);
      int choice = Integer.parseInt(tool[1]);
      item.addActionListener(e -> onTool.accept(choice));
      toolsMenu.add(item);
    }
    JButton account = Theme.linkButton("Account");
    account.addActionListener(e -> onHome.run());
    JButton tools = Theme.linkButton("Tools");
    tools.addActionListener(e -> toolsMenu.show(tools, 0, tools.getHeight()));
    JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    right.add(status);
    right.add(account);
    right.add(tools);
    add(right, BorderLayout.EAST);
  }

  private void bindKey(String key, Runnable action) {
    search.getInputMap().put(KeyStroke.getKeyStroke(key), key);
    search.getActionMap().put(key, new AbstractAction() {
      @Override
      public void actionPerformed(ActionEvent e) {
        action.run();
      }
    });
  }

  /**
   * Enter opens the highlighted suggestion, so "apple" or "appl" opens AAPL. If the suggestions
   * for this text have not arrived yet, it searches first and opens the best match. The typed
   * text is opened as is only when nothing matches.
   */
  private void openTyped() {
    String text = search.getText().trim();
    if (text.isEmpty()) {
      return;
    }
    if (text.equals(shownQuery) && selected >= 0) {
      open(shown.get(selected).symbol());
      return;
    }
    new SwingWorker<List<Listing>, Void>() {
      @Override
      protected List<Listing> doInBackground() throws Exception {
        return source.search(text);
      }

      @Override
      protected void done() {
        if (!text.equals(search.getText().trim())) {
          return; // the user has changed the text since
        }
        List<Listing> results;
        try {
          results = get();
        } catch (InterruptedException | ExecutionException e) {
          results = List.of();
        }
        open(results.isEmpty() ? text : results.get(0).symbol());
      }
    }.execute();
  }

  private void moveSelection(int step) {
    if (resultItems.isEmpty()) {
      return;
    }
    select(Math.floorMod(selected + step, resultItems.size()));
    if (!suggestions.isVisible() && search.isShowing()) {
      suggestions.show(search, 0, search.getHeight() + 4);
    }
  }

  private void select(int index) {
    selected = index;
    for (int i = 0; i < resultItems.size(); i++) {
      resultItems.get(i).setArmed(i == index);
    }
  }

  private void open(String symbol) {
    suggestions.setVisible(false);
    search.setText("");
    onOpenStock.accept(symbol);
  }

  private void runSearch(String query) {
    if (query.isEmpty()) {
      suggestions.setVisible(false);
      return;
    }
    new SwingWorker<List<Listing>, Void>() {
      @Override
      protected List<Listing> doInBackground() throws Exception {
        return source.search(query);
      }

      @Override
      protected void done() {
        if (!query.equals(search.getText().trim())) {
          return; // the user has typed more since
        }
        try {
          showResults(get());
        } catch (InterruptedException | ExecutionException e) {
          showResults(List.of());
        }
      }
    }.execute();
  }

  void showResults(List<Listing> results) {
    suggestions.removeAll();
    resultItems.clear();
    shown = List.copyOf(results);
    shownQuery = search.getText().trim();
    for (Listing listing : results) {
      JMenuItem item = new JMenuItem("<html><b>" + listing.symbol() + "</b>&nbsp;&nbsp;"
          + "<font color='#6E7781'>" + escape(Theme.companyName(listing.description()))
          + "</font></html>");
      item.addActionListener(e -> open(listing.symbol()));
      suggestions.add(item);
      resultItems.add(item);
    }
    select(results.isEmpty() ? -1 : 0);
    if (results.isEmpty()) {
      JMenuItem none = new JMenuItem("No matches");
      none.setEnabled(false);
      suggestions.add(none);
    }
    if (search.isShowing()) {
      suggestions.show(search, 0, search.getHeight() + 4);
      search.requestFocusInWindow();
    }
  }

  private static String escape(String text) {
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  /** Shows a short message on the right of the bar. */
  public void setStatus(String text) {
    status.setText(text);
    status.setForeground(text.equals("Live prices") ? Theme.GAIN : Theme.MUTED);
  }

  String getStatus() {
    return status.getText();
  }

  JPopupMenu getSuggestions() {
    return suggestions;
  }

  JPopupMenu getToolsMenu() {
    return toolsMenu;
  }

  int getSelected() {
    return selected;
  }

  JTextField getSearchField() {
    return search;
  }
}
