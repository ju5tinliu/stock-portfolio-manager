package io.github.ju5tinliu.portfolio.market;

import java.time.Instant;

/** A value at a moment in time, such as a stock price or an account value. */
public record PricePoint(Instant time, double value) {
}
