package io.github.ju5tinliu.portfolio.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import io.github.ju5tinliu.portfolio.market.PriceHistory;
import io.github.ju5tinliu.portfolio.market.PricePoint;
import io.github.ju5tinliu.portfolio.market.Quote;

/** Tests for account valuation, the saved account-value history and the price history. */
public class ValuationAndHistoryTest {

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private static final Instant T0 = Instant.parse("2026-12-29T15:00:00Z");

  @Test
  public void valuationUsesLivePricesAndCostWhenUnpriced() {
    PaperAccount account = new PaperAccount(500, 0, List.of(
        new Position("AAPL", 10, 90), new Position("MSFT", 2, 40)));
    AccountValuation v = AccountValuation.of(account, 400, Map.of("AAPL",
        new Quote("AAPL", 110, 10, 10, 0, 0, 0, 100, T0)));
    assertEquals(500 + 1100 + 80, v.totalValue(), 1e-9);
    assertEquals(1180, v.positionsValue(), 1e-9);
    assertEquals(100, v.dayChange(), 1e-9);
    assertEquals(100.0 * 100 / (1680 - 100), v.dayChangePercent(), 1e-9);
    assertEquals(400, v.buyingPower(), 0);

    AccountValuation.Holding aapl = v.holding("AAPL");
    assertEquals(10, aapl.dayChangePercent(), 1e-9);
    assertEquals(200, aapl.totalReturn(), 1e-9);
    AccountValuation.Holding msft = v.holding("MSFT");
    assertFalse(msft.priced());
    assertEquals(0, msft.dayChange(), 0);
    assertEquals(0, msft.dayChangePercent(), 0);
    assertNull(v.holding("NVDA"));
  }

  @Test
  public void emptyAccountHasNoChange() {
    AccountValuation v = AccountValuation.of(new PaperAccount(0, 0, List.of()), 0, Map.of());
    assertEquals(0, v.dayChangePercent(), 0);
    AccountValuation.Holding noClose = new AccountValuation.Holding("X", 1, 1, 2, 0, true);
    assertEquals(0, noClose.dayChangePercent(), 0);
  }

  @Test
  public void equityHistoryKeepsAMinuteBetweenSavedPoints() throws IOException {
    File file = new File(tmp.getRoot(), "trading/equity.csv");
    EquityHistory history = new EquityHistory(file);
    history.record(T0, 100);
    history.record(T0.plusSeconds(10), 101);   // second point
    history.record(T0.plusSeconds(20), 102);   // replaces it: still within a minute of the first
    history.record(T0.plusSeconds(70), 103);   // a minute after the first: kept
    List<PricePoint> all = history.since(Instant.EPOCH);
    assertEquals(List.of(100.0, 102.0, 103.0),
        all.stream().map(PricePoint::value).collect(Collectors.toList()));
    assertEquals(2, history.since(T0.plusSeconds(15)).size());

    EquityHistory reloaded = new EquityHistory(file);
    assertEquals(List.of(100.0, 102.0, 103.0), reloaded.since(Instant.EPOCH).stream()
        .map(PricePoint::value).collect(Collectors.toList()));
    assertEquals("", reloaded.getLastError());
  }

  @Test
  public void damagedLinesAreSkipped() throws IOException {
    File file = tmp.newFile("equity.csv");
    Files.writeString(file.toPath(), T0 + ",100\nnot,a,line\nbad-date,5\n" + T0 + ",x\n");
    assertEquals(1, new EquityHistory(file).since(Instant.EPOCH).size());
  }

  @Test
  public void unreadableOrUnwritableFilesAreReported() throws IOException {
    File folder = tmp.newFolder("is-a-folder.csv");
    EquityHistory history = new EquityHistory(folder);
    assertEquals("", history.getLastError()); // a folder isn't a file, so nothing is loaded
    history.record(T0, 1);
    history.record(T0.plusSeconds(120), 2);
    assertFalse(history.getLastError().isEmpty());
  }

  @Test
  public void priceHistoryRecordsInOrder() {
    PriceHistory prices = new PriceHistory();
    assertTrue(prices.series("AAPL").isEmpty());
    prices.record("aapl", T0, 1);
    prices.record("AAPL", T0, 2);                 // same time: ignored
    prices.record("AAPL", T0.minusSeconds(1), 3); // older: ignored
    prices.record("AAPL ", T0.plusSeconds(1), 4);
    assertEquals(List.of(new PricePoint(T0, 1), new PricePoint(T0.plusSeconds(1), 4)),
        prices.series("AAPL"));
  }

  @Test
  public void priceHistoryKeepsTheLatestPoints() {
    PriceHistory prices = new PriceHistory();
    for (int i = 0; i < 5_010; i++) {
      prices.record("X", T0.plusSeconds(i), i);
    }
    List<PricePoint> series = prices.series("X");
    assertEquals(5_000, series.size());
    assertEquals(10, series.get(0).value(), 0);
  }

  @Test
  public void engineReportsSharesFreeToSell() throws IOException {
    OrderEngine engine = new OrderEngine(new PaperAccount(0, 0, List.of(
        new Position("AAPL", 10, 1))), new java.util.ArrayList<>(), s -> {
          throw new IOException("offline");
        }, java.time.Clock.systemUTC(), System::nanoTime, (a, o) -> { });
    engine.place("AAPL", Side.SELL, OrderType.STOP_LOSS, 4, 1);
    assertEquals(6, engine.availableShares("AAPL"), 0);
    assertEquals(0, engine.availableShares("MSFT"), 0);
  }
}
