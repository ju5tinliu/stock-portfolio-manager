package io.github.ju5tinliu.portfolio.trading;

import java.time.Instant;

/**
 * One order and its current state. Orders are immutable: a fill or cancellation produces a new
 * copy, so they can be passed safely between the order service thread and the interface.
 *
 * @param id           the order number
 * @param symbol       the ticker
 * @param side         buy or sell
 * @param type         market, limit or stop-loss
 * @param quantity     the number of shares
 * @param triggerPrice the limit or stop price; 0 for market orders
 * @param status       the current status
 * @param createdAt    when the order was placed
 * @param closedAt     when it was filled, cancelled or rejected; null while pending
 * @param fillPrice    the price it was filled at; 0 if not filled
 * @param note         why it was rejected, or empty
 */
public record Order(long id, String symbol, Side side, OrderType type, double quantity,
                    double triggerPrice, OrderStatus status, Instant createdAt,
                    Instant closedAt, double fillPrice, String note) {

  /**
   * Returns whether the order is still waiting to execute.
   *
   * @return true if pending
   */
  public boolean isOpen() {
    return status == OrderStatus.PENDING;
  }

  Order filled(double price, Instant at) {
    return new Order(id, symbol, side, type, quantity, triggerPrice, OrderStatus.FILLED,
            createdAt, at, price, "");
  }

  Order closed(OrderStatus newStatus, Instant at, String why) {
    return new Order(id, symbol, side, type, quantity, triggerPrice, newStatus, createdAt, at,
            0, why);
  }

  /**
   * Says what happened to the order, e.g. "Order #3 filled: bought 10 AAPL at $180.00."
   *
   * @return a one-line summary
   */
  public String summary() {
    String head = "Order #" + id + " ";
    switch (status) {
      case FILLED:
        return head + "filled: " + (side == Side.BUY ? "bought " : "sold ")
                + Money.shares(quantity) + " " + symbol + " at " + Money.dollars(fillPrice)
                + " (" + Money.dollars(quantity * fillPrice) + ").";
      case REJECTED:
        return head + "rejected: " + note;
      case CANCELLED:
        return head + "cancelled: " + describe() + ".";
      default:
        String when = type == OrderType.STOP_LOSS ? "falls to " + Money.dollars(triggerPrice)
                + " or below"
                : "is " + Money.dollars(triggerPrice) + (side == Side.BUY ? " or lower"
                : " or higher");
        return head + "placed: " + describe() + ". It will execute when the price " + when
                + ".";
    }
  }

  /**
   * Describes the order, e.g. "buy 10 AAPL, limit $180.00".
   *
   * @return a short description
   */
  public String describe() {
    String text = side.name().toLowerCase() + " " + Money.shares(quantity) + " " + symbol
            + ", " + type.label();
    return type == OrderType.MARKET ? text : text + " " + Money.dollars(triggerPrice);
  }
}
