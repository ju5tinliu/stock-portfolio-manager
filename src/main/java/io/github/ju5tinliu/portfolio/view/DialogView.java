package io.github.ju5tinliu.portfolio.view;

import javax.swing.JOptionPane;

/**
 * A view that talks to the user through pop-up dialogs, so the GUI can reuse the same
 * controller logic as the console.
 *
 * <p>Messages are collected and shown together: either above the next input prompt, or in one
 * message dialog when {@link #flush()} is called at the end of an action. This avoids a separate
 * pop-up for every line.
 */
public class DialogView implements IConsoleView {

  /** The dialog operations this view needs. Replaceable in tests. */
  public interface Dialogs {
    /**
     * Asks the user for text.
     *
     * @param prompt the prompt, possibly with preceding messages
     * @return the text entered, or null if the user cancelled
     */
    String ask(String prompt);

    /**
     * Shows a message.
     *
     * @param message the message
     */
    void show(String message);
  }

  private final Dialogs dialogs;
  private final StringBuilder pending = new StringBuilder();

  /** Creates a view that uses standard Swing dialogs. */
  public DialogView() {
    this(new Dialogs() {
      @Override
      public String ask(String prompt) {
        return JOptionPane.showInputDialog(null, prompt);
      }

      @Override
      public void show(String message) {
        JOptionPane.showMessageDialog(null, message);
      }
    });
  }

  /**
   * Creates a view with specific dialog operations.
   *
   * @param dialogs the dialog operations
   */
  public DialogView(Dialogs dialogs) {
    this.dialogs = dialogs;
  }

  /** The GUI shows its menu as buttons, so there is nothing to display. */
  @Override
  public void displayMenu() {
    // menu is the GUI's buttons
  }

  /**
   * Not used by the GUI, which passes the chosen button's number to the controller directly.
   *
   * @throws UnsupportedOperationException always
   */
  @Override
  public int getUserChoice() {
    throw new UnsupportedOperationException("The GUI uses buttons for menu choices.");
  }

  @Override
  public String getInputSymbol(String prompt) {
    while (true) {
      String input = getInput(prompt).trim();
      if (input.matches("[A-Za-z][A-Za-z0-9.\\-]{0,9}")) {
        return input.toUpperCase();
      }
      displayMessage("Invalid input. Enter a stock ticker such as AAPL or BRK.B.");
    }
  }

  /**
   * Asks for text, showing any collected messages above the prompt.
   *
   * @throws InputCancelledException if the user cancels the dialog
   */
  @Override
  public String getInput(String prompt) {
    String text = pending + prompt;
    pending.setLength(0);
    String answer = dialogs.ask(text);
    if (answer == null) {
      throw new InputCancelledException();
    }
    return answer;
  }

  @Override
  public void displayMessage(String message) {
    pending.append(message).append('\n');
  }

  /**
   * Shows any collected messages in one dialog.
   */
  public void flush() {
    if (pending.length() > 0) {
      String text = pending.toString().trim();
      pending.setLength(0);
      dialogs.show(text);
    }
  }

  /**
   * Discards collected messages, for example after the user cancels an action.
   */
  public void discard() {
    pending.setLength(0);
  }

  @Override
  public void close() {
    flush();
  }
}
