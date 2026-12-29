package io.github.ju5tinliu.portfolio.trading;

import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import io.github.ju5tinliu.portfolio.market.Quote;
import io.github.ju5tinliu.portfolio.market.QuoteProvider;
import io.github.ju5tinliu.portfolio.model.Portfolio;

/**
 * Places, cancels and executes paper-trading orders against live prices.
 *
 * <p>Market orders execute when placed. Limit and stop-loss orders wait until
 * {@link #checkPendingOrders()} (run every second by {@link OrderService}) sees a price that
 * meets their condition. Cash for pending limit buys and shares for pending sells are set
 * aside, so two orders can't spend the same money or sell the same shares.
 *
 * <p>Thread-safe: the order service and the interface use it at the same time. Prices are
 * fetched without holding the lock, so a slow API call never blocks the interface.
 */
public class OrderEngine {

  /** Saves the account and orders after every change. */
  @FunctionalInterface
  public interface Saver {
    /**
     * Saves the state.
     *
     * @param account a copy of the account
     * @param orders  every order
     * @throws IOException if saving fails
     */
    void save(PaperAccount account, List<Order> orders) throws IOException;
  }

  private static final double EPSILON = 1e-9;

  private final PaperAccount account;
  private final Map<Long, Order> orders = new LinkedHashMap<>();
  private final QuoteProvider quotes;
  private final Clock clock;
  private final LongSupplier nanoTime;
  private final Saver saver;
  private final List<Consumer<Order>> listeners = new CopyOnWriteArrayList<>();
  private final LatencyTracker marketLatency = new LatencyTracker();
  private final LatencyTracker triggerLatency = new LatencyTracker();
  private final LatencyTracker checkDuration = new LatencyTracker();
  private long nextId = 1;
  private volatile String lastError = "";

  /**
   * Creates an engine.
   *
   * @param account  the account orders trade in
   * @param orders   orders from earlier runs
   * @param quotes   where prices come from
   * @param clock    gives order times
   * @param nanoTime gives a high-resolution time for measuring latency
   * @param saver    saves after each change
   */
  public OrderEngine(PaperAccount account, List<Order> orders, QuoteProvider quotes,
                     Clock clock, LongSupplier nanoTime, Saver saver) {
    this.account = account;
    for (Order order : orders) {
      this.orders.put(order.id(), order);
      nextId = Math.max(nextId, order.id() + 1);
    }
    this.quotes = quotes;
    this.clock = clock;
    this.nanoTime = nanoTime;
    this.saver = saver;
  }

  /**
   * Loads the saved account and orders and creates an engine that saves back to the same
   * store, using the system clock.
   *
   * @param store  where the account is saved
   * @param quotes where prices come from
   * @return the engine
   * @throws IOException if the saved account can't be read
   */
  public static OrderEngine load(TradingStore store, QuoteProvider quotes) throws IOException {
    TradingStore.State state = store.load();
    return new OrderEngine(state.account(), state.orders(), quotes, Clock.systemUTC(),
            System::nanoTime, store);
  }

  /**
   * Adds a listener told about each limit or stop-loss order that the background check fills
   * or rejects.
   *
   * @param listener the listener; it is called on the order service's thread
   */
  public void addListener(Consumer<Order> listener) {
    listeners.add(listener);
  }

  /**
   * Places an order. A market order executes now; others wait for their price.
   *
   * @param symbol       the ticker
   * @param side         buy or sell
   * @param type         market, limit or stop-loss
   * @param quantity     the number of shares
   * @param triggerPrice the limit or stop price; ignored for market orders
   * @return the order as it stands after placing (filled, pending or rejected)
   * @throws IllegalArgumentException if the order is invalid or can't be covered
   * @throws IOException              if a market order's price can't be fetched
   */
  public Order place(String symbol, Side side, OrderType type, double quantity,
                     double triggerPrice) throws IOException {
    String sym = Portfolio.normalizeSymbol(symbol);
    if (!(quantity > 0) || Double.isInfinite(quantity)) {
      throw new IllegalArgumentException("Quantity must be a positive number.");
    }
    if (type == OrderType.STOP_LOSS && side == Side.BUY) {
      throw new IllegalArgumentException("Stop-loss orders sell shares; choose sell.");
    }
    if (type != OrderType.MARKET && (!(triggerPrice > 0) || Double.isInfinite(triggerPrice))) {
      throw new IllegalArgumentException("The " + type.label()
              + " price must be a positive number.");
    }
    double trigger = type == OrderType.MARKET ? 0 : triggerPrice;

    if (type != OrderType.MARKET) {
      Order order;
      synchronized (this) {
        checkCovered(sym, side, quantity, trigger);
        order = new Order(nextId++, sym, side, type, quantity, trigger, OrderStatus.PENDING,
                clock.instant(), null, 0, "");
        orders.put(order.id(), order);
        save();
      }
      return order;
    }

    long start = nanoTime.getAsLong();
    Quote quote = quotes.getQuote(sym);
    Order result;
    synchronized (this) {
      checkCovered(sym, side, quantity, 0);
      Order order = new Order(nextId++, sym, side, type, quantity, 0, OrderStatus.PENDING,
              clock.instant(), null, 0, "");
      result = execute(order, quote.price());
      marketLatency.record(nanoTime.getAsLong() - start);
      save();
    }
    return result;
  }

  /** Throws if a sell would use shares that are missing or set aside for other orders. */
  private void checkCovered(String sym, Side side, double quantity, double limitPrice) {
    if (side == Side.SELL) {
      double free = account.sharesOf(sym) - reservedShares(sym);
      if (quantity > free + EPSILON) {
        throw new IllegalArgumentException("Not enough shares: " + Money.shares(free) + " "
                + sym + " available to sell.");
      }
    } else if (limitPrice > 0 && quantity * limitPrice > availableCash() + EPSILON) {
      throw new IllegalArgumentException("Not enough cash: this order needs "
              + Money.dollars(quantity * limitPrice) + " and "
              + Money.dollars(availableCash()) + " is available.");
    }
  }

  /** Fills an order at a price, or rejects it if the account can't cover it. */
  private Order execute(Order order, double price) {
    Order result;
    try {
      if (!(price > 0)) {
        throw new IllegalStateException("No valid price for " + order.symbol() + ".");
      }
      if (order.side() == Side.BUY) {
        if (order.quantity() * price > availableCash(order.id()) + EPSILON) {
          throw new IllegalStateException("Not enough cash: this costs "
                  + Money.dollars(order.quantity() * price) + " and "
                  + Money.dollars(availableCash(order.id())) + " is available.");
        }
        account.buy(order.symbol(), order.quantity(), price);
      } else {
        account.sell(order.symbol(), order.quantity(), price);
      }
      result = order.filled(price, clock.instant());
    } catch (IllegalStateException e) {
      result = order.closed(OrderStatus.REJECTED, clock.instant(), e.getMessage());
    }
    orders.put(result.id(), result);
    return result;
  }

  /**
   * Cancels a pending order.
   *
   * @param id the order number
   * @return the cancelled order
   * @throws IllegalArgumentException if there is no pending order with that number
   */
  public Order cancel(long id) {
    Order cancelled;
    synchronized (this) {
      Order order = orders.get(id);
      if (order == null) {
        throw new IllegalArgumentException("There is no order #" + id + ".");
      }
      if (!order.isOpen()) {
        throw new IllegalArgumentException("Order #" + id + " is already "
                + order.status().name().toLowerCase() + ".");
      }
      cancelled = order.closed(OrderStatus.CANCELLED, clock.instant(), "");
      orders.put(id, cancelled);
      save();
    }
    return cancelled;
  }

  /**
   * Fetches a price for each symbol with pending orders and executes the orders whose
   * condition is met. Each symbol's price is fetched once, however many orders use it.
   *
   * @return the orders filled or rejected by this check
   */
  public List<Order> checkPendingOrders() {
    long checkStart = nanoTime.getAsLong();
    Set<String> symbols = new LinkedHashSet<>();
    synchronized (this) {
      orders.values().stream().filter(Order::isOpen).forEach(o -> symbols.add(o.symbol()));
    }
    List<Order> changed = new ArrayList<>();
    for (String symbol : symbols) {
      Quote quote;
      try {
        quote = quotes.getQuote(symbol);
      } catch (IOException | RuntimeException e) {
        lastError = symbol + ": " + e.getMessage();
        continue;
      }
      long received = nanoTime.getAsLong();
      synchronized (this) {
        List<Order> due = new ArrayList<>();
        for (Order o : orders.values()) {
          if (o.isOpen() && o.symbol().equals(symbol)
                  && o.type().isTriggered(o.side(), quote.price(), o.triggerPrice())) {
            due.add(o);
          }
        }
        for (Order o : due) {
          changed.add(execute(o, quote.price()));
          triggerLatency.record(nanoTime.getAsLong() - received);
        }
        if (!due.isEmpty()) {
          save();
        }
      }
    }
    if (!symbols.isEmpty()) {
      checkDuration.record(nanoTime.getAsLong() - checkStart);
    }
    changed.forEach(this::notifyListeners);
    return changed;
  }

  private void notifyListeners(Order order) {
    for (Consumer<Order> listener : listeners) {
      listener.accept(order);
    }
  }

  private void save() {
    try {
      saver.save(account.copy(), new ArrayList<>(orders.values()));
    } catch (IOException e) {
      lastError = "Couldn't save the paper account: " + e.getMessage();
    }
  }

  /**
   * Returns cash not set aside for pending limit buys.
   *
   * @return the available cash
   */
  public synchronized double availableCash() {
    return availableCash(-1);
  }

  private double availableCash(long ignoreId) {
    double reserved = 0;
    for (Order o : orders.values()) {
      if (o.isOpen() && o.side() == Side.BUY && o.id() != ignoreId) {
        reserved += o.quantity() * o.triggerPrice();
      }
    }
    return account.getCash() - reserved;
  }

  private double reservedShares(String symbol) {
    double reserved = 0;
    for (Order o : orders.values()) {
      if (o.isOpen() && o.side() == Side.SELL && o.symbol().equals(symbol)) {
        reserved += o.quantity();
      }
    }
    return reserved;
  }

  /**
   * Returns every order, oldest first.
   *
   * @return the orders
   */
  public synchronized List<Order> getOrders() {
    return new ArrayList<>(orders.values());
  }

  /**
   * Returns a copy of the account.
   *
   * @return the account as it is now
   */
  public synchronized PaperAccount getAccount() {
    return account.copy();
  }

  /**
   * Returns the time from placing a market order to it being filled, including fetching the
   * price.
   *
   * @return the latency summary
   */
  public LatencyTracker.Summary marketOrderLatency() {
    return marketLatency.summary();
  }

  /**
   * Returns the time from the order service receiving a price that meets a limit or stop
   * order's condition to that order being filled.
   *
   * @return the latency summary
   */
  public LatencyTracker.Summary triggeredOrderLatency() {
    return triggerLatency.summary();
  }

  /**
   * Returns how long each check of pending orders took, including fetching prices.
   *
   * @return the duration summary
   */
  public LatencyTracker.Summary checkDuration() {
    return checkDuration.summary();
  }

  /**
   * Returns the last error from a background check or save, or an empty string.
   *
   * @return the error message
   */
  public String getLastError() {
    return lastError;
  }
}
