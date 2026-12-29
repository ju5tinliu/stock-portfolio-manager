package io.github.ju5tinliu.portfolio.trading;

import org.junit.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** Tests for the small trading types: order types, orders, money formatting, the account. */
public class TradingBasicsTest {

  @Test
  public void orderTypeConditions() {
    assertTrue(OrderType.MARKET.isTriggered(Side.BUY, 123, 0));
    assertTrue(OrderType.LIMIT.isTriggered(Side.BUY, 99, 100));
    assertTrue(OrderType.LIMIT.isTriggered(Side.BUY, 100, 100));
    assertFalse(OrderType.LIMIT.isTriggered(Side.BUY, 100.01, 100));
    assertTrue(OrderType.LIMIT.isTriggered(Side.SELL, 100, 100));
    assertFalse(OrderType.LIMIT.isTriggered(Side.SELL, 99.99, 100));
    assertTrue(OrderType.STOP_LOSS.isTriggered(Side.SELL, 90, 90));
    assertFalse(OrderType.STOP_LOSS.isTriggered(Side.SELL, 90.01, 90));
    assertEquals("stop-loss", OrderType.STOP_LOSS.label());
  }

  @Test
  public void orderSummaries() {
    Order pending = new Order(3, "AAPL", Side.SELL, OrderType.LIMIT, 2.5, 200,
            OrderStatus.PENDING, Instant.EPOCH, null, 0, "");
    assertEquals("Order #3 placed: sell 2.5 AAPL, limit $200.00. It will execute when the price"
            + " is $200.00 or higher.", pending.summary());
    assertEquals("Order #3 filled: sold 2.5 AAPL at $201.00 ($502.50).",
            pending.filled(201, Instant.EPOCH).summary());
    assertEquals("Order #3 cancelled: sell 2.5 AAPL, limit $200.00.",
            pending.closed(OrderStatus.CANCELLED, Instant.EPOCH, "").summary());
    assertEquals("Order #3 rejected: why",
            pending.closed(OrderStatus.REJECTED, Instant.EPOCH, "why").summary());
    Order market = new Order(4, "MSFT", Side.BUY, OrderType.MARKET, 1, 0,
            OrderStatus.PENDING, Instant.EPOCH, null, 0, "");
    assertEquals("buy 1 MSFT, market", market.describe());
  }

  @Test
  public void moneyFormatting() {
    assertEquals("$1,234.50", Money.dollars(1234.5));
    assertEquals("-$3.00", Money.dollars(-3));
    assertEquals("$0.00", Money.dollars(-0.001));
    assertEquals("10", Money.shares(10.0));
    assertEquals("2.5", Money.shares(2.50));
    assertEquals("0.0001", Money.shares(0.0001));
  }

  @Test
  public void accountTracksAverageCostAndProfit() {
    PaperAccount account = new PaperAccount();
    assertEquals(PaperAccount.STARTING_CASH, account.getCash(), 0);
    account.buy("AAPL", 10, 100);
    account.buy("AAPL", 10, 110);
    assertEquals(List.of(new Position("AAPL", 20, 105)), account.getPositions());
    account.sell("AAPL", 5, 120);
    assertEquals(75, account.getRealizedProfit(), 1e-9);
    assertEquals(15, account.sharesOf("AAPL"), 0);
    account.sell("AAPL", 15, 100);
    assertEquals(0, account.sharesOf("AAPL"), 0);
    assertTrue(account.getPositions().isEmpty());
    assertEquals(100_000 - 2100 + 600 + 1500, account.getCash(), 1e-9);
  }

  @Test
  public void accountRefusesWhatItCantCover() {
    PaperAccount account = new PaperAccount(100, 0, List.of(new Position("AAPL", 1, 10)));
    try {
      account.buy("AAPL", 2, 60);
      fail();
    } catch (IllegalStateException e) {
      assertEquals("Not enough cash: this costs $120.00 and the account has $100.00.",
              e.getMessage());
    }
    try {
      account.sell("AAPL", 2, 10);
      fail();
    } catch (IllegalStateException e) {
      assertEquals("Not enough shares: the account holds 1 AAPL.", e.getMessage());
    }
    try {
      account.sell("MSFT", 1, 10);
      fail();
    } catch (IllegalStateException e) {
      assertEquals("Not enough shares: the account holds 0 MSFT.", e.getMessage());
    }
  }

  @Test
  public void latencySummary() {
    LatencyTracker tracker = new LatencyTracker();
    assertEquals("no orders yet", tracker.summary().describe("order"));
    for (int ms = 1; ms <= 100; ms++) {
      tracker.record(ms * 1_000_000L);
    }
    tracker.record(-5); // clock went backwards: counted as 0
    LatencyTracker.Summary s = tracker.summary();
    assertEquals(101, s.count());
    assertEquals(50, s.medianMs(), 0);
    assertEquals(95, s.p95Ms(), 0);
    assertEquals(100, s.maxMs(), 0);
    assertEquals("101 orders: median 50 ms, 95th percentile 95 ms, max 100 ms",
            s.describe("order"));

    LatencyTracker one = new LatencyTracker();
    one.record(1_234_567);
    assertEquals("1 check: median 1.23 ms, 95th percentile 1.23 ms, max 1.23 ms",
            one.summary().describe("check"));
  }

  @Test
  public void latencyKeepsRecentSamples() {
    LatencyTracker tracker = new LatencyTracker();
    tracker.record(999_000_000_000L);
    for (int i = 0; i < 10_000; i++) {
      tracker.record(1_000_000);
    }
    assertEquals(10_000, tracker.summary().count());
    assertEquals(1, tracker.summary().maxMs(), 0);
  }
}
