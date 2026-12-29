package io.github.ju5tinliu.portfolio.trading;

/** How an order decides when to execute. */
public enum OrderType {
  /** Executes right away at the current price. */
  MARKET,
  /** Buys at or below, or sells at or above, the limit price. */
  LIMIT,
  /** Sells once the price falls to or below the stop price. */
  STOP_LOSS;

  /**
   * Returns whether an order of this type and side executes at the current price. The trigger
   * price is ignored for market orders, which always execute.
   */
  public boolean isTriggered(Side side, double price, double triggerPrice) {
    switch (this) {
      case LIMIT:
        return side == Side.BUY ? price <= triggerPrice : price >= triggerPrice;
      case STOP_LOSS:
        return price <= triggerPrice;
      default:
        return true;
    }
  }

  /** Returns a readable lower-case name, e.g. "stop-loss". */
  public String label() {
    return name().toLowerCase().replace('_', '-');
  }
}
