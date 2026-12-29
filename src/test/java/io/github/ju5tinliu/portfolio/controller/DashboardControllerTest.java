package io.github.ju5tinliu.portfolio.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import io.github.ju5tinliu.portfolio.market.CachingQuoteProvider;
import io.github.ju5tinliu.portfolio.market.FinnhubClient;
import io.github.ju5tinliu.portfolio.market.FinnhubQuoteProvider;
import io.github.ju5tinliu.portfolio.market.LiveMarketData;
import io.github.ju5tinliu.portfolio.market.PriceHistory;
import io.github.ju5tinliu.portfolio.market.SymbolDirectory;
import io.github.ju5tinliu.portfolio.market.TestClock;
import io.github.ju5tinliu.portfolio.trading.AccountValuation;
import io.github.ju5tinliu.portfolio.trading.EquityHistory;
import io.github.ju5tinliu.portfolio.trading.Order;
import io.github.ju5tinliu.portfolio.trading.OrderEngine;
import io.github.ju5tinliu.portfolio.trading.OrderStatus;
import io.github.ju5tinliu.portfolio.trading.OrderType;
import io.github.ju5tinliu.portfolio.trading.PaperAccount;
import io.github.ju5tinliu.portfolio.trading.Position;
import io.github.ju5tinliu.portfolio.trading.Side;

public class DashboardControllerTest {

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private TestClock clock;
  private boolean symbolsDown;
  private OrderEngine engine;
  private PriceHistory prices;
  private DashboardController dashboard;

  @Before
  public void setUp() {
    clock = new TestClock(Instant.parse("2026-12-29T15:00:00Z"));
    FinnhubClient client = new FinnhubClient("k", uri -> {
      if (uri.getPath().endsWith("/stock/symbol")) {
        if (symbolsDown) {
          throw new IOException("offline");
        }
        return new FinnhubClient.Response(200, "[{\"symbol\":\"AAPL\",\"description\":"
            + "\"APPLE INC\",\"type\":\"Common Stock\"},{\"symbol\":\"MSFT\",\"description\":"
            + "\"\",\"type\":\"Common Stock\"}]");
      }
      if (uri.getQuery().contains("symbol=AAPL")) {
        return new FinnhubClient.Response(200, "{\"c\":110,\"d\":10,\"dp\":10,\"h\":111,"
            + "\"l\":99,\"o\":100,\"pc\":100,\"t\":1}");
      }
      if (uri.getQuery().contains("symbol=MSFT")) {
        return new FinnhubClient.Response(200, "{\"c\":50,\"d\":0,\"dp\":0,\"h\":50,"
            + "\"l\":50,\"o\":0,\"pc\":50,\"t\":1}");
      }
      return new FinnhubClient.Response(200, "{\"c\":0,\"t\":0}");
    });
    LiveMarketData live = new LiveMarketData(client,
        new CachingQuoteProvider(new FinnhubQuoteProvider(client), Duration.ZERO, clock),
        new SymbolDirectory(client, new File(tmp.getRoot(), "symbols.tsv"),
            Duration.ofDays(7), clock));
    engine = new OrderEngine(new PaperAccount(1000, 0, List.of(
        new Position("AAPL", 10, 90), new Position("ZZZZ", 1, 5))), new ArrayList<>(),
        live.quotes(), clock, System::nanoTime, (a, o) -> { });
    prices = new PriceHistory();
    dashboard = new DashboardController(engine, live,
        new EquityHistory(new File(tmp.getRoot(), "equity.csv")), prices, clock);
  }

  @Test
  public void refreshValuesAccountAndRecordsHistory() {
    AccountValuation v = dashboard.refreshAccount();
    assertEquals(1000 + 10 * 110 + 5, v.totalValue(), 1e-9);
    assertEquals(100, v.dayChange(), 1e-9);
    assertTrue(v.holding("AAPL").priced());
    assertTrue("unknown ticker is valued at cost", !v.holding("ZZZZ").priced());
    assertEquals(1, prices.series("AAPL").size());

    clock.advanceSeconds(120);
    dashboard.refreshAccount();
    assertEquals(2, dashboard.accountHistory(DashboardController.Range.ALL).size());
    assertEquals(2, dashboard.accountHistory(DashboardController.Range.DAY).size());
    clock.advanceSeconds(Duration.ofDays(2).toSeconds());
    assertTrue(dashboard.accountHistory(DashboardController.Range.DAY).isEmpty());
    assertEquals(2, dashboard.accountHistory(DashboardController.Range.WEEK).size());
    assertEquals("1M", DashboardController.Range.MONTH.label());
  }

  @Test
  public void stockPageStartsChartAtOpen() throws IOException {
    DashboardController.StockPage page = dashboard.loadStock(" aapl ");
    assertEquals("AAPL", page.symbol());
    assertEquals("APPLE INC", page.name());
    assertEquals(List.of(100.0, 110.0),
        page.prices().stream().map(p -> p.value()).collect(java.util.stream.Collectors.toList()));
    assertEquals(10, page.holding().shares(), 0);
    assertEquals(1000, page.buyingPower(), 0);
    assertEquals(10, page.sharesAvailable(), 0);

    clock.advanceSeconds(5);
    assertEquals(3, dashboard.loadStock("AAPL").prices().size());
  }

  @Test
  public void stockPageWorksWithoutNameOrOpen() throws IOException {
    DashboardController.StockPage page = dashboard.loadStock("MSFT");
    assertEquals("MSFT", page.name()); // blank description
    assertEquals(1, page.prices().size()); // no open price to start from
    assertNull(page.holding());

    symbolsDown = true;
    DashboardController fresh = new DashboardController(engine, liveWithoutSymbols(),
        new EquityHistory(new File(tmp.getRoot(), "e2.csv")), new PriceHistory(), clock);
    assertEquals("AAPL", fresh.loadStock("AAPL").name());
  }

  private LiveMarketData liveWithoutSymbols() {
    FinnhubClient client = new FinnhubClient("k", uri -> {
      if (uri.getPath().endsWith("/quote")) {
        return new FinnhubClient.Response(200, "{\"c\":1,\"t\":1}");
      }
      throw new IOException("offline");
    });
    return new LiveMarketData(client,
        new CachingQuoteProvider(new FinnhubQuoteProvider(client), Duration.ZERO, clock),
        new SymbolDirectory(client, new File(tmp.getRoot(), "none.tsv"), Duration.ofDays(7),
            clock));
  }

  @Test
  public void badSymbolsAndMissingQuotesFail() {
    try {
      dashboard.loadStock("A$PL");
      fail();
    } catch (IllegalArgumentException | IOException e) {
      assertTrue(e instanceof IllegalArgumentException);
    }
    try {
      dashboard.loadStock("ZZZZ");
      fail();
    } catch (IOException e) {
      assertEquals("No quote available for ZZZZ. Check the ticker.", e.getMessage());
    }
  }

  @Test
  public void ordersSearchAndStatus() throws IOException {
    Order placed = dashboard.placeOrder("AAPL", Side.SELL, OrderType.LIMIT, 4, 200);
    assertEquals(OrderStatus.PENDING, placed.status());
    assertEquals(1, dashboard.orders().size());
    assertEquals(OrderStatus.CANCELLED, dashboard.cancelOrder(placed.id()).status());
    assertEquals("AAPL", dashboard.search("apple").get(0).symbol());
    assertTrue(dashboard.isLive());
  }
}
