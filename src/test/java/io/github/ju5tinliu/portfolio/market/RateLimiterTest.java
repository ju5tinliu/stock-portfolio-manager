package io.github.ju5tinliu.portfolio.market;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class RateLimiterTest {

  @Test
  public void waitsWhenWindowIsFull() throws InterruptedException {
    long[] now = {0};
    List<Long> sleeps = new ArrayList<>();
    RateLimiter limiter = new RateLimiter(3, 1000, () -> now[0], ms -> {
      sleeps.add(ms);
      now[0] += ms;
    });
    limiter.acquire();
    now[0] = 100;
    limiter.acquire();
    now[0] = 200;
    limiter.acquire();
    now[0] = 300;
    limiter.acquire(); // 4th call must wait until the first leaves the window at 1000
    assertEquals(List.of(700L), sleeps);
    assertEquals(1000, now[0]);
    limiter.acquire(); // waits for the call made at 100
    assertEquals(List.of(700L, 100L), sleeps);
    assertEquals(2, limiter.getWaits());
    assertEquals(800, limiter.getWaitedMillis());
    assertEquals(3, limiter.getMaxCalls());
  }

  @Test
  public void unlimitedNeverWaits() throws InterruptedException {
    RateLimiter limiter = RateLimiter.unlimited();
    for (int i = 0; i < 1000; i++) {
      limiter.acquire();
    }
    assertEquals(0, limiter.getWaits());
    assertEquals(60, RateLimiter.perMinute(60).getMaxCalls());
  }

  @Test
  public void clientUsesLimiterAndHandlesInterrupts() {
    RateLimiter blocked = new RateLimiter(1, 1000, () -> 0, ms -> {
      throw new InterruptedException();
    });
    FinnhubClient client = new FinnhubClient("k",
        uri -> new FinnhubClient.Response(200, "{}"), blocked);
    try {
      client.getJson("/quote", Map.of());
      client.getJson("/quote", Map.of());
      fail();
    } catch (IOException e) {
      assertEquals("Interrupted while waiting for Finnhub's rate limit", e.getMessage());
      assertTrue(Thread.interrupted()); // flag restored (and cleared here)
    }
    assertEquals(1, client.getRequestCount());
    assertEquals(blocked, client.getLimiter());
  }

  @Test
  public void callsPerMinuteSetting() {
    assertEquals(60, FinnhubClient.callsPerMinute(null));
    assertEquals(300, FinnhubClient.callsPerMinute(" 300 "));
    assertEquals(60, FinnhubClient.callsPerMinute("lots"));
  }
}
