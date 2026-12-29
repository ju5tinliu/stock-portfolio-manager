package io.github.ju5tinliu.portfolio.controller;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.ju5tinliu.portfolio.market.LiveMarketData;
import io.github.ju5tinliu.portfolio.market.PriceHistory;
import io.github.ju5tinliu.portfolio.market.PricePoint;
import io.github.ju5tinliu.portfolio.market.Quote;
import io.github.ju5tinliu.portfolio.market.SymbolDirectory;
import io.github.ju5tinliu.portfolio.model.Portfolio;
import io.github.ju5tinliu.portfolio.trading.AccountValuation;
import io.github.ju5tinliu.portfolio.trading.EquityHistory;
import io.github.ju5tinliu.portfolio.trading.Order;
import io.github.ju5tinliu.portfolio.trading.OrderEngine;
import io.github.ju5tinliu.portfolio.trading.OrderType;
import io.github.ju5tinliu.portfolio.trading.Side;

/**
 * Supplies the desktop window's pages with data: the account valued at live prices, stock pages
 * and order actions. Calls may wait on the network, so the window runs them off the Swing thread.
 */
public class DashboardController {

  /** Chart time ranges. */
  public enum Range {
    DAY("1D", Duration.ofDays(1)),
    WEEK("1W", Duration.ofDays(7)),
    MONTH("1M", Duration.ofDays(30)),
    YEAR("1Y", Duration.ofDays(365)),
    ALL("ALL", null);

    private final String label;
    private final Duration length;

    Range(String label, Duration length) {
      this.label = label;
      this.length = length;
    }

    public String label() {
      return label;
    }
  }

  /** Everything a stock page shows. */
  public record StockPage(String symbol, String name, Quote quote, List<PricePoint> prices,
                          AccountValuation.Holding holding, double buyingPower,
                          double sharesAvailable) {
  }

  private final OrderEngine engine;
  private final LiveMarketData live;
  private final EquityHistory equity;
  private final PriceHistory prices;
  private final Clock clock;

  public DashboardController(OrderEngine engine, LiveMarketData live, EquityHistory equity,
                             PriceHistory prices, Clock clock) {
    this.engine = engine;
    this.live = live;
    this.equity = equity;
    this.prices = prices;
    this.clock = clock;
  }

  /**
   * Values the account at current prices and records the total for the account chart. A stock
   * whose price can't be fetched is valued at its average cost.
   */
  public AccountValuation refreshAccount() {
    Map<String, Quote> quotes = new HashMap<>();
    for (AccountValuation.Holding h :
        AccountValuation.of(engine.getAccount(), 0, Map.of()).holdings()) {
      try {
        Quote quote = live.quote(h.symbol()).quote();
        quotes.put(h.symbol(), quote);
        prices.record(h.symbol(), clock.instant(), quote.price());
      } catch (IOException e) {
        // Shown as not priced; the next refresh tries again.
      }
    }
    AccountValuation valuation =
        AccountValuation.of(engine.getAccount(), engine.availableCash(), quotes);
    equity.record(clock.instant(), valuation.totalValue());
    return valuation;
  }

  /** Returns the account values recorded within a range, oldest first. */
  public List<PricePoint> accountHistory(Range range) {
    Instant from = range.length == null ? Instant.EPOCH : clock.instant().minus(range.length);
    return equity.since(from);
  }

  /**
   * Loads a stock page. The chart starts at the day's open and adds each price fetched while
   * the app runs.
   *
   * @throws IllegalArgumentException if the symbol is not a valid ticker
   * @throws IOException              if the quote can't be fetched
   */
  public StockPage loadStock(String symbol) throws IOException {
    String sym = Portfolio.normalizeSymbol(symbol);
    Quote quote = live.quote(sym).quote();
    Instant now = clock.instant();
    if (prices.series(sym).isEmpty() && quote.open() > 0) {
      prices.record(sym, now.minusMillis(1), quote.open());
    }
    prices.record(sym, now, quote.price());

    String name = sym;
    try {
      name = live.findSymbol(sym).map(SymbolDirectory.Listing::description)
          .filter(d -> !d.isBlank()).orElse(sym);
    } catch (IOException e) {
      // The page still works without the company name.
    }
    AccountValuation.Holding holding = AccountValuation
        .of(engine.getAccount(), 0, Map.of(sym, quote)).holding(sym);
    return new StockPage(sym, name, quote, prices.series(sym), holding,
        engine.availableCash(), engine.availableShares(sym));
  }

  /** Places an order; see {@link OrderEngine#place}. */
  public Order placeOrder(String symbol, Side side, OrderType type, double quantity,
                          double triggerPrice) throws IOException {
    return engine.place(symbol, side, type, quantity, triggerPrice);
  }

  public Order cancelOrder(long id) {
    return engine.cancel(id);
  }

  public List<Order> orders() {
    return engine.getOrders();
  }

  /** Searches listed symbols by ticker or company name. */
  public List<SymbolDirectory.Listing> search(String query) throws IOException {
    return live.searchSymbols(query, 8);
  }

  public boolean isLive() {
    return live.isConfigured();
  }
}
