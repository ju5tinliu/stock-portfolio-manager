package io.github.ju5tinliu.portfolio.trading;

import org.junit.Test;

import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class OrderServiceTest {

  @SuppressWarnings("unchecked")
  @Test
  public void checksRepeatedlyAndSurvivesErrors() throws Exception {
    OrderEngine engine = mock(OrderEngine.class);
    when(engine.checkPendingOrders())
            .thenThrow(new IllegalStateException("boom"))
            .thenReturn(List.of());
    Consumer<Throwable> errors = mock(Consumer.class);
    OrderService service = new OrderService(engine, Duration.ofMillis(10), errors);
    assertFalse(service.isRunning());
    service.start();
    service.start(); // second start does nothing
    assertTrue(service.isRunning());
    verify(engine, timeout(2000).atLeast(3)).checkPendingOrders();
    verify(errors).accept(any(IllegalStateException.class));
    service.close();
    assertFalse(service.isRunning());
    service.close();
  }

  @Test
  public void closeBeforeStartIsHarmless() {
    new OrderService(mock(OrderEngine.class), OrderService.DEFAULT_INTERVAL, e -> { }).close();
  }

  @Test(expected = IllegalArgumentException.class)
  public void intervalMustBePositive() {
    new OrderService(mock(OrderEngine.class), Duration.ZERO, e -> { });
  }
}
