package io.github.ju5tinliu.portfolio.trading;

/** Where an order is in its life. */
public enum OrderStatus {
  /** Waiting for its price condition. */
  PENDING,
  /** Executed. */
  FILLED,
  /** Cancelled by the user before it filled. */
  CANCELLED,
  /** Could not be executed, e.g. not enough cash. */
  REJECTED
}
