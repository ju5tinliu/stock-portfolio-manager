package controller;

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

import controller.commands.FakeMarketData;
import controller.commands.IPortfolioController;
import controller.commands.MainController;
import controller.commands.PortfolioControllerImpl;
import controller.commands.StockControllerImpl;
import model.Portfolio;
import view.IConsoleView;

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
    dir = new File(tmp.getRoot(), "portfolios");
    portfolios = new PortfolioControllerImpl(prices, dir);
    controller = new MainController(view, new StockControllerImpl(), portfolios, prices, dir);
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
    assertFalse(controller.handleChoice(14));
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
    when(view.getUserChoice()).thenReturn(1, 2, 14);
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
            prices, new File(blocker, "sub"));
    broken.run();
    verify(view, never()).displayMenu();
  }

  @Test
  public void loadErrorsAreReported() throws IOException {
    IPortfolioController mockPortfolios = mock(IPortfolioController.class);
    doThrow(new IOException("disk on fire")).when(mockPortfolios)
            .loadAllPortfoliosFromDirectory(anyString());
    MainController c = new MainController(view, new StockControllerImpl(), mockPortfolios,
            prices, dir);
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
            prices, dir);

    script("New");
    c.handleChoice(4);
    verify(mockPortfolios).addPortfolio(any(Portfolio.class));
    verify(view).displayMessage("Error saving portfolio: read-only");

    c.handleChoice(14);
    verify(view).displayMessage("Error saving portfolios: read-only");
    assertNull(portfolios.getPortfolio("New"));
  }
}
