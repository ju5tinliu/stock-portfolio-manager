package io.github.ju5tinliu.portfolio.market;

import org.junit.Test;

import java.io.IOException;
import java.time.Instant;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class FinnhubQuoteProviderTest {

  private static FinnhubQuoteProvider answering(String body) {
    return new FinnhubQuoteProvider(new FinnhubClient("k",
        uri -> new FinnhubClient.Response(200, body)));
  }

  @Test
  public void mapsAllQuoteFields() throws IOException {
    Quote q = answering("{\"c\":261.74,\"d\":2.1,\"dp\":0.81,\"h\":263.31,\"l\":260.68,"
            + "\"o\":261.07,\"pc\":259.64,\"t\":1582641000}").getQuote(" aapl ");
    assertEquals(new Quote("AAPL", 261.74, 2.1, 0.81, 263.31, 260.68, 261.07, 259.64,
            Instant.ofEpochSecond(1582641000)), q);
  }

  @Test
  public void missingChangeFieldsBecomeZero() throws IOException {
    Quote q = answering("{\"c\":5,\"d\":null,\"t\":10}").getQuote("X");
    assertEquals(0.0, q.change(), 0);
    assertEquals(0.0, q.percentChange(), 0);
  }

  @Test
  public void unknownSymbolIsAnError() {
    try {
      answering("{\"c\":0,\"d\":null,\"dp\":null,\"h\":0,\"l\":0,\"o\":0,\"pc\":0,\"t\":0}")
              .getQuote("NOPE");
      fail();
    } catch (IOException e) {
      assertEquals("No quote available for NOPE. Check the ticker.", e.getMessage());
    }
  }

  @Test
  public void nonObjectResponseIsAnError() {
    try {
      answering("[]").getQuote("AAPL");
      fail();
    } catch (IOException e) {
      assertEquals("Unexpected quote response for AAPL.", e.getMessage());
    }
  }
}
