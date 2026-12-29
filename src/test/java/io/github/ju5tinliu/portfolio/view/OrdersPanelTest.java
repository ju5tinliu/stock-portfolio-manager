package io.github.ju5tinliu.portfolio.view;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.awt.Color;
import java.time.Instant;
import java.util.List;

import org.junit.Test;

import io.github.ju5tinliu.portfolio.trading.Order;
import io.github.ju5tinliu.portfolio.trading.OrderStatus;
import io.github.ju5tinliu.portfolio.trading.OrderType;
import io.github.ju5tinliu.portfolio.trading.Side;

public class OrdersPanelTest {

  @Test
  public void showsOrdersNewestFirst() {
    OrdersPanel panel = new OrdersPanel();
    panel.showOrders(List.of(
        new Order(1, "AAPL", Side.BUY, OrderType.MARKET, 10, 0, OrderStatus.FILLED,
            Instant.EPOCH, Instant.EPOCH, 190.5, ""),
        new Order(2, "AAPL", Side.SELL, OrderType.STOP_LOSS, 10, 150, OrderStatus.PENDING,
            Instant.EPOCH, null, 0, "")));
    assertEquals(2, panel.getModel().getRowCount());
    assertEquals(2L, panel.getModel().getValueAt(0, 0));
    assertEquals("sell 10 AAPL, stop-loss $150.00", panel.getModel().getValueAt(0, 1));
    assertEquals("pending", panel.getModel().getValueAt(0, 2));
    assertEquals("", panel.getModel().getValueAt(0, 3));
    assertEquals("$190.50", panel.getModel().getValueAt(1, 3));
    assertFalse(panel.getModel().isCellEditable(0, 0));

    panel.showOrders(List.of());
    assertEquals(0, panel.getModel().getRowCount());
  }

  @Test
  public void statusColorsDiffer() {
    assertEquals(new Color(0x1A7F37), OrdersPanel.statusColor("filled"));
    assertEquals(new Color(0xCF222E), OrdersPanel.statusColor("rejected"));
    assertEquals(new Color(0x9A6700), OrdersPanel.statusColor("pending"));
    assertEquals(AppPanel.mutedColor(), OrdersPanel.statusColor("cancelled"));
  }

  @Test
  public void accountFiguresAndLog() {
    OrdersPanel panel = new OrdersPanel();
    panel.showAccount(1234.5, 1000, 2);
    assertArrayEquals(new String[] {"$1,234.50", "$1,000.00", "2"}, panel.getAccountFigures());
    for (int i = 1; i <= 105; i++) {
      panel.addLogLine("line " + i);
    }
    String[] lines = panel.getLogText().split("\n");
    assertEquals(100, lines.length);
    assertEquals("line 6", lines[0]);
    assertEquals("line 105", lines[99]);
  }
}
