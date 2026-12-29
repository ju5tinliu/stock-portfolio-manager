package io.github.ju5tinliu.portfolio.model;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Tests for {@link Stock}.
 */
public class StockTest {

  @Test
  public void storesAllFields() {
    Stock stock = new Stock();
    stock.setSymbol("AAPL");
    stock.setTimestamp("2024-06-07");
    stock.setOpen(150.0);
    stock.setHigh(155.0);
    stock.setLow(149.0);
    stock.setClose(152.5);
    stock.setVolume(3_000_000_000L); // larger than an int can hold

    assertEquals("AAPL", stock.getSymbol());
    assertEquals("2024-06-07", stock.getTimestamp());
    assertEquals(150.0, stock.getOpen(), 0.001);
    assertEquals(155.0, stock.getHigh(), 0.001);
    assertEquals(149.0, stock.getLow(), 0.001);
    assertEquals(152.5, stock.getClose(), 0.001);
    assertEquals(3_000_000_000L, stock.getVolume());
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsMalformedDate() {
    new Stock().setTimestamp("06/07/2024");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsImpossibleDate() {
    new Stock().setTimestamp("2024-13-01");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsNegativeOpen() {
    new Stock().setOpen(-1);
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsNegativeHigh() {
    new Stock().setHigh(-1);
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsNegativeLow() {
    new Stock().setLow(-1);
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsNegativeClose() {
    new Stock().setClose(-1);
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsNegativeVolume() {
    new Stock().setVolume(-1);
  }
}
