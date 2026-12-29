package io.github.ju5tinliu.portfolio.market;

import org.junit.Test;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

public class FinnhubClientTest {

  @Test
  public void buildsRequestWithKeyAndCountsIt() throws IOException {
    List<URI> sent = new ArrayList<>();
    FinnhubClient client = new FinnhubClient(" k&y ", uri -> {
      sent.add(uri);
      return new FinnhubClient.Response(200, "{\"c\":1}");
    });
    assertTrue(client.hasApiKey());
    Map<?, ?> json = (Map<?, ?>) client.getJson("/quote", Map.of("symbol", "BRK.B"));
    assertEquals(1.0, (Double) json.get("c"), 0);
    assertEquals(1, client.getRequestCount());
    assertEquals("https://finnhub.io/api/v1/quote?symbol=BRK.B&token=k%26y",
            sent.get(0).toString());
  }

  @Test
  public void noKeyMeansNoRequest() {
    FinnhubClient.Transport transport = mock(FinnhubClient.Transport.class);
    FinnhubClient client = new FinnhubClient(null, transport);
    assertFalse(client.hasApiKey());
    try {
      client.getJson("/quote", Map.of("symbol", "AAPL"));
      fail();
    } catch (IOException e) {
      assertTrue(e.getMessage().startsWith("FINNHUB_API_KEY is not set"));
    }
    verifyNoInteractions(transport);
    assertEquals(0, client.getRequestCount());
  }

  @Test
  public void httpErrorsBecomeClearMessagesWithoutTheKey() throws IOException {
    int[] statuses = {401, 403, 429, 500};
    String[] messages = {
      "Finnhub rejected the API key (check FINNHUB_API_KEY).",
      "Your Finnhub plan doesn't include /quote.",
      "Finnhub's rate limit was reached. Try again in a minute.",
      "Finnhub request to /quote failed with HTTP 500."
    };
    for (int i = 0; i < statuses.length; i++) {
      FinnhubClient.Transport transport = mock(FinnhubClient.Transport.class);
      when(transport.get(any())).thenReturn(new FinnhubClient.Response(statuses[i], "{}"));
      try {
        new FinnhubClient("secret", transport).getJson("/quote", Map.of());
        fail();
      } catch (IOException e) {
        assertEquals(messages[i], e.getMessage());
        assertFalse(e.getMessage().contains("secret"));
      }
    }
  }

  @Test
  public void invalidJsonIsAnIoError() {
    FinnhubClient client = new FinnhubClient("k",
        uri -> new FinnhubClient.Response(200, "<html>down</html>"));
    try {
      client.getJson("/quote", Map.of());
      fail();
    } catch (IOException e) {
      assertTrue(e.getMessage().startsWith("Finnhub sent a response that isn't valid JSON"));
    }
  }

  @Test
  public void defaultConstructorReadsEnvironment() {
    FinnhubClient client = new FinnhubClient();
    String env = System.getenv(FinnhubClient.API_KEY_ENV);
    assertEquals(env != null && !env.isBlank(), client.hasApiKey());
  }
}
