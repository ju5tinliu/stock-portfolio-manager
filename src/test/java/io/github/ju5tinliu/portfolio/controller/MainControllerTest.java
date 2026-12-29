package io.github.ju5tinliu.portfolio.controller;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.mockito.ArgumentCaptor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.NoSuchElementException;

import io.github.ju5tinliu.portfolio.controller.FakeMarketData;
import io.github.ju5tinliu.portfolio.controller.IPortfolioController;
import io.github.ju5tinliu.portfolio.controller.MainController;
import io.github.ju5tinliu.portfolio.controller.PortfolioControllerImpl;
import io.github.ju5tinliu.portfolio.controller.StockControllerImpl;
import io.github.ju5tinliu.portfolio.market.CachingQuoteProvider;
import io.github.ju5tinliu.portfolio.market.FinnhubClient;
import io.github.ju5tinliu.portfolio.market.FinnhubQuoteProvider;
import io.github.ju5tinliu.portfolio.market.LiveMarketData;
import io.github.ju5tinliu.portfolio.market.SymbolDirectory;
import io.github.ju5tinliu.portfolio.model.Portfolio;
import io.github.ju5tinliu.portfolio.trading.OrderEngine;
import io.github.ju5tinliu.portfolio.trading.PaperAccount;
import io.github.ju5tinliu.portfolio.trading.Position;
import io.github.ju5tinliu.portfolio.view.IConsoleView;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests for the menu logic in {@link MainController}, which both the console and the GUI use.
 * The view is a Mockito mock that answers prompts from a script.
 */
public class MainControllerTest {

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private IConsoleView view;
  private Deque<String> answers;
  private FakeMarketData prices;
  private PortfolioControllerImpl portfolios;
  private File dir;
  private MainController controller;
  private LiveMarketData live;
  private MutableClock clock;
  private OrderEngine trading;

  @Before
  public void setUp() {
    view = mock(IConsoleView.class);
    answers = new ArrayDeque<>();
    when(view.getInput(anyString())).thenAnswer(inv -> next());
    when(view.getInputSymbol(anyString())).thenAnswer(inv -> next());

    prices = new FakeMarketData()
            .price("AAPL", "2024-01-02", 100.0)
            .price("AAPL", "2024-01-03", 110.0)
            .price("AAPL", "2024-01-04", 120.0)
            .price("GOOG", "2024-01-02", 50.0);
    clock = new MutableClock();
    FinnhubClient client = new FinnhubClient("test-key", uri -> {
      String q = uri.getRawQuery();
      if (uri.getPath().endsWith("/stock/symbol")) {
        return new FinnhubClient.Response(200, "[{\"symbol\":\"AAPL\",\"description\":"
                + "\"APPLE INC\",\"type\":\"Common Stock\"},{\"symbol\":\"AAP\","
                + "\"description\":\"ADVANCE AUTO PARTS\",\"type\":\"\"}]");
      }
      if (q.contains("symbol=AAPL")) {
        return new FinnhubClient.Response(200, "{\"c\":190.5,\"d\":1.5,\"dp\":0.79,"
                + "\"h\":191,\"l\":188,\"o\":189,\"pc\":189,\"t\":1700000000}");
      }
      return new FinnhubClient.Response(200, "{\"c\":0,\"d\":null,\"dp\":null,\"h\":0,"
              + "\"l\":0,\"o\":0,\"pc\":0,\"t\":0}");
    });
    live = new LiveMarketData(client, new CachingQuoteProvider(
            new FinnhubQuoteProvider(client), java.time.Duration.ofSeconds(5), clock),
            new SymbolDirectory(client, new File(tmp.getRoot(), "symbols.tsv"),
                    SymbolDirectory.DEFAULT_MAX_AGE, clock));
    trading = engine(new PaperAccount());
    dir = new File(tmp.getRoot(), "portfolios");
    portfolios = new PortfolioControllerImpl(prices, dir);
    controller = new MainController(view, new StockControllerImpl(), portfolios, prices, dir,
            live, trading);
    assertTrue(controller.initialize());
  }

  private String next() {
    if (answers.isEmpty()) {
      throw new NoSuchElementException("script ran out of answers");
    }
    return answers.removeFirst();
  }

  private void script(String... lines) {
    answers.addAll(Arrays.asList(lines));
  }

  /** Runs one menu choice with the given answers and returns everything displayed. */
  private List<String> choose(int choice, String... lines) {
    script(lines);
    controller.handleChoice(choice);
    assertTrue("unused answers: " + answers, answers.isEmpty());
    ArgumentCaptor<String> shown = ArgumentCaptor.forClass(String.class);
    verify(view, atLeastOnce()).displayMessage(shown.capture());
    return shown.getAllValues();
  }

  private String last(List<String> messages) {
    return messages.get(messages.size() - 1);
  }

  private Portfolio createWithAapl() {
    choose(4, "Tech");
    choose(6, "Tech", "AAPL", "10", "2024-01-02");
    return portfolios.getPortfolio("Tech");
  }

  @Test
  public void gainLoss() {
    assertEquals("Gain/Loss: 20.0", last(choose(1, "AAPL", "2024-01-02", "2024-01-04")));
  }

  @Test
  public void movingAverage() {
    assertEquals("x-Day Moving Average: 115.0", last(choose(2, "AAPL", "2024-01-04", "2")));
  }

  @Test
  public void crossovers() {
    assertEquals("x-Day Crossovers: [2024-01-03, 2024-01-04]",
            last(choose(3, "AAPL", "2024-01-02", "2024-01-04", "2")));
  }

  @Test
  public void createdPortfolioCanBeUsedImmediately() {
    Portfolio p = createWithAapl();
    assertNotNull(p);
    assertEquals(10.0, p.getStocks().get("AAPL"), 0.001);
    assertTrue(new File(dir, "Tech.xml").isFile());
    assertEquals(Arrays.asList("Tech"), controller.getPortfolioNames());
  }

  @Test
  public void createRejectsBadOrDuplicateNames() {
    assertTrue(last(choose(4, "../evil")).startsWith("Portfolio names may only use"));
    choose(4, "Tech");
    assertEquals("A portfolio named Tech already exists.", last(choose(4, "Tech")));
  }

  @Test
  public void portfolioValue() {
    createWithAapl();
    assertEquals("Portfolio Value: $1200.0", last(choose(5, "Tech", "2024-01-06")));
  }

  @Test
  public void removeStock() {
    Portfolio p = createWithAapl();
    assertEquals("Stock removed from portfolio.",
            last(choose(7, "Tech", "AAPL", "4", "2024-01-03")));
    assertEquals(6.0, p.getStocks().get("AAPL"), 0.001);
  }

  @Test
  public void distributionAndComposition() {
    createWithAapl();
    choose(6, "Tech", "GOOG", "2", "2024-01-02");
    assertEquals("Portfolio Value Distribution: {AAPL=1000.0, GOOG=100.0}",
            last(choose(8, "Tech", "2024-01-02")));
    assertEquals("Portfolio Composition on 2024-01-02: {AAPL=10.0, GOOG=2.0}",
            last(choose(9, "Tech", "2024-01-02")));
  }

  @Test
  public void rebalance() {
    Portfolio p = createWithAapl();
    choose(6, "Tech", "GOOG", "20", "2024-01-02"); // 1000 AAPL + 1000 GOOG
    assertEquals("Portfolio rebalanced successfully.",
            last(choose(10, "Tech", "2024-01-02", "75", "25")));
    assertEquals(15.0, p.getStocks().get("AAPL"), 0.001);
    assertEquals(10.0, p.getStocks().get("GOOG"), 0.001);
  }

  @Test
  public void rebalanceWithNothingHeld() {
    choose(4, "Empty");
    assertEquals("The portfolio holds no stocks on 2024-01-02.",
            last(choose(10, "Empty", "2024-01-02")));
  }

  @Test
  public void clearPortfolio() {
    Portfolio p = createWithAapl();
    assertEquals("Portfolio cleared.", last(choose(11, "Tech")));
    assertTrue(p.getStocks().isEmpty());
  }

  @Test
  public void performanceChart() {
    createWithAapl();
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    PrintStream original = System.out;
    System.setOut(new PrintStream(out));
    try {
      script("Tech", "2024-01-02", "2024-01-04");
      controller.handleChoice(12);
    } finally {
      System.setOut(original);
    }
    assertTrue(out.toString().contains("Performance of portfolio Tech"));
  }

  @Test
  public void unknownPortfolioIsReportedForEveryPortfolioAction() {
    int[] choices = {5, 6, 7, 8, 9, 10, 11, 12};
    for (int choice : choices) {
      assertEquals("choice " + choice, "Portfolio not found.", last(choose(choice, "Nope")));
    }
  }

  @Test
  public void reloadPicksUpSavedFiles() throws IOException {
    Portfolio saved = new Portfolio("FromDisk");
    saved.addStock("AAPL", 1, "2024-01-02");
    saved.saveToFile(new File(dir, "FromDisk.xml"));
    assertEquals("Portfolios reloaded.", last(choose(13)));
    assertNotNull(portfolios.getPortfolio("FromDisk"));
  }

  @Test
  public void exitSavesAndStops() {
    createWithAapl();
    new File(dir, "Tech.xml").delete();
    script();
    assertFalse(controller.handleChoice(MainController.EXIT));
    assertTrue(new File(dir, "Tech.xml").isFile());
    verify(view).displayMessage("All portfolios saved.");
    verify(view).displayMessage("Exiting...");
  }

  @Test
  public void invalidChoice() {
    assertEquals("Invalid choice. Please try again.", last(choose(99)));
  }

  @Test
  public void runLoopReportsErrorsAndKeepsGoing() {
    when(view.getUserChoice()).thenReturn(1, 2, MainController.EXIT);
    script("AAPL", "2024-01-02", "not-a-date",   // 1: bad date
            "AAPL", "2024-01-04", "abc");        // 2: bad number
    controller.run();
    verify(view).displayMessage("Error: Invalid date: \"not-a-date\" (use YYYY-MM-DD).");
    verify(view).displayMessage("Error: For input string: \"abc\"");
    verify(view).displayMessage("Exiting...");
    verify(view).close();
  }

  @Test
  public void runLoopStopsWhenInputEnds() {
    when(view.getUserChoice()).thenThrow(new NoSuchElementException());
    controller.run();
    verify(view).close();
  }

  @Test
  public void runStopsIfFolderCannotBeCreated() throws IOException {
    File blocker = tmp.newFile("blocker");
    MainController broken = new MainController(view, new StockControllerImpl(), portfolios,
            prices, new File(blocker, "sub"), live, trading);
    broken.run();
    verify(view, never()).displayMenu();
  }

  @Test
  public void loadErrorsAreReported() throws IOException {
    IPortfolioController mockPortfolios = mock(IPortfolioController.class);
    doThrow(new IOException("disk on fire")).when(mockPortfolios)
            .loadAllPortfoliosFromDirectory(anyString());
    MainController c = new MainController(view, new StockControllerImpl(), mockPortfolios,
            prices, dir, live, trading);
    c.initialize();
    verify(view).displayMessage("Error loading portfolios: disk on fire");
    script();
    c.handleChoice(13);
    verify(view).displayMessage("Error reloading portfolios: disk on fire");
  }

  @Test
  public void saveErrorsAreReported() throws IOException {
    IPortfolioController mockPortfolios = mock(IPortfolioController.class);
    doThrow(new IOException("read-only")).when(mockPortfolios)
            .savePortfolioToFile(any(Portfolio.class), any(File.class));
    when(mockPortfolios.getAllPortfolios()).thenReturn(
            java.util.Collections.singletonMap("A", new Portfolio("A")));
    MainController c = new MainController(view, new StockControllerImpl(), mockPortfolios,
            prices, dir, live, trading);

    script("New");
    c.handleChoice(4);
    verify(mockPortfolios).addPortfolio(any(Portfolio.class));
    verify(view).displayMessage("Error saving portfolio: read-only");

    c.handleChoice(MainController.EXIT);
    verify(view).displayMessage("Error saving portfolios: read-only");
    assertNull(portfolios.getPortfolio("New"));
  }

  @Test
  public void liveQuotesShowPricesAndCacheAge() {
    script("aapl, ZZZZ");
    String out = last(choose(14));
    assertEquals("AAPL  $190.50  +1.50 (+0.79%)  open 189.00  high 191.00  low 188.00"
            + "  prev close 189.00\nZZZZ: No quote available for ZZZZ. Check the ticker.", out);

    clock.advance(2);
    script("AAPL");
    assertTrue(last(choose(14)).endsWith("(cached 2 s ago)"));

    String usage = last(choose(16));
    assertTrue(usage, usage.contains("Quote requests: 3"));
    assertTrue(usage, usage.contains("Answered from cache: 1"));
    assertTrue(usage, usage.contains("Not in cache (fetched): 2 (1 failed)"));
    assertTrue(usage, usage.contains("Calls saved by cache: 33.3%"));
  }

  @Test(expected = IllegalArgumentException.class)
  public void liveQuotesNeedASymbol() {
    script(" , ");
    controller.handleChoice(14);
  }

  @Test(expected = IllegalArgumentException.class)
  public void liveQuotesRejectBadSymbols() {
    script("A$PL");
    controller.handleChoice(14);
  }

  @Test
  public void symbolSearchListsMatches() {
    script("aap");
    assertEquals("2 matches shown (of 2 US symbols):\n"
            + "AAP      ADVANCE AUTO PARTS\n"
            + "AAPL     APPLE INC [Common Stock]", last(choose(15)).replace("\r", ""));
    script("apple");
    assertTrue(last(choose(15)).endsWith("AAPL     APPLE INC [Common Stock]"));
    script("nothing-like-this");
    assertEquals("No listed symbols match \"nothing-like-this\".", last(choose(15)));
  }

  @Test(expected = IllegalArgumentException.class)
  public void symbolSearchNeedsText() {
    script("  ");
    controller.handleChoice(15);
  }

  @Test
  public void missingKeyIsExplained() {
    FinnhubClient noKey = new FinnhubClient("", uri -> {
      throw new AssertionError("no request without a key");
    });
    LiveMarketData offline = new LiveMarketData(noKey,
            new CachingQuoteProvider(new FinnhubQuoteProvider(noKey), java.time.Duration.ZERO),
            new SymbolDirectory(noKey, new File(tmp.getRoot(), "none.tsv"),
                    SymbolDirectory.DEFAULT_MAX_AGE, clock));
    MainController c = new MainController(view, new StockControllerImpl(), portfolios, prices,
            dir, offline, trading);
    script("AAPL");
    c.handleChoice(14);
    verify(view).displayMessage("AAPL: FINNHUB_API_KEY is not set, so live market data is "
            + "unavailable. Get a free key at https://finnhub.io/register");
    script("AAPL");
    c.handleChoice(15);
    verify(view).displayMessage("Error loading the symbol list: FINNHUB_API_KEY is not set, "
            + "so live market data is unavailable. Get a free key at https://finnhub.io/register");
  }

  /** A clock the test moves forward by hand. */
  private static final class MutableClock extends java.time.Clock {
    private java.time.Instant now = java.time.Instant.parse("2026-01-05T15:00:00Z");

    void advance(long seconds) {
      now = now.plusSeconds(seconds);
    }

    @Override
    public java.time.ZoneId getZone() {
      return java.time.ZoneOffset.UTC;
    }

    @Override
    public java.time.Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public java.time.Instant instant() {
      return now;
    }
  }

  /** An engine using the fake quotes; each latency measurement reads as 1 ms. */
  private OrderEngine engine(PaperAccount account) {
    java.util.concurrent.atomic.AtomicLong nanos = new java.util.concurrent.atomic.AtomicLong();
    return new OrderEngine(account, new java.util.ArrayList<>(), live.quotes(), clock,
        () -> nanos.getAndAdd(1_000_000), (a, o) -> { });
  }

  @Test
  public void marketBuyFillsAndShowsInAccount() {
    assertEquals("Order #1 filled: bought 10 AAPL at $190.50 ($1,905.00).",
            last(choose(17, "AAPL", "1", "b", "10")));
    String account = last(choose(20));
    assertTrue(account, account.startsWith("Cash: $98,095.00\n"));
    assertTrue(account, account.contains("AAPL   10 shares, average cost $190.50, price $190.50,"
            + " value $1,905.00, gain $0.00 (+0.00%)"));
    assertTrue(account, account.contains("Total value: $100,000.00 (started with $100,000.00)"));
    assertTrue(account, account.endsWith("Realized gain: $0.00"));
  }

  @Test
  public void limitOrderWaitsAndCanBeCancelled() {
    assertEquals("Order #1 placed: buy 5 AAPL, limit $180.00. It will execute when the price is"
            + " $180.00 or lower.", last(choose(17, "AAPL", "limit", "BUY", "5", "180")));
    assertEquals("Open orders:\n  #1    buy 5 AAPL, limit $180.00            pending\n"
            + "Recent orders: none", last(choose(18)).replace("\r", ""));
    String account = last(choose(20));
    assertTrue(account, account.startsWith("Cash: $100,000.00 ($99,100.00 available; the rest is"
            + " set aside for open buy orders)"));
    assertTrue(account, account.contains("Positions: none"));

    assertEquals("Order #1 cancelled: buy 5 AAPL, limit $180.00.",
            last(choose(19, "#1")));
    assertTrue(last(choose(18)).replace("\r", "").endsWith(
            "Recent orders:\n  #1    buy 5 AAPL, limit $180.00            cancelled"));
  }

  @Test
  public void stopLossSkipsSideQuestion() {
    choose(17, "AAPL", "1", "B", "10");
    assertEquals("Order #2 placed: sell 10 AAPL, stop-loss $150.00. It will execute when the"
            + " price falls to $150.00 or below.", last(choose(17, "AAPL", "3", "10", "150")));
  }

  @Test
  public void ordersListShowsFillsAndRejections() {
    choose(17, "AAPL", "1", "B", "10");
    choose(17, "AAPL", "1", "B", "1000");
    String orders = last(choose(18)).replace("\r", "");
    assertTrue(orders, orders.contains("  #2    buy 1000 AAPL, market                rejected: Not enough cash"));
    assertTrue(orders, orders.contains("  #1    buy 10 AAPL, market                  filled at $190.50"));
  }

  @Test
  public void marketOrderWithoutPriceIsReported() {
    assertEquals("Couldn't place the order: No quote available for ZZZZ. Check the ticker.",
            last(choose(17, "ZZZZ", "1", "B", "1")));
  }

  @Test(expected = IllegalArgumentException.class)
  public void badOrderTypeIsRejected() {
    script("AAPL", "4");
    controller.handleChoice(17);
  }

  @Test(expected = IllegalArgumentException.class)
  public void badSideIsRejected() {
    script("AAPL", "1", "hold");
    controller.handleChoice(17);
  }

  @Test(expected = IllegalArgumentException.class)
  public void cancelNeedsANumber() {
    script("first");
    controller.handleChoice(19);
  }

  @Test
  public void statsIncludeLatencyAndBackgroundErrors() {
    String before = last(choose(16));
    assertTrue(before, before.contains("Market orders, place to fill (includes the price lookup):"
            + " no orders yet"));
    choose(17, "AAPL", "1", "B", "1");
    choose(17, "ZZZZ", "2", "B", "1", "5");
    trading.checkPendingOrders();
    String stats = last(choose(16));
    assertTrue(stats, stats.contains("Market orders, place to fill (includes the price lookup):"
            + " 1 order: median 1.00 ms, 95th percentile 1.00 ms, max 1.00 ms"));
    assertTrue(stats, stats.contains("Limit/stop orders, price received to fill: no orders yet"));
    assertTrue(stats, stats.contains("Background checks (includes price lookups): 1 check:"));
    assertTrue(stats, stats.endsWith("Last background error: ZZZZ: No quote available for ZZZZ."
            + " Check the ticker."));
  }

  @Test
  public void accountWithoutPriceLeavesOutTotal() {
    trading = engine(new PaperAccount(500, 12.5, java.util.List.of(
            new Position("ZZZZ", 2, 10))));
    MainController c = new MainController(view, new StockControllerImpl(), portfolios, prices,
            dir, live, trading);
    c.handleChoice(20);
    ArgumentCaptor<String> shown = ArgumentCaptor.forClass(String.class);
    verify(view).displayMessage(shown.capture());
    assertEquals("Cash: $500.00\nPositions:\n  ZZZZ   2 shares, average cost $10.00, price "
            + "unavailable\nRealized gain: $12.50", shown.getValue().replace("\r", ""));
  }
}
