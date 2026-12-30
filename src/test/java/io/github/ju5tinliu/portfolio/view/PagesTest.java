package io.github.ju5tinliu.portfolio.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;

import org.junit.Test;

import io.github.ju5tinliu.portfolio.controller.DashboardController.Range;
import io.github.ju5tinliu.portfolio.controller.DashboardController.StockPage;
import io.github.ju5tinliu.portfolio.market.PricePoint;
import io.github.ju5tinliu.portfolio.market.Quote;
import io.github.ju5tinliu.portfolio.market.SymbolDirectory.Listing;
import io.github.ju5tinliu.portfolio.trading.AccountValuation;
import io.github.ju5tinliu.portfolio.trading.Order;
import io.github.ju5tinliu.portfolio.trading.OrderStatus;
import io.github.ju5tinliu.portfolio.trading.OrderType;
import io.github.ju5tinliu.portfolio.trading.PaperAccount;
import io.github.ju5tinliu.portfolio.trading.Position;
import io.github.ju5tinliu.portfolio.trading.Side;

/** Builds the window's pages without showing them and checks what they display. */
public class PagesTest {

  private static final Instant T0 = Instant.parse("2026-12-29T15:00:00Z");
  private static final Quote AAPL = new Quote("AAPL", 110, 10, 10, 111, 99, 100, 100, T0);

  private static AccountValuation valuation() {
    PaperAccount account = new PaperAccount(1000, 0, List.of(new Position("AAPL", 10, 90),
        new Position("MSFT", 1, 40)));
    return AccountValuation.of(account, 800, Map.of("AAPL", AAPL));
  }

  private static Order order(long id, OrderType type, Side side, OrderStatus status) {
    return new Order(id, "AAPL", side, type, 2, type == OrderType.MARKET ? 0 : 95, status, T0,
        status == OrderStatus.PENDING ? null : T0, status == OrderStatus.FILLED ? 101 : 0,
        status == OrderStatus.REJECTED ? "Not enough cash" : "");
  }

  private static <T> List<T> find(Container root, Class<T> type) {
    List<T> found = new ArrayList<>();
    for (Component c : root.getComponents()) {
      if (type.isInstance(c)) {
        found.add(type.cast(c));
      }
      if (c instanceof Container) {
        found.addAll(find((Container) c, type));
      }
    }
    return found;
  }

  @Test
  public void homeShowsAccountChartAndScrub() {
    List<Range> ranges = new ArrayList<>();
    List<String> opened = new ArrayList<>();
    HomeView home = new HomeView(ranges::add, opened::add, id -> { }, ZoneOffset.UTC);
    home.showAccount(valuation(), symbol -> List.of(1.0, 2.0));
    assertEquals("$2,140.00", home.getValueText());
    assertEquals("+$100.00 (+4.90%) Today", home.getChangeText());
    assertEquals("$800.00", home.getBuyingPowerText());
    assertEquals(2, home.getStocks().getRowCount());

    home.showHistory(List.of(new PricePoint(T0, 2000), new PricePoint(T0.plusSeconds(60), 2140)));
    home.getChart().setHover(0);
    assertEquals("$2,000.00", home.getValueText());
    assertEquals("+$0.00 (+0.00%)  Dec 29, 3:00 PM", home.getChangeText());
    home.getChart().setHover(-1);
    assertEquals("$2,140.00", home.getValueText());

    home.getRangeButtons().get(0).doClick();
    assertEquals(List.of(Range.DAY), ranges);
    assertEquals(Theme.GAIN, home.getRangeButtons().get(0).getForeground());

    JPanel row = (JPanel) home.getStocks().getComponent(1);
    List<JPanel> rows = find(home.getStocks(), JPanel.class);
    rows.stream().filter(p -> p.getMouseListeners().length > 0).findFirst().get()
        .dispatchEvent(new MouseEvent(row, MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false));
    assertEquals(List.of("AAPL"), opened);
  }

  @Test
  public void emptyAccountShowsHints() {
    HomeView home = new HomeView(r -> { }, s -> { }, id -> { }, ZoneOffset.UTC);
    home.showAccount(AccountValuation.of(new PaperAccount(), 100_000, Map.of()),
        s -> List.of());
    home.showHistory(List.of());
    home.showOrders(List.of());
    assertEquals(0, home.getStocks().getRowCount());
    assertTrue(find(home.getActivity(), JLabel.class).get(0).getText().contains("No orders"));
    home.getChart().setHover(0); // no history: nothing to scrub
    assertEquals("$100,000.00", home.getValueText());
  }

  @Test
  public void activityListsOrdersWithCancel() {
    List<Long> cancelled = new ArrayList<>();
    ActivityList list = new ActivityList(cancelled::add, ZoneOffset.UTC);
    Order filled = order(1, OrderType.MARKET, Side.BUY, OrderStatus.FILLED);
    Order pending = order(2, OrderType.LIMIT, Side.SELL, OrderStatus.PENDING);
    Order stop = order(3, OrderType.STOP_LOSS, Side.SELL, OrderStatus.CANCELLED);
    Order rejected = order(4, OrderType.MARKET, Side.BUY, OrderStatus.REJECTED);
    list.showOrders(List.of(filled, pending, stop, rejected));
    assertEquals(4, list.getComponentCount());

    assertEquals("AAPL Market Buy", ActivityList.title(filled));
    assertEquals("$202.00", ActivityList.amount(filled));
    assertEquals("2 shares at $101.00", ActivityList.detail(filled));
    assertEquals("AAPL Limit Sell", ActivityList.title(pending));
    assertEquals("Pending", ActivityList.amount(pending));
    assertEquals("2 shares at $95.00", ActivityList.detail(pending));
    assertEquals("AAPL Stop-loss Sell", ActivityList.title(stop));
    assertEquals("Cancelled", ActivityList.amount(stop));
    assertEquals("Rejected", ActivityList.amount(rejected));
    assertEquals("Not enough cash", ActivityList.detail(rejected));
    assertEquals("2 shares", ActivityList.detail(order(5, OrderType.MARKET, Side.BUY,
        OrderStatus.CANCELLED)));

    List<JButton> cancels = find(list, JButton.class);
    assertEquals(1, cancels.size());
    cancels.get(0).doClick();
    assertEquals(List.of(2L), cancelled);

    List<Order> many = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      many.add(order(i, OrderType.MARKET, Side.BUY, OrderStatus.FILLED));
    }
    list.showOrders(many);
    assertEquals(ActivityList.MAX_ROWS, list.getComponentCount());
  }

  @Test
  public void stockPageShowsQuotePositionAndScrub() {
    StockView view = new StockView(r -> { });
    view.showLoading("AAPL");
    assertEquals("Loading...", view.getChangeText());
    List<PricePoint> prices = List.of(new PricePoint(T0, 100), new PricePoint(T0, 110));
    view.showPage(new StockPage("AAPL", "APPLE INC", AAPL, prices,
        valuation().holding("AAPL"), 800, 10));
    assertEquals("AAPL  Apple Inc", view.getNameText());
    assertEquals("$110.00", view.getPriceText());
    assertEquals("+$10.00 (+10.00%) Today", view.getChangeText());
    assertTrue(view.isPositionShown());
    assertEquals("$800.00 buying power available", view.getTicket().getModel().footer());

    view.getChart().setHover(0);
    assertEquals("$100.00", view.getPriceText());
    assertEquals("+$0.00 (+0.00%)", view.getChangeText());
    view.getChart().setHover(-1);
    assertEquals("$110.00", view.getPriceText());

    view.showPage(new StockPage("MSFT", "MSFT", new Quote("MSFT", 40, -1, -2.4, 41, 39, 41, 0,
        T0), List.of(new PricePoint(T0, 40)), null, 800, 0));
    assertFalse(view.isPositionShown());
    view.getChart().setHover(0);
    assertEquals("+$40.00 (+0.00%)", view.getChangeText());

    view.showError("ZZZZ", "No quote available");
    assertEquals("No quote available", view.getChangeText());
  }

  @Test
  public void scrubBeforeLoadingDoesNothing() {
    StockView view = new StockView(r -> { });
    view.getChart().setData(List.of(1.0), Double.NaN, Theme.GAIN);
    view.getChart().setHover(0);
    assertEquals(" ", view.getPriceText());
  }

  @Test
  public void topBarSearchAndTools() throws Exception {
    List<String> opened = new CopyOnWriteArrayList<>();
    List<Integer> tools = new ArrayList<>();
    int[] home = {0};
    Listing apple = new Listing("AAPL", "APPLE INC", "Common Stock");
    TopBar bar = new TopBar(q -> q.equals("apple") ? List.of(apple) : List.of(), opened::add,
        () -> home[0]++, tools::add);

    bar.showResults(List.of(new Listing("AAPL", "APPLE INC", "Common Stock"),
        new Listing("AAP", "A&P <CO>", "")));
    List<JMenuItem> items = find(bar.getSuggestions(), JMenuItem.class);
    assertEquals(2, items.size());
    assertTrue(items.get(1).getText().contains("A&amp;P &lt;"));
    items.get(0).doClick();
    assertEquals(List.of("AAPL"), opened);

    bar.showResults(List.of());
    assertFalse(find(bar.getSuggestions(), JMenuItem.class).get(0).isEnabled());

    assertEquals(-1, bar.getSelected());

    // Enter opens the highlighted suggestion, not the typed text; arrows move the highlight.
    bar.getSearchField().setText("appl");
    bar.showResults(List.of(apple, new Listing("AMAT", "APPLIED MATERIALS INC", "")));
    assertEquals(0, bar.getSelected());
    press(bar, "DOWN");
    assertEquals(1, bar.getSelected());
    press(bar, "DOWN");
    assertEquals(0, bar.getSelected());
    press(bar, "UP");
    assertEquals(1, bar.getSelected());
    press(bar, "ESCAPE");
    bar.getSearchField().postActionEvent();
    assertEquals(List.of("AAPL", "AMAT"), opened);
    assertEquals("", bar.getSearchField().getText());

    // Enter before the suggestions arrive searches first and opens the best match.
    bar.getSearchField().setText("apple");
    bar.getSearchField().postActionEvent();
    waitFor(() -> opened.size() == 3);
    assertEquals("AAPL", opened.get(2));
    // With no match, the typed text is opened as is (the stock page then reports it).
    bar.getSearchField().setText("zzzz");
    bar.getSearchField().postActionEvent();
    waitFor(() -> opened.size() == 4);
    assertEquals("zzzz", opened.get(3));
    bar.getSearchField().postActionEvent(); // empty: nothing opens
    Thread.sleep(50);
    assertEquals(4, opened.size());

    List<JMenuItem> toolItems = find(bar.getToolsMenu(), JMenuItem.class);
    assertEquals(TopBar.TOOLS.length, toolItems.size());
    toolItems.get(toolItems.size() - 1).doClick();
    assertEquals(List.of(0), tools);
    find(bar, JButton.class).stream().filter(b -> b.getText().equals("Account")).findFirst()
        .get().doClick();
    assertEquals(1, home[0]);

    bar.setStatus("Live prices");
    assertEquals("Live prices", bar.getStatus());
  }

  @Test
  public void windowSwitchesPages() {
    TopBar bar = new TopBar(q -> List.of(), s -> { }, () -> { }, c -> { });
    HomeView home = new HomeView(r -> { }, s -> { }, id -> { }, ZoneOffset.UTC);
    StockView stock = new StockView(r -> { });
    MainWindow window = new MainWindow(bar, home, stock);
    assertFalse(window.isShowingStock());
    window.showStock();
    assertTrue(window.isShowingStock());
    window.showHome();
    assertFalse(window.isShowingStock());
    assertEquals(bar, window.getTopBar());
    assertEquals(home, window.getHome());
    assertEquals(stock, window.getStock());
  }

  @Test
  public void pillShowsColor() {
    StocksPanel.Pill pill = new StocksPanel.Pill("$1.00", Theme.LOSS);
    pill.setSize(80, 30);
    ThemeAndChartTest.paint(pill);
    assertEquals(Theme.LOSS, pill.getColor());
  }

  private static void press(TopBar bar, String key) {
    bar.getSearchField().getActionMap().get(key).actionPerformed(null);
  }

  private static void waitFor(BooleanSupplier condition) throws InterruptedException {
    long end = System.currentTimeMillis() + 5000;
    while (!condition.getAsBoolean() && System.currentTimeMillis() < end) {
      Thread.sleep(10);
    }
    assertTrue(condition.getAsBoolean());
  }
}
