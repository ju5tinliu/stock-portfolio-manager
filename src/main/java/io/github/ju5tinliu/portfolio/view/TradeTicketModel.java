package io.github.ju5tinliu.portfolio.view;

import io.github.ju5tinliu.portfolio.trading.Money;
import io.github.ju5tinliu.portfolio.trading.OrderType;
import io.github.ju5tinliu.portfolio.trading.Side;

/**
 * The order ticket's state and rules, kept apart from Swing so they can be tested directly:
 * what the user typed, whether it is a valid order, and how it reads on review.
 */
public class TradeTicketModel {

  private String symbol = "";
  private Side side = Side.BUY;
  private OrderType type = OrderType.MARKET;
  private String sharesText = "";
  private String priceText = "";
  private double marketPrice;
  private double buyingPower;
  private double sharesAvailable;

  /** Sets the stock and account figures the ticket checks against. */
  public void setStock(String stockSymbol, double price, double cash, double shares) {
    this.symbol = stockSymbol;
    this.marketPrice = price;
    this.buyingPower = cash;
    this.sharesAvailable = shares;
  }

  /** Switches between buying and selling; a buy can't be a stop-loss, so it becomes market. */
  public void setSide(Side newSide) {
    side = newSide;
    if (side == Side.BUY && type == OrderType.STOP_LOSS) {
      type = OrderType.MARKET;
    }
  }

  public void setType(OrderType newType) {
    type = newType;
  }

  public void setSharesText(String text) {
    sharesText = text.trim();
  }

  public void setPriceText(String text) {
    priceText = text.trim().replace("$", "").replace(",", "");
  }

  public String getSymbol() {
    return symbol;
  }

  public Side getSide() {
    return side;
  }

  public OrderType getType() {
    return type;
  }

  /** The number of shares typed, or NaN if it isn't a number. */
  public double shares() {
    return parse(sharesText);
  }

  /** The limit or stop price typed, or NaN; 0 for market orders. */
  public double triggerPrice() {
    return type == OrderType.MARKET ? 0 : parse(priceText);
  }

  private static double parse(String text) {
    try {
      return Double.parseDouble(text);
    } catch (NumberFormatException e) {
      return Double.NaN;
    }
  }

  /** The order's approximate value: at the market price, or at the limit or stop price. */
  public double estimatedTotal() {
    double price = type == OrderType.MARKET ? marketPrice : triggerPrice();
    double total = shares() * price;
    return Double.isNaN(total) ? 0 : total;
  }

  /** Returns why the order can't be placed, or an empty string if it can. */
  public String validate() {
    double shares = shares();
    if (!(shares > 0) || Double.isInfinite(shares)) {
      return "Enter a number of shares.";
    }
    if (type == OrderType.STOP_LOSS && side == Side.BUY) {
      return "Stop-loss orders sell shares.";
    }
    if (type != OrderType.MARKET && (!(triggerPrice() > 0)
        || Double.isInfinite(triggerPrice()))) {
      return "Enter a " + (type == OrderType.LIMIT ? "limit" : "stop") + " price.";
    }
    if (side == Side.BUY && estimatedTotal() > buyingPower + 1e-9) {
      return "Not enough buying power. You have " + Money.dollars(buyingPower) + ".";
    }
    if (side == Side.SELL && shares > sharesAvailable + 1e-9) {
      return "You can sell up to " + Money.shares(Math.max(0, sharesAvailable)) + " shares.";
    }
    return "";
  }

  /** A plain sentence describing the order, shown before it is submitted. */
  public String reviewText() {
    String what = (side == Side.BUY ? "Buy " : "Sell ") + Money.shares(shares()) + " " + symbol;
    String total = Money.dollars(estimatedTotal());
    switch (type) {
      case LIMIT:
        return what + " when the price is " + Money.dollars(triggerPrice())
            + (side == Side.BUY ? " or lower" : " or higher") + ", for about " + total + ".";
      case STOP_LOSS:
        return what + " if the price falls to " + Money.dollars(triggerPrice())
            + " or below, for about " + total + ".";
      default:
        return what + " at the market price, for about " + total + ".";
    }
  }

  /** The line under the button: buying power for buys, shares available for sells. */
  public String footer() {
    return side == Side.BUY ? Money.dollars(buyingPower) + " buying power available"
        : Money.shares(Math.max(0, sharesAvailable)) + " shares available";
  }

  public double getMarketPrice() {
    return marketPrice;
  }
}
