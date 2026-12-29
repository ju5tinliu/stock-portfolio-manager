package io.github.ju5tinliu.portfolio.model;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link MarketDates}.
 */
public class MarketDatesTest {

  private static Stock day(String date, double close) {
    Stock s = new Stock();
    s.setTimestamp(date);
    s.setClose(close);
    return s;
  }

  @Test
  public void parsesIsoDates() {
    assertEquals(LocalDate.of(2024, 2, 29), MarketDates.parse("2024-02-29"));
    assertEquals(LocalDate.of(2024, 2, 29), MarketDates.parse(" 2024-02-29 "));
  }

  @Test
  public void validatesDates() {
    assertTrue(MarketDates.isValid("2024-01-31"));
    assertFalse(MarketDates.isValid("2023-02-29"));
    assertFalse(MarketDates.isValid("2024-1-5"));
    assertFalse(MarketDates.isValid(null));
  }

  @Test(expected = IllegalArgumentException.class)
  public void parseRejectsNull() {
    MarketDates.parse(null);
  }

  @Test
  public void findsCloseOnOrBeforeDate() {
    List<Stock> data = Arrays.asList(day("2024-01-08", 110), day("2024-01-05", 100));
    assertEquals(Optional.of(100.0),
            MarketDates.closeOnOrBefore(data, LocalDate.of(2024, 1, 7)));
    assertEquals(Optional.of(110.0),
            MarketDates.closeOnOrBefore(data, LocalDate.of(2024, 1, 8)));
    assertEquals(Optional.empty(),
            MarketDates.closeOnOrBefore(data, LocalDate.of(2024, 1, 4)));
    assertEquals(Optional.empty(),
            MarketDates.closeOnOrBefore(Collections.emptyList(), LocalDate.of(2024, 1, 4)));
  }

  @Test
  public void findsExactDay() {
    List<Stock> data = Arrays.asList(day("2024-01-08", 110), day("2024-01-05", 100));
    assertEquals(100.0, MarketDates.onDate(data, LocalDate.of(2024, 1, 5)).get().getClose(),
            0.001);
    assertFalse(MarketDates.onDate(data, LocalDate.of(2024, 1, 6)).isPresent());
  }
}
