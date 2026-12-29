package io.github.ju5tinliu.portfolio.trading;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A simulated brokerage account: cash and the shares bought with it. No real money is involved.
 * Not thread-safe; {@link OrderEngine} guards it.
 */
public class PaperAccount {

  /** Cash a new account starts with. */
  public static final double STARTING_CASH = 100_000.0;

  private static final double EPSILON = 1e-9;

  private double cash;
  private double realizedProfit;
  private final Map<String, Position> positions = new TreeMap<>();

  /**
   * Creates an account.
   *
   * @param cash           the cash balance
   * @param realizedProfit profit or loss already taken on sales
   * @param positions      the shares held
   */
  public PaperAccount(double cash, double realizedProfit, List<Position> positions) {
    this.cash = cash;
    this.realizedProfit = realizedProfit;
    positions.forEach(p -> this.positions.put(p.symbol(), p));
  }

  /**
   * Creates an account holding only {@link #STARTING_CASH}.
   */
  public PaperAccount() {
    this(STARTING_CASH, 0, List.of());
  }

  void buy(String symbol, double quantity, double price) {
    double cost = quantity * price;
    if (cost > cash + EPSILON) {
      throw new IllegalStateException("Not enough cash: this costs " + Money.dollars(cost)
              + " and the account has " + Money.dollars(cash) + ".");
    }
    cash -= cost;
    Position old = positions.get(symbol);
    double held = old == null ? 0 : old.quantity();
    double paid = old == null ? 0 : old.quantity() * old.averageCost();
    positions.put(symbol, new Position(symbol, held + quantity, (paid + cost) / (held + quantity)));
  }

  void sell(String symbol, double quantity, double price) {
    Position old = positions.get(symbol);
    if (old == null || old.quantity() < quantity - EPSILON) {
      throw new IllegalStateException("Not enough shares: the account holds "
              + Money.shares(old == null ? 0 : old.quantity()) + " " + symbol + ".");
    }
    cash += quantity * price;
    realizedProfit += (price - old.averageCost()) * quantity;
    double left = old.quantity() - quantity;
    if (left <= EPSILON) {
      positions.remove(symbol);
    } else {
      positions.put(symbol, new Position(symbol, left, old.averageCost()));
    }
  }

  /**
   * Returns the cash balance.
   *
   * @return the cash
   */
  public double getCash() {
    return cash;
  }

  /**
   * Returns the profit or loss taken on sales so far.
   *
   * @return the realized profit (negative for a loss)
   */
  public double getRealizedProfit() {
    return realizedProfit;
  }

  /**
   * Returns the shares held, by symbol.
   *
   * @return the positions in symbol order
   */
  public List<Position> getPositions() {
    return new ArrayList<>(positions.values());
  }

  /**
   * Returns the shares held in one stock.
   *
   * @param symbol the ticker
   * @return the number of shares, or 0
   */
  public double sharesOf(String symbol) {
    Position p = positions.get(symbol);
    return p == null ? 0 : p.quantity();
  }

  PaperAccount copy() {
    return new PaperAccount(cash, realizedProfit, getPositions());
  }
}
