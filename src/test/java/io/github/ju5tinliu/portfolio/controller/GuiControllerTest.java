package io.github.ju5tinliu.portfolio.controller;

import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;

import io.github.ju5tinliu.portfolio.controller.GuiController;
import io.github.ju5tinliu.portfolio.controller.MainController;
import io.github.ju5tinliu.portfolio.view.DialogView;
import io.github.ju5tinliu.portfolio.view.InputCancelledException;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests for {@link GuiController}, with the menu logic and view mocked.
 */
public class GuiControllerTest {

  private MainController main;
  private DialogView view;
  private Runnable exit;
  private GuiController gui;

  @Before
  public void setUp() {
    main = mock(MainController.class);
    view = mock(DialogView.class);
    exit = mock(Runnable.class);
    gui = new GuiController(main, view, exit);
  }

  @Test
  public void startLoadsPortfoliosThenShowsMessages() {
    gui.start();
    org.mockito.InOrder order = inOrder(main, view);
    order.verify(main).initialize();
    order.verify(view).flush();
  }

  @Test
  public void clickRunsChoiceAndShowsResult() {
    when(main.handleChoice(5)).thenReturn(true);
    gui.onChoice(5);
    verify(view).flush();
    verify(exit, never()).run();
  }

  @Test
  public void exitChoiceClosesApp() {
    when(main.handleChoice(0)).thenReturn(false);
    gui.onChoice(0);
    verify(view).flush();
    verify(exit).run();
  }

  @Test
  public void invalidInputIsShownAsError() {
    when(main.handleChoice(6)).thenThrow(new IllegalArgumentException("Invalid date"));
    gui.onChoice(6);
    verify(view).displayMessage("Error: Invalid date");
    verify(view).flush();
  }

  @Test
  public void cancellingDiscardsQuietly() {
    when(main.handleChoice(6)).thenThrow(new InputCancelledException());
    gui.onChoice(6);
    verify(view).discard();
    verify(view, never()).flush();
  }

  @Test
  public void portfolioNamesComeFromController() {
    when(main.getPortfolioNames()).thenReturn(Arrays.asList("A", "B"));
    assertEquals(Arrays.asList("A", "B"), gui.getPortfolioNames());
  }
}
