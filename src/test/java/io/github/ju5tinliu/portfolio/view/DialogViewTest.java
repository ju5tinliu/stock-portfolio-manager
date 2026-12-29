package io.github.ju5tinliu.portfolio.view;

import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests for {@link DialogView}, with the Swing dialogs replaced by a Mockito mock.
 */
public class DialogViewTest {

  private DialogView.Dialogs dialogs;
  private DialogView view;

  @Before
  public void setUp() {
    dialogs = mock(DialogView.Dialogs.class);
    view = new DialogView(dialogs);
  }

  @Test
  public void messagesAreShownAboveTheNextPrompt() {
    when(dialogs.ask("Existing Portfolios: A, B\nEnter portfolio name: ")).thenReturn("A");
    view.displayMessage("Existing Portfolios: A, B");
    assertEquals("A", view.getInput("Enter portfolio name: "));
    view.flush();
    verify(dialogs, never()).show(anyString());
  }

  @Test
  public void flushShowsCollectedMessagesOnce() {
    view.displayMessage("Stock added to portfolio.");
    view.displayMessage("Second line");
    view.flush();
    view.flush();
    verify(dialogs).show("Stock added to portfolio.\nSecond line");
  }

  @Test(expected = InputCancelledException.class)
  public void cancellingThrows() {
    when(dialogs.ask(anyString())).thenReturn(null);
    view.getInput("Enter date: ");
  }

  @Test
  public void symbolPromptRepeatsUntilValid() {
    when(dialogs.ask(anyString())).thenReturn("not valid!", " brk.b ");
    assertEquals("BRK.B", view.getInputSymbol("Enter stock symbol: "));
    verify(dialogs).ask("Invalid input. Enter a stock ticker such as AAPL or BRK.B.\n"
            + "Enter stock symbol: ");
  }

  @Test
  public void discardDropsMessages() {
    view.displayMessage("ignored");
    view.discard();
    view.close();
    verify(dialogs, never()).show(anyString());
  }

  @Test
  public void closeFlushes() {
    view.displayMessage("bye");
    view.displayMenu(); // no-op for the GUI
    view.close();
    verify(dialogs).show("bye");
  }

  @Test(expected = UnsupportedOperationException.class)
  public void menuChoicesComeFromButtons() {
    view.getUserChoice();
  }
}
