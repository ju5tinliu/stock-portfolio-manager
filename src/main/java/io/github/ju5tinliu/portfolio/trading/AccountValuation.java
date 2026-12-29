package io.github.ju5tinliu.portfolio.trading;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.github.ju5tinliu.portfolio.market.Quote;

/**
 * The paper account valued at live prices: total value, today's change and each holding.
 * Holdings without a quote are valued at their average cost and marked as not priced.
 */
public record AccountValuation(double cash, double buyingPower, List<Holding> holdings) {

  /** One stock held, with its latest price. */
  public record Holding(String symbol, double shares, double averageCost, double price,
                        double previousClose, boolean priced) {

    public double marketValue() {
      return shares * price;
    }

    /** Change since the previous close, in dollars for the whole holding. */
    public double dayChange() {
      return priced ? (price - previousClose) * shares : 0;
    }

    public double dayChangePercent() {
      return priced && previousClose > 0 ? 100 * (price - previousClose) / previousClose : 0;
    }

    public double totalReturn() {
      return (price - averageCost) * shares;
    }
  }

  /** Values an account using whichever quotes are available. */
  public static AccountValuation of(PaperAccount account, double buyingPower,
                                    Map<String, Quote> quotes) {
    List<Holding> holdings = new ArrayList<>();
    for (Position p : account.getPositions()) {
      Quote q = quotes.get(p.symbol());
      holdings.add(q == null
          ? new Holding(p.symbol(), p.quantity(), p.averageCost(), p.averageCost(),
              p.averageCost(), false)
          : new Holding(p.symbol(), p.quantity(), p.averageCost(), q.price(),
              q.previousClose(), true));
    }
    return new AccountValuation(account.getCash(), buyingPower, holdings);
  }

  public double positionsValue() {
    return holdings.stream().mapToDouble(Holding::marketValue).sum();
  }

  public double totalValue() {
    return cash + positionsValue();
  }

  /** The account's change since the previous close, from the holdings' price moves. */
  public double dayChange() {
    return holdings.stream().mapToDouble(Holding::dayChange).sum();
  }

  public double dayChangePercent() {
    double start = totalValue() - dayChange();
    return start > 0 ? 100 * dayChange() / start : 0;
  }

  /** Returns the holding for a symbol, or null. */
  public Holding holding(String symbol) {
    return holdings.stream().filter(h -> h.symbol().equals(symbol)).findFirst().orElse(null);
  }
}
