package io.github.ju5tinliu.portfolio.trading;

import java.math.BigDecimal;

/** Formatting for prices and share counts. */
public final class Money {

  private Money() {
  }

  /**
   * Formats an amount as dollars, e.g. $1,234.50 or -$3.00.
   *
   * @param amount the amount
   * @return the formatted amount
   */
  public static String dollars(double amount) {
    String text = String.format("$%,.2f", Math.abs(amount));
    return amount < 0 && !text.equals("$0.00") ? "-" + text : text;
  }

  /**
   * Formats a share count without trailing zeros, e.g. 10 or 2.5.
   *
   * @param quantity the number of shares
   * @return the formatted count
   */
  public static String shares(double quantity) {
    return new BigDecimal(String.valueOf(quantity)).stripTrailingZeros().toPlainString();
  }
}
