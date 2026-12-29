package io.github.ju5tinliu.portfolio.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import io.github.ju5tinliu.portfolio.trading.OrderType;
import io.github.ju5tinliu.portfolio.trading.Side;

public class TradeTicketTest {

  private static TradeTicketModel model(Side side, OrderType type, String shares, String price) {
    TradeTicketModel m = new TradeTicketModel();
    m.setStock("AAPL", 100, 1_000, 5);
    m.setSide(side);
    m.setType(type);
    m.setSharesText(shares);
    m.setPriceText(price);
    return m;
  }

  @Test
  public void validatesOrders() {
    assertEquals("", model(Side.BUY, OrderType.MARKET, "10", "").validate());
    assertEquals("Enter a number of shares.", model(Side.BUY, OrderType.MARKET, "", "").validate());
    assertEquals("Enter a number of shares.",
        model(Side.BUY, OrderType.MARKET, "-1", "").validate());
    assertEquals("Not enough buying power. You have $1,000.00.",
        model(Side.BUY, OrderType.MARKET, "11", "").validate());
    assertEquals("Enter a limit price.", model(Side.BUY, OrderType.LIMIT, "1", "abc").validate());
    assertEquals("Enter a stop price.",
        model(Side.SELL, OrderType.STOP_LOSS, "1", "0").validate());
    assertEquals("Stop-loss orders sell shares.",
        model(Side.BUY, OrderType.STOP_LOSS, "1", "90").validate());
    assertEquals("You can sell up to 5 shares.",
        model(Side.SELL, OrderType.MARKET, "6", "").validate());
    assertEquals("", model(Side.SELL, OrderType.LIMIT, "5", "$1,200").validate());
  }

  @Test
  public void describesOrdersForReview() {
    assertEquals("Buy 10 AAPL at the market price, for about $1,000.00.",
        model(Side.BUY, OrderType.MARKET, "10", "").reviewText());
    assertEquals("Buy 2 AAPL when the price is $90.00 or lower, for about $180.00.",
        model(Side.BUY, OrderType.LIMIT, "2", "90").reviewText());
    assertEquals("Sell 2 AAPL when the price is $120.00 or higher, for about $240.00.",
        model(Side.SELL, OrderType.LIMIT, "2", "120").reviewText());
    assertEquals("Sell 5 AAPL if the price falls to $80.00 or below, for about $400.00.",
        model(Side.SELL, OrderType.STOP_LOSS, "5", "80").reviewText());
    assertEquals("$1,000.00 buying power available",
        model(Side.BUY, OrderType.MARKET, "", "").footer());
    assertEquals("5 shares available", model(Side.SELL, OrderType.MARKET, "", "").footer());
    assertEquals(0, model(Side.BUY, OrderType.MARKET, "x", "").estimatedTotal(), 0);
  }

  @Test
  public void switchingToBuyDropsStopLoss() {
    TradeTicketModel m = model(Side.SELL, OrderType.STOP_LOSS, "1", "1");
    m.setSide(Side.BUY);
    assertEquals(OrderType.MARKET, m.getType());
  }

  @Test
  public void reviewThenSubmit() {
    List<TradeTicket.Request> sent = new ArrayList<>();
    TradeTicket ticket = new TradeTicket(sent::add);
    ticket.setStock("AAPL", 100, 1_000, 5);
    assertEquals("$1,000.00 buying power available", ticket.getModel().footer());

    ticket.getActionButton().doClick();
    assertTrue(ticket.getMessage().contains("Enter a number of shares."));

    ticket.getSharesField().setText("3");
    assertEquals("$300.00", ticket.getEstimate());
    ticket.getActionButton().doClick();
    assertEquals("Submit order", ticket.getActionButton().getText());
    assertTrue(ticket.getReview().contains("Buy 3 AAPL at the market price"));
    assertTrue(sent.isEmpty());

    ticket.getActionButton().doClick();
    assertEquals(List.of(new TradeTicket.Request("AAPL", Side.BUY, OrderType.MARKET, 3, 0)),
        sent);
    assertFalse(ticket.getActionButton().isEnabled());
    ticket.showResult("Order #1 filled.", true);
    assertTrue(ticket.getActionButton().isEnabled());
    assertEquals("", ticket.getSharesField().getText());
    assertTrue(ticket.getMessage().contains("Order #1 filled."));
  }

  @Test
  public void sellLimitOrderFromTicket() {
    List<TradeTicket.Request> sent = new ArrayList<>();
    TradeTicket ticket = new TradeTicket(sent::add);
    ticket.setStock("AAPL", 100, 1_000, 5);
    ticket.chooseSide(Side.SELL);
    ticket.getTypeBox().setSelectedIndex(1);
    ticket.getSharesField().setText("2");
    ticket.getPriceField().setText("150");
    ticket.getActionButton().doClick();
    ticket.getActionButton().doClick();
    assertEquals(new TradeTicket.Request("AAPL", Side.SELL, OrderType.LIMIT, 2, 150),
        sent.get(0));
    ticket.showResult("Not enough shares", false);
    assertEquals("2", ticket.getSharesField().getText()); // kept so the user can fix it
  }

  @Test
  public void editingAfterReviewGoesBackToReview() {
    TradeTicket ticket = new TradeTicket(r -> { });
    ticket.setStock("AAPL", 100, 1_000, 5);
    ticket.getSharesField().setText("1");
    ticket.getActionButton().doClick();
    ticket.getSharesField().setText("2");
    assertEquals("Review order", ticket.getActionButton().getText());
  }
}
