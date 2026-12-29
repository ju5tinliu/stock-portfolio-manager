package io.github.ju5tinliu.portfolio.trading;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class TradingStoreTest {

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  @Test
  public void missingFileMeansNewAccount() throws IOException {
    TradingStore.State state = new TradingStore(new File(tmp.getRoot(), "none.xml")).load();
    assertEquals(PaperAccount.STARTING_CASH, state.account().getCash(), 0);
    assertTrue(state.orders().isEmpty());
  }

  @Test
  public void savesAndLoadsEverything() throws IOException {
    File file = new File(tmp.getRoot(), "trading/paper-account.xml"); // folder made on save
    TradingStore store = new TradingStore(file);
    PaperAccount account = new PaperAccount(1234.5678, -12.25,
            List.of(new Position("AAPL", 2.5, 101.1), new Position("BRK.B", 1, 400)));
    Instant t = Instant.parse("2026-01-05T15:00:00.123Z");
    List<Order> orders = List.of(
        new Order(1, "AAPL", Side.BUY, OrderType.MARKET, 2.5, 0, OrderStatus.FILLED, t, t,
            101.1, ""),
        new Order(2, "BRK.B", Side.SELL, OrderType.STOP_LOSS, 1, 380, OrderStatus.PENDING, t,
            null, 0, ""),
        new Order(3, "MSFT", Side.BUY, OrderType.LIMIT, 1, 10, OrderStatus.REJECTED, t, t, 0,
            "Not enough cash: <\"&'>"));
    store.save(account, orders);

    TradingStore.State loaded = store.load();
    assertEquals(1234.5678, loaded.account().getCash(), 0);
    assertEquals(-12.25, loaded.account().getRealizedProfit(), 0);
    assertEquals(account.getPositions(), loaded.account().getPositions());
    assertEquals(orders, loaded.orders());
  }

  @Test
  public void damagedFileIsAnError() throws IOException {
    File file = tmp.newFile("bad.xml");
    Files.writeString(file.toPath(), "<PaperAccount cash=\"lots\"/>");
    try {
      new TradingStore(file).load();
      fail();
    } catch (IOException e) {
      assertTrue(e.getMessage(), e.getMessage().startsWith("The paper account file "));
    }
  }

  @Test
  public void engineLoadsFromStore() throws IOException {
    File file = new File(tmp.getRoot(), "a.xml");
    TradingStore store = new TradingStore(file);
    store.save(new PaperAccount(500, 0, List.of()), List.of());
    OrderEngine engine = OrderEngine.load(store, symbol -> {
      throw new IOException("offline");
    });
    assertEquals(500, engine.getAccount().getCash(), 0);
    engine.place("AAPL", Side.BUY, OrderType.LIMIT, 1, 100);
    assertEquals(1, store.load().orders().size());
  }
}
