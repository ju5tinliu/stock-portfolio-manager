package io.github.ju5tinliu.portfolio.trading;

import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import io.github.ju5tinliu.portfolio.market.Quote;
import io.github.ju5tinliu.portfolio.market.QuoteProvider;
import io.github.ju5tinliu.portfolio.market.TestClock;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

public class OrderEngineTest {

  private QuoteProvider quotes;
  private OrderEngine.Saver saver;
  private TestClock clock;
  private AtomicLong nanos;
  private OrderEngine engine;
  private List<Order> notified;

  private static Quote at(String symbol, double price) {
    return new Quote(symbol, price, 0, 0, price, price, price, price, Instant.EPOCH);
  }

  @Before
  public void setUp() throws IOException {
    quotes = mock(QuoteProvider.class);
    when(quotes.getQuote("AAPL")).thenReturn(at("AAPL", 100));
    when(quotes.getQuote("MSFT")).thenReturn(at("MSFT", 50));
    saver = mock(OrderEngine.Saver.class);
    clock = new TestClock(Instant.parse("2026-01-05T15:00:00Z"));
    nanos = new AtomicLong();
    engine = newEngine(new PaperAccount(), new ArrayList<>());
  }

  private OrderEngine newEngine(PaperAccount account, List<Order> orders) {
    OrderEngine e = new OrderEngine(account, orders, quotes, clock,
        () -> nanos.getAndAdd(2_000_000), saver);
    notified = new ArrayList<>();
    e.addListener(notified::add);
    return e;
  }

  private void price(String symbol, double price) throws IOException {
    when(quotes.getQuote(symbol)).thenReturn(at(symbol, price));
  }

  @Test
  public void marketBuyFillsAtCurrentPrice() throws IOException {
    Order order = engine.place("aapl", Side.BUY, OrderType.MARKET, 10, 999);
    assertEquals(OrderStatus.FILLED, order.status());
    assertEquals(1, order.id());
    assertEquals("AAPL", order.symbol());
    assertEquals(0, order.triggerPrice(), 0);
    assertEquals(100, order.fillPrice(), 0);
    assertEquals(clock.instant(), order.closedAt());
    assertEquals(99_000, engine.getAccount().getCash(), 1e-9);
    assertEquals(10, engine.getAccount().sharesOf("AAPL"), 0);
    assertEquals(1, engine.marketOrderLatency().count());
    assertEquals(2.0, engine.marketOrderLatency().medianMs(), 1e-9);
    verify(saver).save(any(), anyList());
    assertTrue("market orders are reported by the caller", notified.isEmpty());
  }

  @Test
  public void marketBuyWithoutEnoughCashIsRejected() throws IOException {
    Order order = engine.place("AAPL", Side.BUY, OrderType.MARKET, 2000, 0);
    assertEquals(OrderStatus.REJECTED, order.status());
    assertEquals("Not enough cash: this costs $200,000.00 and $100,000.00 is available.",
            order.note());
    assertEquals(100_000, engine.getAccount().getCash(), 0);
  }

  @Test
  public void marketBuyRespectsCashSetAsideForLimitOrders() throws IOException {
    engine.place("AAPL", Side.BUY, OrderType.LIMIT, 900, 100); // sets aside $90,000
    assertEquals(10_000, engine.availableCash(), 1e-9);
    assertEquals(OrderStatus.REJECTED,
            engine.place("MSFT", Side.BUY, OrderType.MARKET, 300, 0).status());
    assertEquals(OrderStatus.FILLED,
            engine.place("MSFT", Side.BUY, OrderType.MARKET, 200, 0).status());
  }

  @Test
  public void marketOrderPriceErrorsPlaceNoOrder() throws IOException {
    when(quotes.getQuote("NOPE")).thenThrow(new IOException("no data"));
    try {
      engine.place("NOPE", Side.BUY, OrderType.MARKET, 1, 0);
      fail();
    } catch (IOException e) {
      assertEquals("no data", e.getMessage());
    }
    assertTrue(engine.getOrders().isEmpty());
  }

  @Test
  public void zeroPriceIsRejected() throws IOException {
    price("AAPL", 0);
    assertEquals("No valid price for AAPL.",
            engine.place("AAPL", Side.BUY, OrderType.MARKET, 1, 0).note());
  }

  @Test
  public void invalidOrdersAreRefused() {
    Object[][] cases = {
      {"AAPL", Side.BUY, OrderType.MARKET, 0.0, 0.0, "Quantity must be a positive number."},
      {"AAPL", Side.BUY, OrderType.MARKET, Double.NaN, 0.0, "Quantity must be a positive number."},
      {"AAPL", Side.BUY, OrderType.MARKET, Double.POSITIVE_INFINITY, 0.0,
        "Quantity must be a positive number."},
      {"AAPL", Side.BUY, OrderType.STOP_LOSS, 1.0, 90.0,
        "Stop-loss orders sell shares; choose sell."},
      {"AAPL", Side.BUY, OrderType.LIMIT, 1.0, 0.0, "The limit price must be a positive number."},
      {"AAPL", Side.SELL, OrderType.STOP_LOSS, 1.0, Double.POSITIVE_INFINITY,
        "The stop-loss price must be a positive number."},
      {"A$PL", Side.BUY, OrderType.MARKET, 1.0, 0.0, "Invalid stock symbol: \"A$PL\""},
      {"AAPL", Side.SELL, OrderType.MARKET, 1.0, 0.0,
        "Not enough shares: 0 AAPL available to sell."},
      {"AAPL", Side.BUY, OrderType.LIMIT, 1001.0, 100.0,
        "Not enough cash: this order needs $100,100.00 and $100,000.00 is available."},
    };
    for (Object[] c : cases) {
      try {
        engine.place((String) c[0], (Side) c[1], (OrderType) c[2], (Double) c[3], (Double) c[4]);
        fail("accepted " + Arrays.toString(c));
      } catch (IllegalArgumentException | IOException e) {
        assertEquals(c[5], e.getMessage());
      }
    }
    assertTrue(engine.getOrders().isEmpty());
  }

  @Test
  public void limitBuyWaitsForItsPrice() throws IOException {
    Order placed = engine.place("AAPL", Side.BUY, OrderType.LIMIT, 10, 95);
    assertEquals(OrderStatus.PENDING, placed.status());
    assertNull(placed.closedAt());
    verifyNoInteractions(quotes);

    assertTrue(engine.checkPendingOrders().isEmpty()); // price 100 > 95
    price("AAPL", 94.5);
    clock.advanceSeconds(1);
    List<Order> filled = engine.checkPendingOrders();
    assertEquals(1, filled.size());
    assertEquals(94.5, filled.get(0).fillPrice(), 0); // fills at the better price
    assertEquals(filled, notified);
    assertEquals(100_000 - 945, engine.getAccount().getCash(), 1e-9);
    assertEquals(1, engine.triggeredOrderLatency().count());
    assertEquals(2, engine.checkDuration().count());
  }

  @Test
  public void limitSellAndStopLossTriggerOnTheirSide() throws IOException {
    engine.place("AAPL", Side.BUY, OrderType.MARKET, 20, 0); // 20 at $100
    engine.place("AAPL", Side.SELL, OrderType.LIMIT, 10, 110);
    engine.place("AAPL", Side.SELL, OrderType.STOP_LOSS, 10, 90);

    price("AAPL", 105);
    assertTrue(engine.checkPendingOrders().isEmpty());

    price("AAPL", 111);
    List<Order> first = engine.checkPendingOrders();
    assertEquals(1, first.size());
    assertEquals(2, first.get(0).id());

    price("AAPL", 89);
    List<Order> second = engine.checkPendingOrders();
    assertEquals(3, second.get(0).id());
    assertEquals(89, second.get(0).fillPrice(), 0);

    PaperAccount account = engine.getAccount();
    assertEquals(0, account.sharesOf("AAPL"), 0);
    assertEquals((111 - 100) * 10 + (89 - 100) * 10, account.getRealizedProfit(), 1e-9);
  }

  @Test
  public void pendingSellsSetAsideShares() throws IOException {
    engine.place("AAPL", Side.BUY, OrderType.MARKET, 10, 0);
    engine.place("AAPL", Side.SELL, OrderType.STOP_LOSS, 10, 90);
    try {
      engine.place("AAPL", Side.SELL, OrderType.MARKET, 1, 0);
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Not enough shares: 0 AAPL available to sell.", e.getMessage());
    }
  }

  @Test
  public void eachSymbolIsPricedOncePerCheck() throws IOException {
    engine.place("AAPL", Side.BUY, OrderType.LIMIT, 1, 90);
    engine.place("AAPL", Side.BUY, OrderType.LIMIT, 1, 80);
    engine.place("AAPL", Side.BUY, OrderType.LIMIT, 1, 70);
    engine.place("MSFT", Side.BUY, OrderType.LIMIT, 1, 40);
    engine.checkPendingOrders();
    verify(quotes, times(1)).getQuote("AAPL");
    verify(quotes, times(1)).getQuote("MSFT");
  }

  @Test
  public void priceErrorsLeaveOrdersPendingAndOtherSymbolsChecked() throws IOException {
    when(quotes.getQuote("NOPE")).thenThrow(new IOException("rate limit"));
    engine.place("NOPE", Side.BUY, OrderType.LIMIT, 1, 10);
    engine.place("AAPL", Side.BUY, OrderType.LIMIT, 1, 200);
    List<Order> changed = engine.checkPendingOrders();
    assertEquals(1, changed.size());
    assertEquals("AAPL", changed.get(0).symbol());
    assertEquals("NOPE: rate limit", engine.getLastError());
    assertTrue(engine.getOrders().get(0).isOpen());
  }

  @Test
  public void checkWithNothingPendingCallsNothing() {
    assertTrue(engine.checkPendingOrders().isEmpty());
    verifyNoInteractions(quotes);
    assertEquals(0, engine.checkDuration().count());
  }

  @Test
  public void cancelReleasesReservedCash() throws IOException {
    engine.place("AAPL", Side.BUY, OrderType.LIMIT, 100, 90);
    assertEquals(91_000, engine.availableCash(), 1e-9);
    Order cancelled = engine.cancel(1);
    assertEquals(OrderStatus.CANCELLED, cancelled.status());
    assertEquals(100_000, engine.availableCash(), 1e-9);
    price("AAPL", 1);
    assertTrue(engine.checkPendingOrders().isEmpty());
  }

  @Test
  public void cancelErrors() throws IOException {
    engine.place("AAPL", Side.BUY, OrderType.MARKET, 1, 0);
    try {
      engine.cancel(1);
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Order #1 is already filled.", e.getMessage());
    }
    try {
      engine.cancel(42);
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("There is no order #42.", e.getMessage());
    }
  }

  @Test
  public void numberingContinuesFromLoadedOrders() throws IOException {
    Order old = new Order(7, "AAPL", Side.BUY, OrderType.LIMIT, 1, 50, OrderStatus.PENDING,
            Instant.EPOCH, null, 0, "");
    OrderEngine loaded = newEngine(new PaperAccount(), List.of(old));
    assertEquals(8, loaded.place("AAPL", Side.BUY, OrderType.LIMIT, 1, 60).id());
    assertEquals(100_000 - 50 - 60, loaded.availableCash(), 1e-9);
  }

  @Test
  public void saveFailuresAreReported() throws IOException {
    doThrow(new IOException("disk full")).when(saver).save(any(), anyList());
    engine.place("AAPL", Side.BUY, OrderType.LIMIT, 1, 50);
    assertEquals("Couldn't save the paper account: disk full", engine.getLastError());
  }

  @Test
  public void fillRejectedIfCashWasSpentElsewhere() throws IOException {
    // A loaded pending order whose cash is no longer there (e.g. an edited file).
    Order old = new Order(1, "AAPL", Side.BUY, OrderType.LIMIT, 10, 100, OrderStatus.PENDING,
            Instant.EPOCH, null, 0, "");
    OrderEngine loaded = newEngine(new PaperAccount(50, 0, List.of()), List.of(old));
    List<Order> changed = loaded.checkPendingOrders();
    assertEquals(OrderStatus.REJECTED, changed.get(0).status());
    assertEquals("Not enough cash: this costs $1,000.00 and $50.00 is available.",
            changed.get(0).note());
  }

  /** Orders placed from several threads while the background check runs stay consistent. */
  @Test
  public void concurrentOrdersKeepAccountConsistent() throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(8);
    try {
      List<Future<?>> tasks = new ArrayList<>();
      for (int i = 0; i < 200; i++) {
        tasks.add(pool.submit(() -> {
          engine.place("AAPL", Side.BUY, OrderType.MARKET, 1, 0);
          return null;
        }));
        tasks.add(pool.submit(() -> {
          engine.place("MSFT", Side.BUY, OrderType.LIMIT, 1, 60);
          return null;
        }));
        tasks.add(pool.submit(engine::checkPendingOrders));
      }
      for (Future<?> t : tasks) {
        t.get(10, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }
    engine.checkPendingOrders();
    PaperAccount account = engine.getAccount();
    assertEquals(200, account.sharesOf("AAPL"), 0);
    assertEquals(200, account.sharesOf("MSFT"), 0);
    assertEquals(100_000 - 200 * 100 - 200 * 50, account.getCash(), 1e-6);
    assertEquals(400, engine.getOrders().size());
  }
}
